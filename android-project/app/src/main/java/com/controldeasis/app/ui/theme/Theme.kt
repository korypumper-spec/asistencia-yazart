package com.controldeasis.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GreenPrimary = Color(0xFF16A34A)
val GreenSecondary = Color(0xFF15803D)
val PureWhite = Color(0xFFFFFFFF)
val LightGraySurface = Color(0xFFF3F4F6)
val DarkGrayText = Color(0xFF374151)

private val AppColorScheme = lightColorScheme(
    primary = GreenPrimary,
    onPrimary = PureWhite,
    secondary = GreenSecondary,
    onSecondary = PureWhite,
    background = LightGraySurface,
    onBackground = DarkGrayText,
    surface = PureWhite,
    onSurface = DarkGrayText,
    surfaceVariant = LightGraySurface,
    onSurfaceVariant = DarkGrayText
)

@Composable
fun ControlDeAsistenciaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
