package com.lyrically.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.Playlist
import com.lyrically.player.data.Track
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Artwork
import com.lyrically.player.ui.revealOnEnter
import com.lyrically.player.ui.TrackRow

@Composable
fun PlaylistsScreen(
    listState: LazyListState,
    playlists: List<Playlist>,
    openPlaylistId: String?,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRemoveTrack: (String, String) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
) {
    var createOpen by remember { mutableStateOf(false) }

    if (createOpen) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createOpen = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreate(name)
                    createOpen = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { createOpen = false }) { Text("Cancel") }
            },
        )
    }

    val detail = playlists.firstOrNull { it.id == openPlaylistId }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (detail != null) {
            item(key = "detail-head") {
                Column(Modifier.revealOnEnter()) {
                    Text(
                        detail.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.03).sp,
                    )
                    Text(
                        "${detail.tracks.size} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onPlayQueue(detail.tracks, 0) },
                            enabled = detail.tracks.isNotEmpty(),
                        ) {
                            Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play all")
                        }
                        OutlinedButton(onClick = { onDelete(detail.id) }) {
                            Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete playlist")
                        }
                    }
                }
            }
            if (detail.tracks.isEmpty()) {
                item(key = "detail-empty") {
                    Text(
                        "No songs yet — open a song and tap “Playlist” to add it here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                }
            }
            itemsIndexed(detail.tracks, key = { _, t -> t.id }) { i, t ->
                TrackRow(
                    track = t,
                    active = t.id == currentTrackId,
                    isPlaying = isPlaying,
                    delayMillis = (i % 6) * 60,
                    onClick = { onPlayQueue(detail.tracks, i) },
                    trailing = {
                        IconButton(onClick = { onRemoveTrack(detail.id, t.id) }) {
                            Icon(AppIcons.Close, contentDescription = "Remove from playlist")
                        }
                    },
                )
            }
        } else {
            item(key = "list-head") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.revealOnEnter()) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "PLAYLISTS",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 0.16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Your collections",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.03).sp,
                        )
                    }
                    OutlinedButton(onClick = { createOpen = true }) {
                        Icon(AppIcons.Plus, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New")
                    }
                }
            }
            if (playlists.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Create your first playlist and fill it with songs from anywhere in the app.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                }
            }
            itemsIndexed(playlists, key = { _, p -> p.id }) { i, p ->
                Card(
                    onClick = { onOpenPlaylist(p.id) },
                    modifier = Modifier.fillMaxWidth().revealOnEnter(i * 60),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(
                            p.tracks.firstOrNull()?.artworkUri,
                            modifier = Modifier.size(56.dp),
                            cornerRadius = 13.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                p.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                "${p.tracks.size} songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            AppIcons.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
