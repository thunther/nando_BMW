package com.nando.bmw.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nando.bmw.R
import com.nando.bmw.update.UpdateInfo

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Error(val message: String) : UpdateState
}

@Composable
fun MainScreen(
    versionName: String,
    update: UpdateState,
    onUpdate: (UpdateInfo) -> Unit,
    onDismissUpdate: () -> Unit,
    statsEnabled: Boolean,
    onStatsChange: (Boolean) -> Unit,
    showStatsNotice: Boolean,
    onStatsNoticeClosed: () -> Unit,
    withBtPermission: (() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cabecera
        Row(verticalAlignment = Alignment.CenterVertically) {
            // El icono adaptativo no se puede pintar en Compose; usamos su capa vectorial
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NbColors.Superficie),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    buildAnnotatedString {
                        append("nando")
                        withStyle(SpanStyle(color = NbColors.Ambar)) { append(com.nando.bmw.BuildConfig.BRAND) }
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                )
                Text("Diagnosis moto · OBD", color = NbColors.TextoSec, fontSize = 13.sp)
            }
        }

        // Actualización
        when (update) {
            is UpdateState.Available -> Card(
                colors = CardDefaults.cardColors(containerColor = NbColors.Superficie),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Nueva versión ${update.info.version}", fontWeight = FontWeight.Bold, color = NbColors.Ambar)
                    if (update.info.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(update.info.notes.take(400), color = NbColors.TextoSec, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onUpdate(update.info) }) { Text("Actualizar") }
                        OutlinedButton(onClick = onDismissUpdate) { Text("Más tarde") }
                    }
                }
            }
            is UpdateState.Downloading -> Card(
                colors = CardDefaults.cardColors(containerColor = NbColors.Superficie),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Descargando ${update.info.version}…")
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { update.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = NbColors.Ambar,
                        trackColor = NbColors.Pista,
                    )
                }
            }
            is UpdateState.Error -> Text(update.message, color = NbColors.Rojo, fontSize = 13.sp)
            UpdateState.None -> Unit
        }

        // Diagnosis
        DiagPanel(withBtPermission)

        // Ajustes
        Card(
            colors = CardDefaults.cardColors(containerColor = NbColors.Superficie),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Estadísticas anónimas")
                    Text(
                        "Uso de la app y modelos de moto escaneados. Nunca el bastidor completo.",
                        color = NbColors.TextoSec, fontSize = 12.sp,
                    )
                }
                Switch(checked = statsEnabled, onCheckedChange = onStatsChange)
            }
        }

        Text("Versión $versionName", color = NbColors.TextoSec, fontSize = 12.sp,
            style = MaterialTheme.typography.bodySmall)

        // Firma del autor, igual que en nando_OBD2
        val uriHandler = LocalUriHandler.current
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 16.dp)
                .clickable { uriHandler.openUri("https://www.tiktok.com/@nandoagar") },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Creado por Nando", color = NbColors.TextoSec, fontSize = 13.sp)
            Text(
                buildAnnotatedString {
                    append("Sígueme en TikTok ")
                    withStyle(SpanStyle(color = NbColors.Ambar, fontWeight = FontWeight.Bold)) { append("@nandoagar") }
                },
                fontSize = 13.sp,
                color = NbColors.TextoSec,
            )
        }
    }

    if (showStatsNotice) {
        AlertDialog(
            onDismissRequest = onStatsNoticeClosed,
            title = { Text("Estadísticas anónimas") },
            text = {
                Text(
                    "nando_BMW envía datos anónimos de uso y, al escanear, el modelo de moto y las " +
                        "centralitas encontradas, para mejorar la compatibilidad. No se envía el número " +
                        "de bastidor completo ni datos personales. Puedes desactivarlo en Ajustes."
                )
            },
            confirmButton = { TextButton(onClick = onStatsNoticeClosed) { Text("Entendido") } },
            dismissButton = {
                TextButton(onClick = { onStatsChange(false); onStatsNoticeClosed() }) { Text("Desactivar") }
            },
        )
    }
}
