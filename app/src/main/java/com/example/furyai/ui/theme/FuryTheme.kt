package com.example.furyai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object FuryColors {
    val Background = Color(0xFF0A0C10)
    val Surface = Color(0xFF12161F)
    val SurfaceElevated = Color(0xFF1B2130)
    val Crimson = Color(0xFFFF3B4E)
    val Amber = Color(0xFFFFB020)
    val Emerald = Color(0xFF22C55E)
    val Cyan = Color(0xFF38BDF8)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextMuted = Color(0xFF9CA3AF)
    val Border = Color(0xFF262E40)
}

private val FuryDarkScheme = darkColorScheme(
    primary = FuryColors.Crimson,
    onPrimary = Color.White,
    secondary = FuryColors.Amber,
    onSecondary = Color.Black,
    tertiary = FuryColors.Cyan,
    background = FuryColors.Background,
    onBackground = FuryColors.TextPrimary,
    surface = FuryColors.Surface,
    onSurface = FuryColors.TextPrimary,
    surfaceVariant = FuryColors.SurfaceElevated,
    onSurfaceVariant = FuryColors.TextMuted,
    outline = FuryColors.Border
)

@Composable
fun FuryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FuryDarkScheme,
        content = content
    )
}
