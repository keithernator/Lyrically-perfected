package com.lyrically.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.SearchRepository
import com.lyrically.player.data.Track
import com.lyrically.player.data.TrackSource
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Artwork
import com.lyrically.player.ui.TrackRow
import com.lyrically.player.ui.revealOnEnter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun backendFor(t: Track): SearchRepository.Backend = when {
    t.id.startsWith("yt-") -> SearchRepository.Backend.YOUTUBE
    t.id.startsWith("spotify-") -> SearchRepository.Backend.SPOTIFY
    t.id.startsWith("itunes-") -> SearchRepository.Backend.ITUNES
    else -> SearchRepository.Backend.AUDIUS
}

/**
 * Artist page ("View artist"): the artist's songs plus an Albums row built
 * from tracks that carry album metadata. Online seeds search the track's own
 * backend; local/bundled/offline seeds filter the device library.
 */
@Composable
fun ArtistScreen(
    listState: LazyListState,
    seed: Track?,
    libraryTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onOpenAlbum: (String, List<Track>) -> Unit,
) {
    val context = LocalContext.current
    var tracks by remember(seed?.id) { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember(seed?.id) { mutableStateOf(true) }

    LaunchedEffect(seed?.id) {
        val s = seed
        if (s == null) {
            loading = false
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            when (s.source) {
                TrackSource.BUNDLED, TrackSource.LOCAL, TrackSource.OFFLINE ->
                    libraryTracks.filter { it.artist.equals(s.artist, ignoreCase = true) }
                else -> runCatching {
                    SearchRepository.search(context, s.artist, backendFor(s))
                        .filter {
                            it.artist.contains(s.artist, ignoreCase = true) ||
                                s.artist.contains(it.artist, ignoreCase = true)
                        }
                }.getOrDefault(emptyList())
            }.distinctBy { it.id }
        }
        tracks = result
        loading = false
    }

    val albums = remember(tracks) {
        tracks.filter { it.album.isNotBlank() }.groupBy { it.album }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "artist-head") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Text(
                    "ARTIST",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(
                        seed?.artworkUri,
                        modifier = Modifier.size(72.dp),
                        cornerRadius = 20.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            seed?.artist ?: "Unknown artist",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.03).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when {
                                loading -> "Loading songs…"
                                else -> "${tracks.size} songs"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { onPlayQueue(tracks, 0) }) {
                        Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Play all")
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item(key = "albums-head") {
                Text(
                    "Albums",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.revealOnEnter(60),
                )
            }
            item(key = "albums-row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums.entries.toList(), key = { it.key }) { entry ->
                        val cover = entry.value.firstOrNull()?.artworkUri
                        Column(
                            Modifier
                                .width(132.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenAlbum(entry.key, entry.value) }
                                .padding(2.dp),
                        ) {
                            Artwork(cover, modifier = Modifier.size(132.dp), cornerRadius = 16.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                entry.key,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${entry.value.size} songs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item(key = "songs-head") {
            Text(
                "Songs",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.revealOnEnter(100),
            )
        }

        if (loading) {
            item(key = "artist-loading") {
                CircularProgressIndicator(Modifier.padding(24.dp))
            }
        } else if (tracks.isEmpty()) {
            item(key = "artist-empty") {
                Text(
                    "No songs found for this artist here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }

        itemsIndexed(tracks, key = { _, t -> "artist-${t.id}" }) { i, t ->
            TrackRow(
                track = t,
                active = t.id == currentTrackId,
                isPlaying = isPlaying,
                delayMillis = (i % 6) * 70,
                onClick = { onPlayQueue(tracks, i) },
            )
        }
    }
}

/**
 * Album page ("View album"): album header + its track list. Falls back to an
 * "$album $artist" search when only the names are known.
 */
@Composable
fun AlbumScreen(
    listState: LazyListState,
    albumName: String,
    seed: Track?,
    initialTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
) {
    val context = LocalContext.current
    var tracks by remember(albumName, seed?.id) { mutableStateOf(initialTracks) }
    var loading by remember(albumName, seed?.id) {
        mutableStateOf(initialTracks.isEmpty() && albumName.isNotBlank())
    }

    LaunchedEffect(albumName, seed?.id) {
        if (initialTracks.isNotEmpty() || albumName.isBlank()) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching {
                SearchRepository.search(context, "$albumName ${seed?.artist ?: ""}", backendFor(seed ?: return@runCatching emptyList()))
                    .filter { it.album.contains(albumName, ignoreCase = true) }
            }.getOrDefault(emptyList())
        }
        tracks = result.ifEmpty {
            listOfNotNull(seed)
        }
        loading = false
    }

    val cover = tracks.firstOrNull()?.artworkUri ?: seed?.artworkUri

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "album-head") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Text(
                    "ALBUM",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(cover, modifier = Modifier.size(72.dp), cornerRadius = 16.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            albumName.ifBlank { "Album" },
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.03).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            seed?.artist ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { onPlayQueue(tracks, 0) }) {
                        Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Play all")
                    }
                }
            }
        }

        if (loading) {
            item(key = "album-loading") {
                CircularProgressIndicator(Modifier.padding(24.dp))
            }
        } else if (tracks.isEmpty()) {
            item(key = "album-empty") {
                Text(
                    "No songs found for this album here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }

        itemsIndexed(tracks, key = { _, t -> "album-${t.id}" }) { i, t ->
            TrackRow(
                track = t,
                active = t.id == currentTrackId,
                isPlaying = isPlaying,
                delayMillis = (i % 6) * 70,
                onClick = { onPlayQueue(tracks, i) },
            )
        }
    }
}
