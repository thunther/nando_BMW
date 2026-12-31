package com.nando.bmw.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nando.bmw.bmw.ConnState
import com.nando.bmw.bmw.Diag
import com.nando.bmw.bmw.DtcTexts
import com.nando.bmw.bmw.EcuState
import com.nando.bmw.obd.ObdDevice

@Composable
private fun Section(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NbColors.Superficie),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

/**
 * Panel de diagnosis con navegación tipo MotoScan:
 *   conexión → lista de centralitas → funciones de una centralita.
 * [withBtPermission] pide los permisos de Bluetooth y luego ejecuta la acción.
 */
@Composable
fun DiagPanel(withBtPermission: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    var devices by remember { mutableStateOf<List<ObdDevice>?>(null) }
    // Dirección de la centralita abierta; null = lista de centralitas.
    var openAddr by remember { mutableStateOf<Int?>(null) }
    var confirmClear by remember { mutableStateOf<EcuState?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // ── Conexión ──
        Section {
            Text("Interfaz OBD", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            when (Diag.conn) {
                ConnState.DISCONNECTED -> {
                    Text(
                        "Empareja antes la interfaz en los ajustes Bluetooth de Android. Moto en contacto.",
                        color = NbColors.TextoSec, fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { withBtPermission { devices = Diag.devices(context) } }) {
                        Text("Elegir interfaz")
                    }
                    devices?.let { list ->
                        Spacer(Modifier.height(8.dp))
                        if (list.isEmpty()) Text("No hay dispositivos emparejados", color = NbColors.Rojo, fontSize = 13.sp)
                        list.forEach { d ->
                            TextButton(onClick = { Diag.connect(context, d) }) {
                                Text("${d.name}  ·  ${d.address}", color = NbColors.Texto)
                            }
                        }
                    }
                }
                ConnState.CONNECTING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = NbColors.Ambar, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(Diag.status ?: "Conectando…")
                }
                ConnState.CONNECTED -> {
                    val a = Diag.adapter
                    Text("${Diag.deviceName} · ${a?.stnChip ?: a?.elmVersion ?: ""}", fontSize = 14.sp)
                    Diag.battery?.let { Text("Batería: %.1f V".format(it), color = NbColors.TextoSec, fontSize = 13.sp) }
                    val id = Diag.ident
                    Text(
                        "Modelo: ${Diag.profile.model} (" +
                            listOfNotNull(id?.series ?: Diag.profile.code, id?.typeCode?.let { "tipo $it" }, id?.buildDate).joinToString(" · ") + ")",
                        color = NbColors.TextoSec, fontSize = 13.sp,
                    )
                    id?.vin?.let { Text("Bastidor: $it", color = NbColors.TextoSec, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { openAddr = null; Diag.disconnect() }) { Text("Desconectar", color = NbColors.Rojo) }
                }
            }
            Diag.error?.let { Text(it, color = NbColors.Rojo, fontSize = 13.sp) }
        }

        if (Diag.conn == ConnState.CONNECTED) {
            val open = openAddr?.let { a -> Diag.ecus.firstOrNull { it.def.address == a && it.present } }
            if (open == null) {
                EcuListView(onOpen = { openAddr = it })
            } else {
                EcuDetailView(
                    ecu = open,
                    onBack = { Diag.stopLive(); openAddr = null },
                    onClear = { confirmClear = open },
                )
            }
        }
    }

    confirmClear?.let { ecu ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text("Borrar averías") },
            text = {
                Text(
                    "Se borrará la memoria de averías de ${ecu.def.name}. Hazlo con la moto parada y el motor apagado. " +
                        "Si la causa sigue presente, la avería volverá a aparecer."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = null
                    Diag.clearDtcs(ecu.def.address) { message = it }
                }) { Text("Borrar", color = NbColors.Rojo) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text("Cancelar") } },
        )
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

/** Primera pantalla: escaneo y lista de centralitas detectadas. */
@Composable
private fun EcuListView(onOpen: (Int) -> Unit) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Unidades de control", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (Diag.scanning) CircularProgressIndicator(Modifier.size(18.dp), color = NbColors.Ambar, strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { Diag.scan() }, enabled = !Diag.scanning) { Text("Escanear") }
            OutlinedButton(onClick = { Diag.scan(extended = true) }, enabled = !Diag.scanning) {
                Text("Escaneo ampliado")
            }
        }
        Diag.status?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = NbColors.TextoSec, fontSize = 13.sp)
        }

        val present = Diag.ecus.filter { it.present }
        if (present.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            present.forEach { ecu ->
                HorizontalDivider(color = NbColors.Pista)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(ecu.def.address) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ecu.def.name, fontSize = 15.sp)
                        Text("0x%02X".format(ecu.def.address), color = NbColors.TextoSec, fontSize = 11.sp)
                    }
                    DtcBadge(ecu.dtcs?.size)
                    Spacer(Modifier.width(8.dp))
                    Text("›", color = NbColors.TextoSec, fontSize = 20.sp)
                }
            }
            val absent = Diag.ecus.filter { !it.present }
            if (absent.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sin respuesta: " + absent.joinToString { "0x%02X".format(it.def.address) },
                    color = NbColors.TextoSec, fontSize = 12.sp,
                )
            }
        }
    }
}

