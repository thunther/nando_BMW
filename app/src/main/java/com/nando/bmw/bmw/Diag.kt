package com.nando.bmw.bmw

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nando.bmw.obd.AdapterInfo
import com.nando.bmw.obd.BluetoothSpp
import com.nando.bmw.obd.Elm
import com.nando.bmw.obd.ObdDevice
import com.nando.bmw.stats.BikeScan
import com.nando.bmw.stats.EcuInfo
import com.nando.bmw.stats.Stats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Resultado del escaneo de una centralita. */
data class EcuState(
    val def: EcuDef,
    val present: Boolean,
    val idHex: String? = null,       // F150
    val supplier: String? = null,    // F18A
    val date: String? = null,        // F18B
    val serial: String? = null,      // F18C
    val dtcs: List<Dtc>? = null,
    val config: List<ConfigItem>? = null,
)

data class LiveValue(val name: String, val unit: String, val value: Double?, val decimals: Int)

enum class ConnState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Estado y acciones de diagnosis. Es un objeto único para que la conexión
 * sobreviva a giros de pantalla. Compose lee directamente sus estados.
 */
object Diag {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) // el trabajo lento ya va en IO dentro de BluetoothSpp
    private val busy = Mutex()

    private var spp: BluetoothSpp? = null
    private var elm: Elm? = null
    private var uds: BmwUds? = null

    var conn by mutableStateOf(ConnState.DISCONNECTED); private set
    var adapter by mutableStateOf<AdapterInfo?>(null); private set
    var deviceName by mutableStateOf<String?>(null); private set
    var battery by mutableStateOf<Double?>(null); private set
    var status by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var scanning by mutableStateOf(false); private set
    var profile by mutableStateOf(Profiles.K83)
    var ident by mutableStateOf<BikeIdent?>(null); private set
    val ecus = mutableStateListOf<EcuState>()
    val live = mutableStateListOf<LiveValue>()
    var liveRaw by mutableStateOf<String?>(null); private set
    private var liveJob: Job? = null

    fun devices(context: Context): List<ObdDevice> = BluetoothSpp(context.applicationContext).pairedDevices()

    fun connect(context: Context, device: ObdDevice) {
        if (conn != ConnState.DISCONNECTED) return
        scope.launch {
            conn = ConnState.CONNECTING; error = null; status = "Conectando con ${device.name}…"
            try {
                val s = BluetoothSpp(context.applicationContext)
                s.connect(device.address)
                val e = Elm(s)
                val info = e.init()
                spp = s; elm = e; uds = BmwUds(e)
                adapter = info; deviceName = device.name
                battery = e.batteryVoltage()
                conn = ConnState.CONNECTED
                status = "Identificando la moto…"
                identify()
                status = "Conectado"
                Stats.track("conectado", mapOf("chip" to (info.stnChip ?: info.elmVersion)))
            } catch (ex: Exception) {
                spp?.close(); spp = null
                conn = ConnState.DISCONNECTED
                error = "No se pudo conectar: ${ex.message ?: ex.javaClass.simpleName}"
                status = null
            }
        }
    }

    /** Lee serie, código de tipo y fecha (orden de fabricación del motor) y busca el VIN. */
    private suspend fun identify() {
        val u = uds ?: return
        busy.withLock {
            try {
                u.selectEcu(0x12)
                val fa = u.readDid(0x3F06)?.let { BikeIdentDecoder.decodeFa(it) }
                var vin: String? = null
                for (addr in listOf(0x12, 0x60, 0x72, 0x29)) {
                    if (addr != 0x12) u.selectEcu(addr)
                    vin = u.readDid(0xF190)?.let { BikeIdentDecoder.cleanVin(it) }
                    if (vin != null) break
                }
                ident = BikeIdent(fa?.first, fa?.second, fa?.third, vin)
                profile = Profiles.forSeries(fa?.first)
            } catch (ex: Exception) {
                ident = null
            }
        }
    }

    fun disconnect() {
        stopLive()
        spp?.close(); spp = null; elm = null; uds = null
        conn = ConnState.DISCONNECTED; adapter = null; status = null
        ident = null
        ecus.clear()
    }

    /** Recorre las centralitas del perfil: identificación + averías. */
    fun scan(extended: Boolean = false) {
        val u = uds ?: return
        if (scanning) return
        stopLive()
        scope.launch {
            busy.withLock {
                scanning = true; error = null; ecus.clear()
                try {
                    val defs = profile.ecus + if (extended) Profiles.extraScan
                        .filter { a -> profile.ecus.none { it.address == a } }
                        .map { EcuDef(it, "?%02X".format(it), "Centralita 0x%02X".format(it)) } else emptyList()
                    for (def in defs) {
                        status = "Buscando ${def.name}…"
                        u.selectEcu(def.address)
                        val id = u.readDid(0xF150)
                        if (id == null) {
                            ecus += EcuState(def, present = false); continue
                        }
                        val st = EcuState(
                            def = def, present = true,
                            idHex = id.hex(),
                            supplier = u.readDid(0xF18A)?.let { supplierName(it) },
                            date = u.readDid(0xF18B)?.let { bcdDate(it) },
                            serial = u.readDid(0xF18C)?.let { printable(it) },
                            dtcs = u.readDtcs(),
                        )
                        ecus += st
                    }
                    battery = elm?.batteryVoltage()
                    val found = ecus.filter { it.present }
                    status = "${found.size} centralitas · ${found.sumOf { it.dtcs?.size ?: 0 }} averías"
                    Stats.reportBike(
                        BikeScan(
                            vinModelPart = ident?.vinModelPart,
                            modelName = "${profile.model} (${profile.code})",
                            modelYear = ident?.buildDate,
                            ecus = found.map { EcuInfo(address = it.def.address, name = it.def.name, swVersion = it.idHex, hwVersion = null, dtcCount = it.dtcs?.size) },
                        )
                    )
                } catch (ex: Exception) {
                    error = "Error durante el escaneo: ${ex.message}"
                } finally {
                    scanning = false
                }
            }
        }
    }

    /** Relee las averías de una centralita. */
    fun refreshDtcs(address: Int) {
        val u = uds ?: return
        stopLive()
        scope.launch {
            busy.withLock {
                u.selectEcu(address)
                val d = u.readDtcs()
                replaceEcu(address) { it.copy(dtcs = d) }
            }
        }
    }

    /** Borra las averías de una centralita y vuelve a leerlas para confirmar. */
    fun clearDtcs(address: Int, onDone: (String) -> Unit) {
        val u = uds ?: return
        stopLive()
        scope.launch {
            busy.withLock {
                u.selectEcu(address)
                val r = u.clearDtcs()
                delay(500)
                val d = u.readDtcs()
                replaceEcu(address) { it.copy(dtcs = d) }
                val msg = when (r) {
                    is UdsResult.Ok -> if (d.isNullOrEmpty()) "Averías borradas" else "Borrado enviado, pero quedan ${d.size} (pueden estar presentes ahora mismo)"
                    is UdsResult.Negative -> "La centralita rechazó el borrado: ${r.text}"
                    is UdsResult.NoResponse -> "Sin respuesta al borrado"
                }
                Stats.track("averias_borradas", mapOf("ecu" to "%02X".format(address), "ok" to (r is UdsResult.Ok).toString()))
                onDone(msg)
            }
        }
    }

    /** Lee y muestra la codificación de una centralita (nunca escribe). */
    fun readConfig(address: Int) {
        val u = uds ?: return
        val reader = ecus.firstOrNull { it.def.address == address }?.def?.config ?: return
        stopLive()
        scope.launch {
            busy.withLock {
                status = "Leyendo configuración…"
                u.selectEcu(address)
                val data = u.readDid(reader.did)
                val items = data?.let { reader.parse(it) }
                replaceEcu(address) { it.copy(config = items ?: emptyList()) }
                status = if (items.isNullOrEmpty()) "No se pudo interpretar la configuración" else "Configuración leída"
            }
        }
    }

    /** ¿Tiene esta centralita bloques de datos en vivo en el perfil? */
    fun hasLive(address: Int): Boolean = profile.live.any { it.ecu == address }

    /** Lectura continua de los bloques en vivo de una centralita. */
    fun startLive(address: Int) {
        val u = uds ?: return
        if (liveJob?.isActive == true) return
        live.clear(); liveRaw = null
        val blocks = profile.live.filter { it.ecu == address }
        if (blocks.isEmpty()) return
        liveJob = scope.launch {
            busy.withLock {
                var selected: Int? = null
                while (isActive) {
                    val values = mutableListOf<LiveValue>()
                    val raws = mutableListOf<String>()
                    for (block in blocks) {
                        if (selected != block.ecu) { u.selectEcu(block.ecu); selected = block.ecu }
                        val data = u.readDid(block.did) ?: continue
                        raws += "%04X: ".format(block.did) + data.hex().chunked(4).joinToString(" ")
                        values += block.params.map { LiveValue(it.name, it.unit, it.decode(data), it.decimals) }
                    }
                    live.clear(); live.addAll(values)
                    liveRaw = raws.joinToString("\n").ifEmpty { null }
                    delay(250)
                }
            }
        }
    }

    fun stopLive() { liveJob?.cancel(); liveJob = null }

    // ── utilidades ──

    private fun replaceEcu(address: Int, f: (EcuState) -> EcuState) {
        val i = ecus.indexOfFirst { it.def.address == address }
        if (i >= 0) ecus[i] = f(ecus[i])
    }

    private fun supplierName(b: ByteArray): String = when (b.hex().trimStart('0').ifEmpty { "0" }) {
        "8" -> "Bosch"
        "24" -> "Temic"
        "87" -> "Huf"
        "D0" -> "Proveedor D0"
        else -> "Proveedor ${b.hex()}"
    }

    /** F18B: AA MM DD en BCD → DD.MM.20AA */
    private fun bcdDate(b: ByteArray): String =
        if (b.size >= 3) "%02X.%02X.20%02X".format(b[2], b[1], b[0]) else b.hex()

    private fun printable(b: ByteArray): String? {
        val clean = b.filter { it != 0xAA.toByte() && it != 0.toByte() }.toByteArray()
        val s = String(clean, Charsets.US_ASCII).trim()
        return s.takeIf { it.isNotEmpty() && it.all { c -> c in ' '..'~' } }
    }
}
