package com.lyrically.player.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import android.widget.Toast
import com.lyrically.player.data.Ai
import com.lyrically.player.data.AiFixes
import com.lyrically.player.data.Aligner
import com.lyrically.player.data.LyricLine
import com.lyrically.player.data.LyricOffsets
import com.lyrically.player.data.LyricPicks
import com.lyrically.player.data.LyricsHub
import com.lyrically.player.data.LyricsParser
import com.lyrically.player.data.LyricsRepository
import com.lyrically.player.data.LyricsResult
import com.lyrically.player.data.LyricsProviders
import com.lyrically.player.data.Settings
import com.lyrically.player.data.Track
import com.lyrically.player.data.TrackSource
import com.lyrically.player.data.Translate
import com.lyrically.player.data.formatTime
import com.lyrically.player.player.BeatBus
import com.lyrically.player.player.PlayerState
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* ----------------------------------------------------- mini player */

@Composable
fun MiniPlayer(
    state: PlayerState,
    track: Track?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 3.dp,
        shadowElevation = 16.dp,
        shape = RoundedCornerShape(22.dp),
    ) {
        Column {
            LinearProgressIndicator(
                progress = {
                    if (state.duration > 0) state.position.toFloat() / state.duration else 0f
                },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpand)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(track?.artworkUri, modifier = Modifier.size(46.dp), cornerRadius = 12.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        track?.title ?: "Nothing playing",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track?.artist ?: "Tap for the full player",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MiniCircleButton(onClick = onPrev) {
                    Icon(AppIcons.Prev, contentDescription = "Previous")
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MiniCircleButton(onClick = onNext) {
                    Icon(AppIcons.Next, contentDescription = "Next")
                }
            }
        }
    }
}

