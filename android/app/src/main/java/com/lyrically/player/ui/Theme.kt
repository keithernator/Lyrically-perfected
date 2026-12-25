package com.lyrically.player.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Ambient flag: when true, animations collapse to instant transitions. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Ambient flag: low battery mode — karaoke effects go quiet, ticks slow down. */
val LocalLowBattery = staticCompositionLocalOf { false }

/** Bright blue/cyan light theme on white. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0E7490),        // deep cyan — contrast on white
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF2563EB),      // blue
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F8FF),     // white with a blue hint
    onBackground = Color(0xFF0A1B3D),   // dark navy text
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0A1B3D),
    surfaceVariant = Color(0xFFDCEBFA),
    onSurfaceVariant = Color(0xFF3E5E86),
    outlineVariant = Color(0xFFC3D9EF),
    error = Color(0xFFB3261E),
)

/** Deep navy "ocean night" dark theme with cyan accents — the default. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF35D6F4),        // cyan
    onPrimary = Color(0xFF062A3A),
    secondary = Color(0xFF3B82F6),      // blue
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFF081A33),     // very dark blue
    onBackground = Color(0xFFEAF4FF),
    surface = Color(0xFF0E2447),        // dark blue surface
    onSurface = Color(0xFFEAF4FF),
    surfaceVariant = Color(0xFF16305C),
    onSurfaceVariant = Color(0xFF9FC0E4),
    outlineVariant = Color(0xFF27456F),
    error = Color(0xFFFFB4AB),
)

@Composable
fun LyricallyTheme(
    darkTheme: Boolean,
    reduceMotion: Boolean,
    lowBattery: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotion,
        LocalLowBattery provides lowBattery,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography(),
            content = content,
        )
    }
}
