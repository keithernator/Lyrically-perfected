package com.lyrically.player.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lyrically.player.data.Track
import com.lyrically.player.data.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Scroll-reveal: fades and slides in each time this element re-enters the
 * viewport (a fresh composition per entry — so the animation replays on
 * every scroll).
 */
@Composable
fun Modifier.revealOnEnter(delayMillis: Int = 0): Modifier {
    if (LocalReduceMotion.current) return this
    var shown by remember { mutableStateOf(false) }
    // perf: one tween drives both alpha and offset (was two animations per row)
    val p by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(380, delayMillis, easing = FastOutSlowInEasing),
        label = "reveal",
    )
    LaunchedEffect(Unit) { shown = true }
    return this.graphicsLayer {
        this.alpha = p
        translationY = (1f - p) * 56f
    }
}

/** Cover artwork: asset:/// paths are decoded directly, everything else via Coil. */

// Perf: decoded bundled covers are cached so scrolling rows back into view
// never re-decodes bitmaps.
private val artCache = object : android.util.LruCache<String, ImageBitmap>(16) {}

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
            val bitmap by produceState<ImageBitmap?>(artCache.get(uri), uri) {
                value = artCache.get(uri) ?: withContext(Dispatchers.IO) {
                    try {
                        val path = uri.removePrefix("asset:///")
                        // decode at display size (perf: never decode full-res art)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 384) sample *= 2
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
                            ?.asImageBitmap()?.also { artCache.put(uri, it) }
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

        else -> {
            val context = LocalContext.current
            val model = remember(uri) {
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(384) // decode at display size, not full resolution
                    .build()
            }
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = contentScale,
                modifier = m,
            )
        }
    }
}

/** Animated three-bar equalizer — the animation runs only while playing. */
@Composable
fun EqualizerBars(
    modifier: Modifier = Modifier,
    playing: Boolean,
    barColor: Color = MaterialTheme.colorScheme.primary,
) {
    val reduce = LocalReduceMotion.current
    // perf: no running animation clocks while paused
    val t = if (playing && !reduce) {
        rememberInfiniteTransition(label = "eq").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(760, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eqT",
        ).value
    } else {
        0.42f
    }
    Canvas(modifier.size(width = 20.dp, height = 16.dp)) {
        drawEq(this, t, playing && !reduce, barColor)
    }
}

