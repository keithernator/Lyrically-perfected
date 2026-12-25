package com.lyrically.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lyrically.player.LyricallyApp
import kotlin.math.roundToInt

/**
 * The floating ✨ AI bubble. It hovers over every screen, can be dragged
 * anywhere with a finger, remembers where it was left (as screen fractions,
 * so it survives rotation and screen-size changes) and opens the AI chat on
 * a tap.
 */
@Composable
fun AiBubble(onClick: () -> Unit) {
    // Stored as fractions 0..1 of the free space; defaults to the right edge,
    // about a third of the way down.
    var fracX by remember { mutableStateOf(LyricallyApp.prefs.getFloat("ai_bubble_x", 1f)) }
    var fracY by remember { mutableStateOf(LyricallyApp.prefs.getFloat("ai_bubble_y", 0.30f)) }

    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val sizePx = with(density) { 56.dp.toPx() }
        val maxX = with(density) { maxWidth.toPx() } - sizePx
        // Keep it clear of the very bottom (nav / gesture bar) and the top bar.
        val maxY = with(density) { maxHeight.toPx() } - sizePx * 2.6f
        val minY = with(density) { 48.dp.toPx() }

        fun pxX() = (fracX.coerceIn(0f, 1f)) * maxX
        fun pxY() = minY + (fracY.coerceIn(0f, 1f)) * (maxY - minY).coerceAtLeast(1f)

        Box(
            Modifier
                .offset { IntOffset(pxX().roundToInt(), pxY().roundToInt()) }
                .size(56.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(scheme.primary, scheme.tertiary),
                    )
                )
                .pointerInput(maxX, maxY) {
                    detectDragGestures(
                        onDragEnd = {
                            LyricallyApp.prefs.edit()
                                .putFloat("ai_bubble_x", fracX)
                                .putFloat("ai_bubble_y", fracY)
                                .apply()
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        if (maxX > 0f) {
                            fracX = ((pxX() + dragAmount.x) / maxX).coerceIn(0f, 1f)
                        }
                        if (maxY > minY) {
                            fracY = ((pxY() - minY + dragAmount.y) / (maxY - minY)).coerceIn(0f, 1f)
                        }
                    }
                }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "✨",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}
