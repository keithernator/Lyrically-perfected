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

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B5BDC),
    onPrimary = Color.White,
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    background = Color(0xFFF7F6F3),
    onBackground = Color(0xFF17181D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17181D),
    surfaceVariant = Color(0xFFF1EFEB),
    onSurfaceVariant = Color(0xFF71727C),
    outlineVariant = Color(0xFFE4E2DD),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8B8BF5),
    onPrimary = Color(0xFF101024),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF14122B),
    background = Color(0xFF0E1013),
    onBackground = Color(0xFFEEF0F4),
    surface = Color(0xFF171A21),
    onSurface = Color(0xFFEEF0F4),
    surfaceVariant = Color(0xFF1E222B),
    onSurfaceVariant = Color(0xFF9AA1AD),
    outlineVariant = Color(0xFF2A2F3A),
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
