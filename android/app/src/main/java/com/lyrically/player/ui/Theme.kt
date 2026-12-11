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

/** Warm blush light theme. */
private val LightColors = lightColorScheme(
    primary = Color(0xFFC2554F),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFE58B87),
    onSecondary = Color(0xFF3B1D1D),
    background = Color(0xFFFAF3F1),
    onBackground = Color(0xFF2B1A19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF2B1A19),
    surfaceVariant = Color(0xFFF3E7E4),
    onSurfaceVariant = Color(0xFF8D6B68),
    outlineVariant = Color(0xFFE8D4D0),
    error = Color(0xFFB3261E),
)

/** Deep maroon "ArchiveTune-style" dark theme — the default. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2A9A6),
    onPrimary = Color(0xFF4A2222),
    secondary = Color(0xFFE58B87),
    onSecondary = Color(0xFF3B1D1D),
    background = Color(0xFF251414),
    onBackground = Color(0xFFF6ECEA),
    surface = Color(0xFF33201F),
    onSurface = Color(0xFFF6ECEA),
    surfaceVariant = Color(0xFF412826),
    onSurfaceVariant = Color(0xFFD2B3B0),
    outlineVariant = Color(0xFF4E3331),
    error = Color(0xFFFFB4AB),
)

@Composable
fun LyricallyTheme(
    darkTheme: Boolean,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography(),
            content = content,
        )
    }
}
