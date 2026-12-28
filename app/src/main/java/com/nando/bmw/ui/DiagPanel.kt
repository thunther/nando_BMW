package com.nando.bmw.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
 * Panel de diagnosis: conexión con la interfaz, escaneo de centralitas,
 * averías (leer y borrar) y datos en vivo.
 * [withBtPermission] pide los permisos de Bluetooth y luego ejecuta la acción.
 */
@Composable
fun DiagPanel(withBtPermission: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    var devices by remember { mutableStateOf<List<ObdDevice>?>(null) }
    var showLive by remember { mutableStateOf(false) }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showLive = false; Diag.scan() }, enabled = !Diag.scanning) { Text("Escanear") }
                        OutlinedButton(onClick = {
                            showLive = !showLive
                            if (showLive) Diag.startLive() else Diag.stopLive()
                        }, enabled = !Diag.scanning) { Text(if (showLive) "Parar en vivo" else "En vivo") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showLive = false; Diag.scan(extended = true) }, enabled = !Diag.scanning) {
                            Text("Escaneo ampliado", color = NbColors.TextoSec)
                        }
                        TextButton(onClick = { showLive = false; Diag.disconnect() }) { Text("Desconectar", color = NbColors.Rojo) }
                    }
                }
            }
            Diag.status?.takeIf { Diag.conn == ConnState.CONNECTED }?.let {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (Diag.scanning) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = NbColors.Ambar, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(it, color = NbColors.TextoSec, fontSize = 13.sp)
                }
            }
            Diag.error?.let { Text(it, color = NbColors.Rojo, fontSize = 13.sp) }
        }

        // ── Datos en vivo ──
        if (showLive && Diag.conn == ConnState.CONNECTED) {
            Section {
                Text("En vivo · Motor", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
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
                    Text("Bloque 6400 (para descifrar el resto):", color = NbColors.TextoSec, fontSize = 11.sp)
                    Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = NbColors.Texto)
                }
            }
        }

        // ── Centralitas ──
        Diag.ecus.filter { it.present }.forEach { ecu ->
            EcuCard(ecu, onClear = { confirmClear = ecu }, onReadConfig = { Diag.readConfig(ecu.def.address) })
        }
        val absent = Diag.ecus.filter { !it.present }
        if (absent.isNotEmpty()) {
            Text(
                "Sin respuesta: " + absent.joinToString { "0x%02X".format(it.def.address) },
                color = NbColors.TextoSec, fontSize = 12.sp,
            )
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

@Composable
private fun EcuCard(ecu: EcuState, onClear: () -> Unit, onReadConfig: () -> Unit) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ecu.def.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text("0x%02X".format(ecu.def.address), color = NbColors.TextoSec, fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        listOfNotNull(
            ecu.idHex?.let { "ID $it" },
            ecu.supplier,
            ecu.date?.let { "Fab. $it" },
            ecu.serial?.let { "S/N $it" },
        ).joinToString(" · ").let { Text(it, color = NbColors.TextoSec, fontSize = 12.sp) }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = NbColors.Pista)
        Spacer(Modifier.height(8.dp))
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
        // Configuración (solo lectura)
        if (ecu.def.config != null) {
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = NbColors.Pista)
            Spacer(Modifier.height(4.dp))
            val cfg = ecu.config
            if (cfg == null) {
                TextButton(onClick = onReadConfig) { Text("Ver configuración", color = NbColors.Ambar) }
            } else if (cfg.isEmpty()) {
                Text("Configuración no reconocida en este modelo", color = NbColors.TextoSec, fontSize = 12.sp)
            } else {
                Text("Configuración (solo lectura)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                cfg.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(item.label, Modifier.weight(1f), color = NbColors.TextoSec, fontSize = 13.sp)
                        Text(item.value, color = NbColors.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
