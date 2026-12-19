package com.nando.bmw.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Misma paleta que res/values/colors.xml y que el icono
object NbColors {
    val Fondo = Color(0xFF0C0E11)
    val Superficie = Color(0xFF1A1E23)
    val Pista = Color(0xFF2E343C)
    val Ambar = Color(0xFFFF8A00)
    val Rojo = Color(0xFFE53935)
    val Texto = Color(0xFFE8EAED)
    val TextoSec = Color(0xFF9AA3AD)
    val Ok = Color(0xFF43A047)
}

private val scheme = darkColorScheme(
    primary = NbColors.Ambar,
    onPrimary = Color.Black,
    secondary = NbColors.Rojo,
    onSecondary = Color.White,
    background = NbColors.Fondo,
    onBackground = NbColors.Texto,
    surface = NbColors.Superficie,
    onSurface = NbColors.Texto,
    surfaceVariant = NbColors.Pista,
    onSurfaceVariant = NbColors.TextoSec,
    error = NbColors.Rojo,
)

@Composable
fun NandoBmwTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