@Composable
private fun MiniCircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/* ----------------------------------------------------- full player sheet */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    track: Track?,
    state: PlayerState,
    controller: MediaController,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onDownload: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenExternal: (Track) -> Unit,
    onActions: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduce = LocalReduceMotion.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Rotating vinyl-style cover while playing (animation clock only
            // runs while actually playing — perf)
            val rotation = if (state.isPlaying && !reduce) {
                rememberInfiniteTransition(label = "rot").animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(16_000, easing = LinearEasing),
                    ),
                    label = "rotDeg",
                ).value
            } else {
                0f
            }
            Artwork(
                track?.artworkUri,
                modifier = Modifier
                    .size(230.dp)
                    .graphicsLayer {
                        rotationZ = if (state.isPlaying && !reduce) rotation else 0f
                    },
                cornerRadius = 230.dp,
            )
            Spacer(Modifier.height(22.dp))
            Text(
                track?.title ?: "Nothing playing",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                track?.artist ?: "",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            var scrub by remember { mutableStateOf<Float?>(null) }
            val frac = scrub
                ?: if (state.duration > 0) state.position.toFloat() / state.duration else 0f
            Slider(
                value = frac.coerceIn(0f, 1f),
                onValueChange = { scrub = it },
                onValueChangeFinished = {
                    scrub?.let { controller.seekTo((it * state.duration).toLong()) }
                    scrub = null
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    formatTime(state.position / 1000),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatTime(state.duration / 1000),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(onClick = { controller.shuffleModeEnabled = !state.shuffle }) {
                    Icon(
                        AppIcons.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffle) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { controller.seekToPrevious() }) {
                    Icon(AppIcons.Prev, contentDescription = "Previous")
                }
                Box(
                    Modifier
                        .size(70.dp)
                        .pressScale()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            if (state.isPlaying) controller.pause() else controller.play()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = { controller.seekToNext() }) {
                    Icon(AppIcons.Next, contentDescription = "Next")
                }
                IconButton(onClick = {
                    controller.repeatMode = when (state.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) AppIcons.RepeatOne else AppIcons.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            /* -------- lyrics + quick actions -------- */
            if (track != null) {
                Spacer(Modifier.height(18.dp))
                // while scrubbing, the lyrics follow the slider live
                val lyricPos = (scrub?.let { it * state.duration } ?: state.position.toFloat()).toLong()
                SyncedLyrics(track, lyricPos)
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { onAddToPlaylist(track) }) {
                        Icon(AppIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Playlist")
                    }
                    OutlinedButton(onClick = { onActions(track) }) {
                        Icon(AppIcons.Lines, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("More")
                    }
                    if ((track.source == TrackSource.ONLINE || track.source == TrackSource.YOUTUBE) && track.webUri != null) {
                        OutlinedButton(onClick = { onOpenExternal(track) }) {
                            Icon(AppIcons.External, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open source")
                        }
                    }
                    if (track.source == TrackSource.ONLINE || track.source == TrackSource.YOUTUBE) {
                        when {
                            track.id in downloadedIds -> OutlinedButton(onClick = {}, enabled = false) {
                                Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Saved")
                            }

                            track.id in downloadingIds -> OutlinedButton(onClick = {}, enabled = false) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Saving…")
                            }

                            track.downloadUri != null -> OutlinedButton(onClick = { onDownload(track) }) {
                                Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Offline")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(track: Track, positionMs: Long) {
    val context = LocalContext.current
    val reduce = LocalReduceMotion.current
    val lang = remember { Settings.lyricsLanguage(context) }
    val wantTranslation = remember { Settings.translationEnabled(context) }

    var result by remember(track.id) { mutableStateOf<LyricsResult?>(null) }
    var subs by remember(track.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var loading by remember(track.id) { mutableStateOf(true) }
    // Per-song timing offset: shifts the lyric timeline later (+) or earlier
    // (−) to match sources whose timestamps run slightly off.
    var offsetMs by remember(track.id) { mutableStateOf(LyricOffsets.get(context, track.id)) }
    // Source comparison: every provider's lyrics for this song, side by side.
    val scope = rememberCoroutineScope()
    var compare by remember(track.id) { mutableStateOf(false) }
    var comparing by remember(track.id) { mutableStateOf(false) }
    var candidates by remember(track.id) { mutableStateOf<List<LyricsResult>>(emptyList()) }

    // AI assistance (FreeAI by default): find / correct / check lyrics.
    var aiTask by remember(track.id) { mutableStateOf("") }   // "" when idle
    var aiVerdict by remember(track.id) { mutableStateOf<Ai.Verdict?>(null) }
    var aiFixText by remember(track.id) { mutableStateOf<String?>(null) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun aiSearchLyrics() {
        if (!Ai.available(context)) {
            toast("AI help needs a key — Settings → AI assistant (AI-KEY)")
            return
        }
        aiTask = "Searching with AI…"
        scope.launch {
            when (val r = Ai.findLyrics(context, track)) {
                is Ai.Result.Ok -> {
                    val parsed = LyricsProviders.sanitize(LyricsParser.parse(r.value))
                    if (parsed.isEmpty()) {
                        toast("AI returned nothing usable (AI-EMPTY)")
                    } else {
                        val found = LyricsResult("AI · " + Ai.label(context), parsed)
                        result = Aligner.maybeAlign(context, track, found) ?: found
                        LyricsRepository.invalidate(track.id)
                        toast("Lyrics found by " + Ai.label(context) + " ✓")
                    }
                }
                is Ai.Result.Err -> toast("AI search failed — ${r.code}: ${r.message}")
            }
            aiTask = ""
        }
    }

    fun aiCorrectLyrics() {
        val cur = result ?: return
        if (cur.source == "—" || cur.lines.isEmpty()) return
        if (!Ai.available(context)) {
            toast("AI help needs a key — Settings → AI assistant (AI-KEY)")
            return
        }
        aiTask = "Correcting with AI…"
        scope.launch {
            when (val r = Ai.correctLyrics(context, track, cur.plain())) {
                is Ai.Result.Ok -> aiFixText = r.value
                is Ai.Result.Err -> toast("AI correction failed — ${r.code}: ${r.message}")
            }
            aiTask = ""
        }
    }

    fun applyAiFix() {
        val cur = result ?: return
        val corrected = aiFixText ?: return
        aiFixText = null
        val correctedLines = LyricsParser.parse(corrected)
        if (correctedLines.isEmpty()) {
            toast("AI returned nothing usable (AI-EMPTY)")
            return
        }
        val newSource = if (cur.source.contains("AI corrected")) cur.source
        else cur.source + " · AI corrected"
        val out = if (cur.timed && correctedLines.size == cur.lines.size) {
            // Keep the timings, swap in the corrected words.
            cur.lines.mapIndexed { i, l ->
                val t = correctedLines[i].text
                l.copy(text = t, wordStarts = if (t == l.text) l.wordStarts else null)
            }
        } else {
            LyricsProviders.sanitize(correctedLines)
        }
        AiFixes.set(context, track.id, newSource, out)
        result = LyricsResult(newSource, out)
        LyricsRepository.invalidate(track.id)
        toast("Lyrics corrected by " + Ai.label(context) + " ✓")
    }

    fun aiCheckLyrics() {
        val cur = result ?: return
        if (cur.source == "—" || cur.lines.isEmpty()) return
        if (!Ai.available(context)) {
            toast("AI help needs a key — Settings → AI assistant (AI-KEY)")
            return
        }
        aiTask = "Checking with AI…"
        scope.launch {
            when (val r = Ai.checkLyrics(context, track, cur.plain())) {
                is Ai.Result.Ok -> aiVerdict = r.value
                is Ai.Result.Err -> toast("AI check failed — ${r.code}: ${r.message}")
            }
            aiTask = ""
        }
    }

    /** Ask the AI chat (bubble) to fix lyrics that don't follow or glow. */
    fun fixTimingWithAi() {
        LyricsHub.chatRequest.value =
            "The lyrics for \"" + track.title + "\" don't follow or glow. Use your tools to fix it."
    }

    // Publish what the panel shows to the AI chat's tools (AiTools.kt) and
    // install live apply-hooks while the panel is on screen.
    DisposableEffect(track.id) {
        LyricsHub.panelOpen.value = true
        LyricsHub.applyResult = { r -> result = r }
        LyricsHub.applyOffset = { v -> offsetMs = v }
        onDispose {
            LyricsHub.panelOpen.value = false
            LyricsHub.applyResult = null
            LyricsHub.applyOffset = null
            LyricsHub.result.value = null
        }
    }
    LaunchedEffect(track.id, result, offsetMs) {
        LyricsHub.track.value = track
        LyricsHub.result.value = result
        LyricsHub.offsetMs.value = offsetMs
    }

    LaunchedEffect(track.id) {
        loading = true
        result = LyricsRepository.forTrack(context, track)
        loading = false
    }

    // Lazily translate lines that came without a translation.
    LaunchedEffect(result, lang, wantTranslation) {
        val res = result ?: return@LaunchedEffect
        if (!wantTranslation || lang.isBlank()) return@LaunchedEffect
        if (res.source == "—") return@LaunchedEffect // no lyrics → nothing to translate
        val lines = res.lines
        for ((i, line) in lines.withIndex()) {
            if (i > 60) break
            if (line.sub != null || line.text.isBlank()) continue
            val t = Translate.line(context, line.text, lang) ?: continue
            subs = subs + (i to t)
            Translate.breathe()
        }
    }

    val lines = result?.lines ?: emptyList()
    val timed = result?.timed == true
    // + offset pushes the lyrics later, − pulls them earlier; both the line
    // match and the karaoke fill below use this shifted time.
    val matchMs = positionMs - offsetMs
    val activeIdx = if (timed) {
        var idx = -1
        for (i in lines.indices) {
            val t = lines[i].timeMs
            if (t <= matchMs) idx = i else break
        }
        idx
    } else -1

    // The body below is a separate composable so this 250 ms position tick
    // only recomputes the active index — the lyric list itself recomposes
    // only when the active line or content actually changes. The karaoke
    // fill reads the position through this stable State (only that line
    // re-renders each tick).
    val posState = rememberUpdatedState(matchMs)
    SyncedLyricsBody(
        result = result,
        subs = subs,
        loading = loading,
        activeIdx = activeIdx,
        posState = posState,
        offsetMs = offsetMs,
        onOffsetChange = {
            offsetMs = it
            LyricOffsets.set(context, track.id, it)
        },
        onPickSource = {
            // Compare every provider's lyrics for this song side by side
            // and keep the one you like.
            compare = true
            if (candidates.isEmpty() && !comparing) {
                comparing = true
                scope.launch {
                    candidates = LyricsProviders.fetchAll(context, track)
                    comparing = false
                }
            }
        },
        aiAvailable = remember(track.id) { Ai.available(context) },
        aiTask = aiTask,
        onAiSearch = ::aiSearchLyrics,
        onAiFix = ::aiCorrectLyrics,
        onAiCheck = ::aiCheckLyrics,
        onAiFixTiming = ::fixTimingWithAi,
    )

    // ---- source comparison: every provider's lyrics, side by side ----
    if (compare) {
        Dialog(onDismissRequest = { compare = false }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Compare lyrics sources",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Timed sources follow the song line by line; plain text doesn't. " +
                            "Your pick is remembered for this song.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    when {
                        comparing -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Asking every source…", style = MaterialTheme.typography.bodyMedium)
                        }

                        candidates.isEmpty() -> Text(
                            "No source has lyrics for this song.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        else -> Row(
                            Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (c in candidates) {
                                val using = result?.source == c.source
                                Column(Modifier.width(272.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            c.source,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            if (c.timed) "⏱ follows" else "plain text",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (c.timed) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            LyricPicks.set(context, track.id, c.source)
                                            // Picking a source replaces any saved AI correction.
                                            AiFixes.clear(context, track.id)
                                            result = c
                                            compare = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (using) "✓ Using these" else "Use these lyrics")
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Column(
                                        Modifier
                                            .heightIn(max = 380.dp)
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        for (line in c.lines) {
                                            if (line.text.isBlank()) continue
                                            Text(
                                                line.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                lineHeight = 22.sp,
                                            )
                                            line.sub?.let {
                                                Text(
                                                    it,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Spacer(Modifier.height(7.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- AI check verdict: does this text belong to this song? ----
    aiVerdict?.let { v ->
        Dialog(onDismissRequest = { aiVerdict = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "AI lyric check — " + Ai.label(context),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(10.dp))
                    val (icon, verdictTitle) = when (v.match) {
                        "MATCH" -> "✓" to "These look like the right lyrics"
                        "MISMATCH" -> "✗" to "These may belong to a different song"
                        else -> "?" to "The AI isn't sure"
                    }
                    Text(
                        "$icon  $verdictTitle",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (v.match == "MATCH") MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        v.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            aiVerdict = null
                            aiCorrectLyrics()
                        }) { Text("Correct with AI") }
                        OutlinedButton(onClick = { aiVerdict = null }) { Text("Close") }
                    }
                }
            }
        }
    }

    // ---- AI correction preview: apply or discard ----
    aiFixText?.let { fixed ->
        Dialog(onDismissRequest = { aiFixText = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "AI correction — " + Ai.label(context),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Check the text, then apply it. Timings are kept where the lines match.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        for (line in LyricsParser.parse(fixed)) {
                            if (line.text.isBlank()) continue
                            Text(
                                line.text,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { applyAiFix() }) { Text("Use corrected lyrics") }
                        OutlinedButton(onClick = { aiFixText = null }) { Text("Cancel") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsBody(
    result: LyricsResult?,
    subs: Map<Int, String>,
    loading: Boolean,
    activeIdx: Int,
    posState: State<Long> = remember { mutableStateOf(0L) },
    offsetMs: Int = 0,
    onOffsetChange: (Int) -> Unit = {},
    onPickSource: () -> Unit = {},
    aiAvailable: Boolean = false,
    aiTask: String = "",
    onAiSearch: () -> Unit = {},
    onAiFix: () -> Unit = {},
    onAiCheck: () -> Unit = {},
    onAiFixTiming: () -> Unit = {},
) {
    val reduce = LocalReduceMotion.current
    val lowPower = LocalLowBattery.current
    val lines = result?.lines ?: emptyList()
    val timed = result?.timed == true

    val listState = rememberLazyListState()
    val surfaceTint = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    val topFade = remember(surfaceTint) {
        Brush.verticalGradient(listOf(surfaceTint, Color.Transparent))
    }
    val bottomFade = remember(surfaceTint) {
        Brush.verticalGradient(listOf(Color.Transparent, surfaceTint))
    }
    LaunchedEffect(activeIdx, lines.size) {
        if (!timed || activeIdx < 0) return@LaunchedEffect
        // Follow smoothly: only scroll when the active line drifts out of the
        // comfortable top band of the viewport; dense lines don't re-jump.
        val visible = listState.layoutInfo.visibleItemsInfo
        val first = visible.firstOrNull()?.index ?: 0
        val last = visible.lastOrNull()?.index ?: 0
        if (activeIdx <= first + 1 || activeIdx >= last - 1) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Row(
                Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Lines,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Lyrics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                val res = result
                Text(
                    buildString {
                        append("Source: ")
                        append(res?.source ?: (if (loading) "…" else "—"))
                        if (res != null && res.source != "—" && !res.timed) append(" · plain text")
                    } + " ▾",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onPickSource),
                )
                if (aiAvailable) {
                    var aiMenu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { aiMenu = true }) { Text("✨ AI") }
                        DropdownMenu(expanded = aiMenu, onDismissRequest = { aiMenu = false }) {
                            val haveLyrics = res != null && res.source != "—" && res.lines.isNotEmpty()
                            DropdownMenuItem(
                                text = { Text("Make lyrics follow (AI tools)") },
                                onClick = {
                                    aiMenu = false
                                    onAiFixTiming()
                                },
                            )
                            if (!haveLyrics && !loading) {
                                DropdownMenuItem(
                                    text = { Text("Find lyrics with AI") },
                                    onClick = {
                                        aiMenu = false
                                        onAiSearch()
                                    },
                                )
                            }
                            if (haveLyrics) {
                                DropdownMenuItem(
                                    text = { Text("Correct lyrics with AI") },
                                    onClick = {
                                        aiMenu = false
                                        onAiFix()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Check these lyrics") },
                                    onClick = {
                                        aiMenu = false
                                        onAiCheck()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            val resNow = result
            if (!loading && resNow != null && resNow.source != "—" && !resNow.timed && lines.isNotEmpty()) {
                // Plain lyrics can't follow or glow — offer to let the AI fix it.
                Row(
                    Modifier
                        .padding(horizontal = 18.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f))
                        .clickable(onClick = onAiFixTiming)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "These lyrics don't follow the song",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "Fix with AI tools",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (aiTask.isNotBlank()) {
                Row(
                    Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        aiTask,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (timed && lines.isNotEmpty()) {
                Row(
                    Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Timing offset · + later · − earlier · tap value to reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "−",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (offsetMs > -300) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { if (offsetMs > -300) onOffsetChange(offsetMs - 25) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Text(
                        (if (offsetMs >= 0) "+" else "") + "$offsetMs ms",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOffsetChange(0) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    Text(
                        "+",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (offsetMs < 300) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { if (offsetMs < 300) onOffsetChange(offsetMs + 25) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 330.dp)
            ) {
                if (loading) {
                    Text(
                        "Loading lyrics…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 18.dp, end = 18.dp, top = 44.dp, bottom = 44.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        itemsIndexed(lines) { i, line ->
                            val active = i == activeIdx
                            val scale by animateFloatAsState(
                                targetValue = if (active && !reduce && !lowPower) 1.09f else 1f,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
                                label = "lyricScale",
                            )
                            val alpha by animateFloatAsState(
                                targetValue = when {
                                    !timed -> 0.92f
                                    active -> 1f
                                    activeIdx >= 0 && kotlin.math.abs(i - activeIdx) <= 2 -> 0.62f
                                    else -> 0.3f
                                },
                                animationSpec = tween(380),
                                label = "lyricAlpha",
                            )
                            val accent = MaterialTheme.colorScheme.primary
                            val mainColor = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        this.alpha = alpha
                                    }
                            ) {
                                if (active && timed && !reduce && !lowPower) {
                                    KaraokeLine(
                                        line = line,
                                        endMs = lines.drop(i + 1).firstNotNullOfOrNull { it.timeMs }
                                            ?: (line.timeMs + 4000L),
                                        posState = posState,
                                        glowColor = accent,
                                    )
                                } else {
                                    Text(
                                        line.text,
                                        fontSize = if (active) 23.sp else 18.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                        lineHeight = if (active) 30.sp else 25.sp,
                                        color = mainColor,
                                        style = if (active && !reduce && !lowPower) {
                                            TextStyle(
                                                shadow = Shadow(
                                                    color = accent.copy(alpha = 0.85f),
                                                    blurRadius = 24f,
                                                )
                                            )
                                        } else {
                                            TextStyle.Default
                                        },
                                    )
                                }
                                val sub = line.sub ?: subs[i]
                                if (sub != null) {
                                    Text(
                                        sub,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    )
                                }
                            }
                        }
                    }
                    // soft fade at the edges, like the reference lyrics view
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(38.dp)
                            .background(topFade)
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(38.dp)
                            .background(bottomFade)
                    )
                }
            }
        }
    }
}

/** One dash of the star's comet trail: dropped where the star flew, fading over ~1 s. */
private class TrailMark(val x: Float, val y: Float, val born: Long)

/** Trail dashes linger this long before they have fully faded away. */
private const val TRAIL_LIFE_NS = 1_050_000_000L

/**
 * Karaoke-style active line. Every letter smoothly brightens and gains its
 * glow exactly as the singer reaches it — unsung letters stay dim with no
 * glow at all. Where per-word timings exist the fill lands word by word;
 * otherwise it sweeps evenly across the line's duration. A little star flies
 * smoothly across at the singing point on a gentle wave, leaving a broken
 * glowing trail that forms behind it and slowly fades away like stardust;
 * its halo, ring and sparks pulse with the lyrics' word onsets.
 */
@Composable
private fun KaraokeLine(
    line: LyricLine,
    endMs: Long,
    posState: State<Long>,
    glowColor: Color,
) {
    val startMs = line.timeMs
    val pos = posState.value
    val starts = line.wordStarts
    // Active word index (-1 before the first word) — also drives the star pulse.
    var wi = -1
    if (starts != null && starts.size > 1) {
        for (j in starts.indices) {
            if (starts[j] <= pos) wi = j else break
        }
    }
    val raw: Float = run {
        if (starts != null && starts.size > 1) {
            val words = line.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val totalLen = line.text.length.toFloat().coerceAtLeast(1f)
            if (wi < 0 || words.isEmpty()) {
                0f
            } else {
                val wiC = minOf(wi, words.size - 1)
                val before = words.take(wiC).sumOf { it.length + 1 }.toFloat()
                val wLen = (words.getOrNull(wiC)?.length ?: 1).toFloat()
                val wStart = starts[minOf(wi, starts.size - 1)]
                val wEnd = if (wi + 1 < starts.size) starts[wi + 1] else endMs
                val intra = ((pos - wStart).toFloat() /
                    (wEnd - wStart).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                ((before + intra * wLen) / totalLen).coerceIn(0f, 1f)
            }
        } else {
            ((pos - startMs).toFloat() /
                (endMs - startMs).coerceAtLeast(800L).toFloat()).coerceIn(0f, 1f)
        }
    }
    // The star pops on each word onset — the words of the song are its beat,
    // read from the timed lyrics (no audio-thread tap involved).
    LaunchedEffect(wi) {
        if (wi >= 0) BeatBus.onBeat()
    }
    // tween keeps the fill gliding between the 250 ms position ticks
    val p by animateFloatAsState(
        targetValue = raw,
        animationSpec = tween(340),
        label = "karaoke",
    )

    val text = line.text
    val lit = Color.White
    val dim = Color.White.copy(alpha = 0.42f)

    // Per-letter sung fraction: each letter fades in and gains its glow as it
    // is sung — nothing behind the singing point glows.
    val annotated = remember(p, text, glowColor) {
        buildAnnotatedString {
            val posC = p * text.length
            text.forEachIndexed { i, ch ->
                if (ch == ' ') {
                    append(' ')
                } else {
                    val f = (posC - i).coerceIn(0f, 1f)
                    withStyle(
                        SpanStyle(
                            color = lerp(dim, lit, f),
                            shadow = if (f > 0.02f) {
                                Shadow(
                                    color = glowColor.copy(alpha = 0.85f * f),
                                    blurRadius = 24f * f,
                                )
                            } else {
                                null
                            },
                        )
                    ) {
                        append(ch)
                    }
                }
            }
        }
    }

    // The star flies smoothly across the line; its pop, halo and sparks
    // pulse with the word onsets of the timed lyrics.
    val beat = BeatBus.beatState.value
    val pulse = remember { Animatable(0f) }
    // Dashes the star leaves behind — they form, linger, then fade slowly.
    val trail = remember { ArrayList<TrailMark>() }
    LaunchedEffect(beat) {
        if (beat > 0) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(320))
        }
    }

    Box {
        Text(
            annotated,
            fontSize = 23.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 30.sp,
        )
        Canvas(Modifier.matchParentSize()) {
            val starAlpha =
                (minOf(p * 10f, 1f) * minOf((1f - p) * 10f, 1f)).coerceIn(0f, 1f)
            val pv = pulse.value
            val cx = size.width * p
            // Gentle undulating flight path, driven by progress (no idle clock).
            val cy = size.height * 0.44f - 3.5f * sin(p * PI * 5).toFloat() - 5f * pv

            // The trail is a living broken line, not a rigid strip: the star
            // drops a glowing dash where it flies (the line forms), and every
            // dash lingers a beat before slowly fading away like stardust.
            val now = System.nanoTime()
            val lastMark = trail.lastOrNull()
            if (lastMark == null || kotlin.math.abs(lastMark.x - cx) > 11f) {
                trail.add(TrailMark(cx, cy, now))
                if (trail.size > 40) trail.removeAt(0)
            }
            for (m in trail) {
                val age = (now - m.born).toFloat() / TRAIL_LIFE_NS
                if (age >= 1f) continue
                val fade = (1f - age) * (1f - age)
                drawLine(
                    color = glowColor.copy(alpha = (0.55f + 0.30f * pv) * fade),
                    start = Offset(m.x - 4.5f, m.y + 1f),
                    end = Offset(m.x + 4.5f, m.y + 1f),
                    strokeWidth = 3.6f * (0.55f + 0.45f * fade),
                    cap = StrokeCap.Round,
                )
            }

            if (starAlpha > 0.01f) {

                // Beat ring: a soft shockwave ring snaps out on every beat.
                if (pv > 0.02f) {
                    drawCircle(
                        color = glowColor.copy(alpha = 0.45f * pv * starAlpha),
                        radius = 9.5f * (1.5f + 3.4f * (1f - pv)),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.2f),
                    )
                }

                // Soft halo + the star itself (pops bigger on the beat).
                val halo = 5.2f * (1f + 0.55f * pv)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = (0.45f + 0.35f * pv) * starAlpha),
                            glowColor.copy(alpha = 0f),
                        ),
                        center = Offset(cx, cy),
                        radius = halo * 2.6f,
                    ),
                    radius = halo * 2.6f,
                    center = Offset(cx, cy),
                )
                val r = 9.5f * (1f + 0.32f * pv)
                val path = Path()
                for (i in 0 until 10) {
                    val ang = -PI / 2 + i * PI / 5
                    val rad = if (i % 2 == 0) r else r * 0.44f
                    val px = cx + (rad * cos(ang)).toFloat()
                    val py = cy + (rad * sin(ang)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color = Color(0xFFEAFDFF).copy(alpha = starAlpha))

                // Sparks fly outward on each beat.
                if (pv > 0.03f) {
                    for (k in 0 until 4) {
                        val a = -0.6f - k * 1.35f
                        val dist = r * (1.3f + 2.6f * (1f - pv))
                        drawCircle(
                            color = glowColor.copy(alpha = 0.8f * pv * starAlpha),
                            radius = 1.8f + k * 0.6f,
                            center = Offset(
                                cx + cos(a) * dist,
                                cy + sin(a) * dist,
                            ),
                        )
                    }
                }
            }
        }
    }
}
