package com.nando.bmw.bmw

import com.nando.bmw.obd.Elm
import kotlinx.coroutines.delay

/** Respuesta UDS ya montada (sin cabeceras CAN ni bytes ISO-TP). */
sealed interface UdsResult {
    data class Ok(val data: ByteArray) : UdsResult
    data class Negative(val service: Int, val code: Int) : UdsResult {
        val text: String get() = nrcText(code)
    }
    data class NoResponse(val raw: String) : UdsResult
}

fun nrcText(code: Int): String = when (code) {
    0x10 -> "rechazo general"
    0x11 -> "servicio no soportado"
    0x12 -> "subfunción no soportada"
    0x13 -> "longitud incorrecta"
    0x22 -> "condiciones no correctas"
    0x31 -> "dato fuera de rango / no soportado"
    0x33 -> "acceso de seguridad denegado"
    0x7E, 0x7F -> "no soportado en esta sesión"
    else -> "código 0x%02X".format(code)
}

fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

/**
 * Diagnosis BMW Motorrad por CAN (500 kbit/s, ID 11 bits, direccionamiento extendido):
 * petición 0x6F1 con la centralita en el primer byte; respuesta 0x600 + centralita con F1 delante.
 * Secuencia copiada de MotoScan (ver docs/protocolo_F900R.md).
 */
class BmwUds(private val elm: Elm) {

    var currentEcu: Int? = null
        private set

    suspend fun selectEcu(addr: Int) {
        val xx = "%02X".format(addr)
        val cmds = mutableListOf(
            "ATSPB", "ATPBC101",
            "ATSH6F1", "ATFCSH6F1", "ATFCSD${xx}300008", "ATFCSM1",
            "ATCEA$xx", "ATCM7FF", "ATCF6$xx",
            "ATST90", "ATBI",
        )
        if (elm.info?.isStn == true) {
            cmds += listOf("STCSEGT1", "STCFCPC", "STCFCPA 6F1$xx,6${xx}F1")
        }
        for (c in cmds) elm.command(c)
        currentEcu = addr
    }

    /** Envía una petición UDS (en hex, p. ej. "22F150") a la centralita seleccionada. */
    suspend fun request(req: String, timeoutMs: Long = 4000): UdsResult {
        val ecu = currentEcu ?: error("Ninguna centralita seleccionada")
        repeat(6) {
            val lines = elm.command(req, timeoutMs)
            val res = parse(ecu, lines)
            // 0x78 = "respuesta pendiente": la centralita aún está trabajando
            if (res is UdsResult.Negative && res.code == 0x78) {
                delay(400); return@repeat
            }
            return res
        }
        return UdsResult.NoResponse("sin respuesta final tras 0x78")
    }

    /** Monta las tramas ISO-TP ("6XXF1" + PCI + datos) en una respuesta UDS. */
    private fun parse(ecu: Int, lines: List<String>): UdsResult {
        val prefix = "6%02XF1".format(ecu)
        var total = -1
        var pending: UdsResult? = null
        val data = ArrayList<Byte>()
        for (raw in lines) {
            val l = raw.replace(" ", "").uppercase()
            if (!l.startsWith(prefix)) continue
            val body = l.substring(prefix.length)
            if (body.length < 2) continue
            val bytes = try { body.chunked(2).filter { it.length == 2 }.map { it.toInt(16).toByte() } } catch (e: NumberFormatException) { continue }
            val pci = bytes[0].toInt() and 0xFF
            when (pci shr 4) {
                0 -> { // trama única
                    val len = pci and 0x0F
                    val r = classify(bytes.drop(1).take(len).toByteArray())
                    // Si llega "pendiente" (7F xx 78), seguimos mirando por si la respuesta final viene detrás
                    if (r is UdsResult.Negative && r.code == 0x78) { pending = r; continue }
                    return r
                }
                1 -> { // primera trama
                    total = ((pci and 0x0F) shl 8) or (bytes[1].toInt() and 0xFF)
                    data.clear(); data.addAll(bytes.drop(2))
                }
                2 -> { // trama consecutiva
                    if (total >= 0) data.addAll(bytes.drop(1))
                }
            }
            if (total >= 0 && data.size >= total) return classify(data.take(total).toByteArray())
        }
        return pending ?: UdsResult.NoResponse(lines.joinToString(" "))
    }

    private fun classify(b: ByteArray): UdsResult =
        if (b.isNotEmpty() && (b[0].toInt() and 0xFF) == 0x7F && b.size >= 3)
            UdsResult.Negative(b[1].toInt() and 0xFF, b[2].toInt() and 0xFF)
        else UdsResult.Ok(b)

    // ── Servicios ─────────────────────────────────────────────────────────

    /** Lee un DID (servicio 0x22). Devuelve solo los datos, sin 62 + DID. */
    suspend fun readDid(did: Int): ByteArray? {
        val r = request("22%04X".format(did))
        val d = (r as? UdsResult.Ok)?.data ?: return null
        if (d.size < 3 || (d[0].toInt() and 0xFF) != 0x62) return null
        return d.copyOfRange(3, d.size)
    }

    /** Lee las averías (19 02 0C). null si la centralita no responde. */
    suspend fun readDtcs(): List<Dtc>? {
        val r = request("19020C")
        val d = (r as? UdsResult.Ok)?.data ?: return null
        if (d.size < 3 || (d[0].toInt() and 0xFF) != 0x59) return null
        val list = mutableListOf<Dtc>()
        var i = 3
        while (i + 4 <= d.size) {
            val code = ((d[i].toInt() and 0xFF) shl 16) or ((d[i + 1].toInt() and 0xFF) shl 8) or (d[i + 2].toInt() and 0xFF)
            list += Dtc(code, d[i + 3].toInt() and 0xFF)
            i += 4
        }
        return list
    }

    /**
     * Borra la memoria de averías (14 FF FF FF = todos los grupos).
     * Pendiente de confirmar con el log de MotoScan completo.
     */
    suspend fun clearDtcs(): UdsResult = request("14FFFFFF", 8000)
}

data class Dtc(val code: Int, val status: Int) {
    val hex: String get() = "%06X".format(code)
    /** bit 0 = avería presente ahora mismo */
    val active: Boolean get() = status and 0x01 != 0
    /** bit 3 = confirmada / almacenada */
    val confirmed: Boolean get() = status and 0x08 != 0
}
