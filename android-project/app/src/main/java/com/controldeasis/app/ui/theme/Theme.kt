package com.controldeasis.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GreenPrimary = Color(0xFF16A34A)
val GreenSecondary = Color(0xFF15803D)
val GreenSoftBg = Color(0xFFF0FDF4)
val GreenSoftBorder = Color(0xFFBBF7D0)

val PureWhite = Color(0xFFFFFFFF)
val BackgroundSlate = Color(0xFFF8FAFC)
val LightGraySurface = Color(0xFFF3F4F6)
val BorderGray = Color(0xFFE5E7EB)
val BorderStrong = Color(0xFFD1D5DB)

val DarkGrayText = Color(0xFF374151)
val MutedGrayText = Color(0xFF6B7280)

val AmberWarnText = Color(0xFFB45309)
val AmberWarnBg = Color(0xFFFFFBEB)
val AmberWarnBorder = Color(0xFFFDE68A)

val RedDanger = Color(0xFFDC2626)
val RedDangerBg = Color(0xFFFEF2F2)
val RedDangerBorder = Color(0xFFFECACA)

val DarkSplashBg = Color(0xFF111827)
val AmberEmblemBorder = Color(0xFFFBBF24)

private val AppColorScheme = lightColorScheme(
    primary = GreenPrimary,
    onPrimary = PureWhite,
    secondary = GreenSecondary,
    onSecondary = PureWhite,
    background = BackgroundSlate,
    onBackground = DarkGrayText,
    surface = PureWhite,
    onSurface = DarkGrayText,
    surfaceVariant = LightGraySurface,
    onSurfaceVariant = DarkGrayText,
    outline = BorderGray
)

@Composable
fun ControlDeAsistenciaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
