package com.lyrically.player.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Scroll-reveal: fades and slides in each time this element re-enters the
 * viewport (a fresh composition per entry — so the animation replays on
 * every scroll, exactly like the web version).
 */
@Composable
fun Modifier.revealOnEnter(delayMillis: Int = 0): Modifier {
    if (LocalReduceMotion.current) return this
    var shown by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 520, delayMillis = delayMillis, easing = FastOutSlowInEasing),
        label = "revealAlpha",
    )
    val ty by animateFloatAsState(
        targetValue = if (shown) 0f else 56f,
        animationSpec = tween(durationMillis = 520, delayMillis = delayMillis, easing = FastOutSlowInEasing),
        label = "revealY",
    )
    LaunchedEffect(Unit) { shown = true }
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = ty
    }
}

/** Cover artwork: asset:/// paths are decoded directly, URLs via Coil. */
@Composable
fun Artwork(
    uri: String?,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    cornerRadius: Dp = 13.dp,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val base = if (size != null) modifier.size(size) else modifier
    val m = base.clip(shape)

    when {
        uri == null -> Box(
            m.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        uri.startsWith("asset:///") -> {
            val context = LocalContext.current
            val bitmap by produceState<ImageBitmap?>(null, uri) {
                value = withContext(Dispatchers.IO) {
                    try {
                        BitmapFactory.decodeStream(
                            context.assets.open(uri.removePrefix("asset:///"))
                        )?.asImageBitmap()
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            val bmp = bitmap
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = contentScale,
                    modifier = m,
                )
            } else {
                Box(m.background(MaterialTheme.colorScheme.surfaceVariant)) {}
            }
        }

        else -> AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = contentScale,
            modifier = m,
        )
    }
}

/** Animated three-bar equalizer, like the web app's now-playing badge. */
@Composable
fun EqualizerBars(
    modifier: Modifier = Modifier,
    playing: Boolean,
    barColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
) {
    val reduce = LocalReduceMotion.current
    val t by rememberInfiniteTransition(label = "eq").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(760, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eqT",
    )
    Canvas(modifier.size(width = 20.dp, height = 16.dp)) {
        drawEq(this, t, playing && !reduce, barColor)
    }
}

private fun drawEq(scope: DrawScope, t: Float, active: Boolean, color: androidx.compose.ui.graphics.Color) {
    with(scope) {
        val barW = size.width / 5.2f
        for (i in 0 until 3) {
            val phase = (t + i * 0.29f) % 1f
            val amp = 0.28f + 0.72f * abs(sin(phase * 2f * PI.toFloat()))
            val h = if (active) amp * size.height else size.height * 0.22f
            drawRoundRect(
                color = color,
                topLeft = Offset(i * barW * 1.7f, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}
