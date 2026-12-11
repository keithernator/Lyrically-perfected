package com.lyrically.player.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.lyrically.player.data.SortMode
import com.lyrically.player.data.SearchRepository
import com.lyrically.player.data.Track
import com.lyrically.player.data.TrackSource
import com.lyrically.player.data.formatTime
import com.lyrically.player.player.PlayerState
import kotlinx.coroutines.launch

/* ----------------------------------------------------- track row */

@Composable
fun TrackRow(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    delayMillis: Int,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else if (hovered) 1.014f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "rowScale",
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .revealOnEnter(delayMillis)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (pressed) 10.dp else 2.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                track.artworkUri,
                modifier = Modifier.size(58.dp),
                cornerRadius = 13.dp,
            )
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
                    modifier = Modifier.padding(horizontal = 10.dp),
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

/* ----------------------------------------------------- library */

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    sortMode: SortMode,
    listState: LazyListState,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onDownload: (Track) -> Unit,
) {
    val sorted = remember(tracks, sortMode) {
        when (sortMode) {
            SortMode.FEATURED -> tracks
            SortMode.TITLE -> tracks.sortedBy { it.title.lowercase() }
            SortMode.DURATION -> tracks.sortedByDescending { it.durationSec }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Text(
                    "LIBRARY",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Songs for every mood",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.03).sp,
                )
                Text(
                    "${tracks.size} tracks · bundled + saved songs play offline",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
            }
        }
        itemsIndexed(sorted, key = { _, t -> t.id }) { i, t ->
            TrackRow(
                track = t,
                active = t.id == currentTrackId,
                isPlaying = isPlaying,
                delayMillis = (i % 6) * 70,
                onClick = { onPlayQueue(sorted, i) },
                trailing = {
                    when {
                        t.id in downloadedIds -> Icon(
                            AppIcons.Check,
                            contentDescription = "Saved offline",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp).size(18.dp),
                        )

                        t.id in downloadingIds -> CircularProgressIndicator(
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )

                        t.downloadUri != null -> IconButton(onClick = { onDownload(t) }) {
                            Icon(AppIcons.Download, contentDescription = "Save for offline")
                        }
                    }
                },
            )
        }
    }
}

/* ----------------------------------------------------- search */

@Composable
fun SearchScreen(
    listState: LazyListState,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onDownload: (Track) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var backend by remember { mutableStateOf(SearchRepository.Backend.AUDIUS) }
    var backendOpen by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        if (backend == SearchRepository.Backend.YOUTUBE) {
            val url = "https://www.youtube.com/results?search_query=" +
                java.net.URLEncoder.encode(q, "UTF-8")
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
            }
            return
        }
        scope.launch {
            loading = true
            error = null
            results = try {
                SearchRepository.search(q, backend)
            } catch (e: Exception) {
                error = e.message?.takeIf { it.isNotBlank() }
                    ?: "Search failed — check your connection and try again."
                emptyList()
            }
            loading = false
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "search-head") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Text(
                    "ONLINE SEARCH",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Find new music",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.03).sp,
                )
                Text(
                    "Stream from Audius or iTunes — or open results on YouTube. Downloaded songs move to your offline Library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    label = { Text("Search songs, artists…") },
                    trailingIcon = {
                        IconButton(onClick = { search() }, enabled = !loading) {
                            Icon(AppIcons.Search, contentDescription = "Search")
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                )

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        OutlinedButton(onClick = { backendOpen = true }) {
                            Text(backend.label)
                            Icon(AppIcons.ArrowUp, contentDescription = null, modifier = Modifier.size(0.dp))
                        }
                        DropdownMenu(expanded = backendOpen, onDismissRequest = { backendOpen = false }) {
                            SearchRepository.Backend.entries.forEach { b ->
                                DropdownMenuItem(
                                    text = { Text(b.label) },
                                    trailingIcon = {
                                        if (b == backend) Icon(AppIcons.Check, contentDescription = null)
                                    },
                                    onClick = {
                                        backend = b
                                        backendOpen = false
                                        if (b != SearchRepository.Backend.YOUTUBE) search()
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }

                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (results.isEmpty() && !loading && error == null) {
            item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().revealOnEnter().padding(vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        AppIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Search the web for music to play and save offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        itemsIndexed(results, key = { _, t -> t.id }) { i, t ->
            TrackRow(
                track = t,
                active = t.id == currentTrackId,
                isPlaying = isPlaying,
                delayMillis = (i % 6) * 70,
                onClick = { onPlayQueue(results, i) },
                trailing = {
                    when {
                        t.id in downloadedIds -> Icon(
                            AppIcons.Check,
                            contentDescription = "Saved offline",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp).size(18.dp),
                        )

                        t.id in downloadingIds -> CircularProgressIndicator(
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )

                        else -> IconButton(onClick = { onDownload(t) }) {
                            Icon(AppIcons.Download, contentDescription = "Save for offline")
                        }
                    }
                },
            )
        }
    }
}

/* ----------------------------------------------------- mini player */

@Composable
fun MiniPlayer(
    state: PlayerState,
    track: Track?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 16.dp,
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
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(track?.artworkUri, modifier = Modifier.size(44.dp), cornerRadius = 10.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        track?.title ?: "Nothing playing",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track?.artist ?: "Tap to open the player",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(AppIcons.Next, contentDescription = "Next track")
                }
            }
        }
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
            // Rotating vinyl-style cover while playing
            val rotation by rememberInfiniteTransition(label = "rot").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(16_000, easing = LinearEasing),
                ),
                label = "rotDeg",
            )
            Artwork(
                track?.artworkUri,
                modifier = Modifier
                    .size(260.dp)
                    .graphicsLayer {
                        rotationZ = if (state.isPlaying && !reduce) rotation else 0f
                    },
                cornerRadius = 260.dp,
            )
            Spacer(Modifier.height(26.dp))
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
            Spacer(Modifier.height(20.dp))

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
                    formatTime(state.position),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatTime(state.duration),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))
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
                FilledIconButton(
                    onClick = { if (state.isPlaying) controller.pause() else controller.play() },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(34.dp),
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

            if (track != null && track.source == TrackSource.ONLINE) {
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                when {
                    track.id in downloadedIds -> OutlinedButton(onClick = {}, enabled = false) {
                        Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Saved for offline")
                    }

                    track.id in downloadingIds -> OutlinedButton(onClick = {}, enabled = false) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Downloading…")
                    }

                    else -> OutlinedButton(onClick = { onDownload(track) }) {
                        Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save for offline")
                    }
                }
            }
        }
    }
}
