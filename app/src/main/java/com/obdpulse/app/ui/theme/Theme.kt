package com.obdpulse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val CockpitBackground = Color(0xFF0B0F17)
val CockpitSurface = Color(0xFF131A26)
val CockpitSurfaceElevated = Color(0xFF1B2434)
val CockpitBorder = Color(0xFF263348)

val ElectricCyan = Color(0xFF00E5FF)
val DeepCyan = Color(0xFF0091AA)
val EmeraldOk = Color(0xFF00E676)
val AmberWarn = Color(0xFFFFB300)
val CrimsonAlert = Color(0xFFFF3D57)
val TextPrimary = Color(0xFFF3F7FF)
val TextSecondary = Color(0xFF93A4BE)

private val ObdDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF002026),
    primaryContainer = Color(0xFF003B47),
    onPrimaryContainer = ElectricCyan,
    secondary = EmeraldOk,
    onSecondary = Color(0xFF002612),
    tertiary = AmberWarn,
    error = CrimsonAlert,
    onError = Color.White,
    background = CockpitBackground,
    onBackground = TextPrimary,
    surface = CockpitSurface,
    onSurface = TextPrimary,
    surfaceVariant = CockpitSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = CockpitBorder
)

private val ObdTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp
    )
)

@Composable
fun ObdPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ObdDarkColorScheme,
        typography = ObdTypography,
        content = content
    )
}
