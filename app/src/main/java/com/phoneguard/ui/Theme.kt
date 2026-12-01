package com.phoneguard.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Same look as PaisaTrack, with an indigo accent. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E5FC),
    onPrimaryContainer = Color(0xFF1E1A6B),
    secondaryContainer = Color(0xFFE6E5FC),
    onSecondaryContainer = Color(0xFF1E1A6B),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF151827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF151827),
    surfaceVariant = Color(0xFFEFF0F7),
    onSurfaceVariant = Color(0xFF5E6275),
    surfaceContainer = Color(0xFFFFFFFF),
    outline = Color(0xFFC9CCDA),
    outlineVariant = Color(0xFFE2E4EE),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8F8CF7),
    onPrimary = Color(0xFF16134D),
    primaryContainer = Color(0xFF2A2770),
    onPrimaryContainer = Color(0xFFE2E1FF),
    secondaryContainer = Color(0xFF2A2770),
    onSecondaryContainer = Color(0xFFE2E1FF),
    background = Color(0xFF0F1018),
    onBackground = Color(0xFFE8E9F2),
    surface = Color(0xFF181A25),
    onSurface = Color(0xFFE8E9F2),
    surfaceVariant = Color(0xFF20232F),
    onSurfaceVariant = Color(0xFF9EA2B5),
    surfaceContainer = Color(0xFF181A25),
    outline = Color(0xFF3B3F52),
    outlineVariant = Color(0xFF2A2D3B),
)

data class ExtraColors(val danger: Color, val ok: Color, val warn: Color, val warnBg: Color, val dangerBg: Color)

private val LightExtra = ExtraColors(Color(0xFFC2413A), Color(0xFF1E8A4C), Color(0xFFB26B00), Color(0xFFFFF1D6), Color(0xFFFDE4E2))
private val DarkExtra = ExtraColors(Color(0xFFF0766E), Color(0xFF52C784), Color(0xFFF2B84B), Color(0xFF3A2C10), Color(0xFF3D1C1A))

val LocalExtra = staticCompositionLocalOf { LightExtra }

@Composable
fun GuardTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
        CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra, content = content)
    }
}
