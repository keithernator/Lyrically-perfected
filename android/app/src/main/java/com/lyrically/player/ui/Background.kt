package com.lyrically.player.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Global UI scale so the app adapts to the phone's width instead of looking oversized/tiny. */
object UiScale {
    val Local = staticCompositionLocalOf { 1f }
}

private fun darken(c: Color, f: Float): Color = Color(
    red = c.red * f,
    green = c.green * f,
    blue = c.blue * f,
    alpha = 1f,
)

private fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

data class BgColors(val top: Color, val mid: Color, val bottom: Color)

private val fallbackBg = BgColors(
    top = Color(0xFF0B2447),
    mid = Color(0xFF081A33),
    bottom = Color(0xFF051026),
)

/**
 * Full-screen background: a gradient sampled from the playing song's artwork
 * (via Palette), fading between tracks. Falls back to the warm dark theme
 * gradient when nothing is playing or the artwork can't be read.
 */
@Composable
fun SongBackground(artworkUri: String?) {
    val context = LocalContext.current
    var target by remember { mutableStateOf(fallbackBg) }

    LaunchedEffect(artworkUri) {
        if (artworkUri == null) {
            target = fallbackBg
            return@LaunchedEffect
        }
        val colors = withContext(Dispatchers.IO) { sampleColors(context, artworkUri) }
        if (colors != null) target = colors
    }

    val top by animateColorAsState(target.top, tween(750), label = "bgTop")
    val mid by animateColorAsState(target.mid, tween(750), label = "bgMid")
    val bottom by animateColorAsState(target.bottom, tween(750), label = "bgBottom")

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(top, mid, bottom),
                    startY = 0f,
                    endY = Float.POSITIVE_INFINITY,
                )
            )
    ) {
        // soft colored glow behind the top of the screen, like the reference design
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(top.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(0.5f, 0.06f),
                        radius = 1400f,
                    )
                )
        )
    }
}

/** Optional blurry photo overlay on top of the song gradient. */
@Composable
fun PhotoOverlay(file: java.io.File?, opacity: Float) {
    if (file == null) return
    val context = LocalContext.current
    val model = remember(file) {
        // perf: decode the photo at display size, never full resolution
        ImageRequest.Builder(context).data(file).size(720).crossfade(250).build()
    }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = opacity,
        modifier = Modifier.fillMaxSize(),
    )
}

private suspend fun sampleColors(context: Context, uri: String): BgColors? = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = if (uri.startsWith("asset:///")) {
            BitmapFactory.decodeStream(context.assets.open(uri.removePrefix("asset:///")))
        } else {
            val req = ImageRequest.Builder(context)
                .data(uri)
                .size(96, 96)
                .allowHardware(false)
                .build()
            (context.imageLoader.execute(req).drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        } ?: return@runCatching null

        val palette = Palette.from(bitmap).generate()
        val accent = Color(
            palette.getVibrantColor(palette.getMutedColor(0xFF2E86C8.toInt()))
        )
        val deep = Color(
            palette.getDarkMutedColor(palette.getMutedColor(0xFF0B2447.toInt()))
        )
        val midColor = mix(darken(accent, 0.45f), darken(deep, 1f), 0.45f)
        BgColors(
            top = darken(accent, 0.52f),
            mid = midColor,
            bottom = darken(deep, 0.62f),
        )
    }.getOrNull()
}