/** Cuenta de averías como una pastilla de color. */
@Composable
private fun DtcBadge(count: Int?) {
    val (bg, txt) = when {
        count == null -> NbColors.Pista to "?"
        count == 0 -> NbColors.Ok to "OK"
        else -> NbColors.Rojo to "$count"
    }
    Box(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(txt, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** Segunda pantalla: funciones de una centralita concreta. */
@Composable
private fun EcuDetailView(ecu: EcuState, onBack: () -> Unit, onClear: () -> Unit) {
    var showLive by remember(ecu.def.address) { mutableStateOf(false) }
    var showConfig by remember(ecu.def.address) { mutableStateOf(false) }

    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("‹ Centralitas", color = NbColors.Ambar, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(ecu.def.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("0x%02X".format(ecu.def.address), color = NbColors.TextoSec, fontSize = 12.sp)

        // ── Identificación ──
        Spacer(Modifier.height(10.dp))
        Text("Identificación", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
        IdRow("ID (F150)", ecu.idHex)
        IdRow("Fabricante", ecu.supplier)
        IdRow("Fecha fabricación", ecu.date)
        IdRow("Nº de serie", ecu.serial)

        // ── Averías ──
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = NbColors.Pista)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Averías", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            TextButton(onClick = { Diag.refreshDtcs(ecu.def.address) }, enabled = !Diag.scanning) {
                Text("Releer", color = NbColors.Ambar, fontSize = 13.sp)
            }
        }
        val dtcs = ecu.dtcs
        when {
            dtcs == null -> Text("No se pudieron leer las averías", color = NbColors.TextoSec, fontSize = 13.sp)
            dtcs.isEmpty() -> Text("Sin averías", color = NbColors.Ok, fontSize = 14.sp)
            else -> {
                dtcs.forEach { d ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(d.hex, fontFamily = FontFamily.Monospace, color = NbColors.Rojo, fontSize = 14.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(DtcTexts.text(d.code), fontSize = 14.sp)
                            Text(
                                (if (d.active) "Presente ahora" else "Almacenada") + " · estado %02X".format(d.status),
                                color = NbColors.TextoSec, fontSize = 11.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onClear,
                    colors = ButtonDefaults.buttonColors(containerColor = NbColors.Rojo, contentColor = NbColors.Texto),
                ) { Text("Borrar averías") }
            }
        }

        // ── Datos en vivo (solo si el perfil los tiene para esta centralita) ──
        if (Diag.hasLive(ecu.def.address)) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = NbColors.Pista)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Datos en tiempo real", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedButton(onClick = {
                    showLive = !showLive
                    if (showLive) Diag.startLive(ecu.def.address) else Diag.stopLive()
                }) { Text(if (showLive) "Parar" else "Iniciar") }
            }
            if (showLive) {
                Spacer(Modifier.height(6.dp))
                if (Diag.live.isEmpty()) Text("Leyendo…", color = NbColors.TextoSec)
                Diag.live.forEach { v ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(v.name, Modifier.weight(1f), color = NbColors.TextoSec, fontSize = 14.sp)
                        Text(
                            v.value?.let { "%.${v.decimals}f %s".format(it, v.unit) } ?: "—",
                            fontWeight = FontWeight.Bold, color = NbColors.Ambar, fontSize = 16.sp,
                        )
                    }
                }
                Diag.liveRaw?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("Bloques en bruto (para descifrar el resto):", color = NbColors.TextoSec, fontSize = 11.sp)
                    Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = NbColors.Texto)
                }
            }
        }

        // ── Configuración (solo lectura) ──
        if (ecu.def.config != null) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = NbColors.Pista)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Configuración", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                TextButton(onClick = {
                    showConfig = true
                    if (ecu.config == null) Diag.readConfig(ecu.def.address)
                }) { Text("Leer", color = NbColors.Ambar, fontSize = 13.sp) }
            }
            val cfg = ecu.config
            when {
                !showConfig && cfg == null -> Text("Solo lectura. Pulsa «Leer».", color = NbColors.TextoSec, fontSize = 12.sp)
                cfg == null -> Text("Leyendo…", color = NbColors.TextoSec, fontSize = 13.sp)
                cfg.isEmpty() -> Text("Configuración no reconocida en este modelo", color = NbColors.TextoSec, fontSize = 12.sp)
                else -> cfg.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(item.label, Modifier.weight(1f), color = NbColors.TextoSec, fontSize = 13.sp)
                        Text(item.value, color = NbColors.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun IdRow(label: String, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), color = NbColors.TextoSec, fontSize = 13.sp)
        Text(value, color = NbColors.Texto, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}