private fun drawEq(scope: DrawScope, t: Float, active: Boolean, color: Color) {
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

/* ----------------------------------------------------- shared rows */

/**
 * Long-press handler for any track row — provided at the app root so every
 * list opens the track actions sheet (View artist / View album / Details…).
 */
val LocalOnTrackActions = staticCompositionLocalOf<(Track) -> Unit> { {} }

/** Press scale feedback shared by tappable surfaces. */
@Composable
internal fun Modifier.pressScale(interaction: MutableInteractionSource? = null): Modifier {
    val source = interaction ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun TrackRow(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    delayMillis: Int,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val onActions = LocalOnTrackActions.current
    val interaction = remember { MutableInteractionSource() }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .revealOnEnter(delayMillis)
            .pressScale(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = { onActions(track) },
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track.artworkUri, modifier = Modifier.size(58.dp), cornerRadius = 13.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (active) {
                EqualizerBars(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    playing = isPlaying,
                )
            }
            Text(
                formatTime(track.durationSec.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            trailing()
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().revealOnEnter(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** Cover card used in the horizontally scrolling, slightly overlapping rows. */
@Composable
fun CoverCard(
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(18.dp))
            .pressScale()
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.size(150.dp)) {
            Artwork(track.artworkUri, Modifier.fillMaxSize(), cornerRadius = 18.dp)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isPlaying) AppIcons.Pause else AppIcons.Play,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            track.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MoodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Gradient circle with the user's initial — used for the account row. */
@Composable
fun Avatar(name: String?, size: Dp = 44.dp) {
    val initial = (name?.trim()?.firstOrNull() ?: '?').uppercaseChar().toString()
    val hue = ((name?.sumOf { it.code } ?: 0) % 6 * 52 + 340) % 360
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.hsl(hue.toFloat(), 0.52f, 0.62f),
                        Color.hsl(((hue + 40) % 360).toFloat(), 0.48f, 0.45f),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** Animated wave logo used in the intro. */
@Composable
fun SplashLogo(size: Dp = 108.dp) {
    val reduce = LocalReduceMotion.current
    val t by rememberInfiniteTransition(label = "logo").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
        ),
        label = "logoT",
    )
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 4))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF0B2447),
                        Color(0xFF2563EB),
                        Color(0xFF35D6F4),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val phase = if (reduce) 0f else t // rolling motion

            // filled white wave band across the middle
            fun wavePath(yBase: Float, amp: Float, shift: Float, down: Boolean): Path {
                val p = Path()
                p.moveTo(-w + shift, yBase)
                var x = -w + shift
                while (x < 2 * w) {
                    val dir = if (down) 1f else -1f
                    p.cubicTo(
                        x + w * 0.18f, yBase + dir * amp,
                        x + w * 0.32f, yBase + dir * amp,
                        x + w * 0.5f, yBase,
                    )
                    p.cubicTo(
                        x + w * 0.68f, yBase - dir * amp,
                        x + w * 0.82f, yBase - dir * amp,
                        x + w, yBase,
                    )
                    x += w
                }
                return p
            }

            val band = Path().apply {
                addPath(wavePath(h * 0.52f, h * 0.13f, phase * w, down = true))
                lineTo(2 * w, h * 0.78f)
                lineTo(-w, h * 0.78f)
                close()
            }
            drawPath(band, Color.White.copy(alpha = 0.95f))

            // cyan crest stroke rolling on top
            drawPath(
                wavePath(h * 0.36f, h * 0.09f, -phase * w, down = false),
                color = Color(0xFF67E8F9),
                style = Stroke(width = h * 0.045f, cap = StrokeCap.Round),
            )
            // soft echo below
            drawPath(
                wavePath(h * 0.72f, h * 0.07f, phase * w * 0.6f, down = true),
                color = Color.White.copy(alpha = 0.45f),
                style = Stroke(width = h * 0.035f, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Full-bleed waves that rush in from the left — the intro backdrop.
 * The cyan/blue bands sweep across at entry, then roll gently.
 */
@Composable
fun WaveIntroBackdrop(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val rush = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduce) rush.snapTo(1f)
        else rush.animateTo(1f, animationSpec = tween(900, easing = FastOutSlowInEasing))
    }
    val roll = if (reduce) 0f else {
        rememberInfiniteTransition(label = "waveRoll").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(5200, easing = LinearEasing),
            ),
            label = "roll",
        ).value
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val off = -w + rush.value * w

        fun crest(y: Float, amp: Float, shift: Float): Path {
            val p = Path()
            p.moveTo(-2 * w + shift, y)
            var x = -2 * w + shift
            while (x < 3 * w) {
                p.cubicTo(x + w * 0.18f, y - amp, x + w * 0.32f, y + amp, x + w * 0.5f, y)
                p.cubicTo(x + w * 0.68f, y - amp, x + w * 0.82f, y + amp, x + w, y)
                x += w
            }
            return p
        }
        fun band(y: Float, amp: Float, shift: Float): Path = Path().apply {
            addPath(crest(y, amp, shift))
            lineTo(3 * w, h)
            lineTo(-2 * w, h)
            close()
        }

        // blue back band
        drawPath(
            band(h * 0.62f, h * 0.05f, off + roll * w * 0.35f),
            Color(0xFF2563EB).copy(alpha = 0.40f),
        )
        // cyan front band with white crest
        val frontShift = off * 1.12f + roll * w * 0.55f
        drawPath(
            band(h * 0.73f, h * 0.055f, frontShift),
            Color(0xFF35D6F4).copy(alpha = 0.55f),
        )
        drawPath(
            crest(h * 0.73f, h * 0.055f, frontShift),
            Color.White.copy(alpha = 0.85f),
            style = Stroke(width = h * 0.007f, cap = StrokeCap.Round),
        )
    }
}
