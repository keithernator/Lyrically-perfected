package com.lyrically.player.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lyrically.player.data.SortMode
import com.lyrically.player.data.Track
import com.lyrically.player.data.TrackSource
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.revealOnEnter
import com.lyrically.player.ui.TrackRow

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    listState: LazyListState,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    scanning: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onDownload: (Track) -> Unit,
    onScanLocal: () -> Unit,
    onOpenPlaylists: () -> Unit,
) {
    val context = LocalContext.current
    var sortOpen by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(SortMode.FEATURED) }

    val audioPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onScanLocal() }

    // Automatically scan the phone for songs on first open (with permission).
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) onScanLocal()
    }

    val sorted = remember(tracks, sortMode) {
        when (sortMode) {
            SortMode.FEATURED -> tracks
            SortMode.TITLE -> tracks.sortedBy { it.title.lowercase() }
            SortMode.DURATION -> tracks.sortedByDescending { it.durationSec }
        }
    }
    val local = sorted.filter { it.source == TrackSource.LOCAL }
    val offline = sorted.filter { it.source == TrackSource.OFFLINE }
    val rest = sorted.filter {
        it.source == TrackSource.BUNDLED || it.source == TrackSource.ONLINE || it.source == TrackSource.YOUTUBE
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "LIBRARY",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 0.16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Everything you can play",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.03).sp,
                        )
                        Text(
                            "${tracks.size} tracks · offline ready",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        OutlinedButton(onClick = { sortOpen = true }) {
                            Icon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(sortMode.label)
                        }
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            SortMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m.label) },
                                    trailingIcon = {
                                        if (m == sortMode) Icon(AppIcons.Check, contentDescription = null)
                                    },
                                    onClick = {
                                        sortMode = m
                                        sortOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) onScanLocal() else permissionLauncher.launch(audioPermission)
                    }) {
                        if (scanning) {
                            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (scanning) "Scanning phone…" else "Find songs on this phone")
                    }
                    OutlinedButton(onClick = onOpenPlaylists) {
                        Icon(AppIcons.Plus, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Playlists")
                    }
                }
            }
        }

        if (local.isNotEmpty()) {
            item(key = "local-head") {
                Text(
                    "On this phone",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.revealOnEnter(),
                )
            }
            itemsIndexed(local, key = { _, t -> t.id }) { i, t ->
                TrackRow(
                    track = t,
                    active = t.id == currentTrackId,
                    isPlaying = isPlaying,
                    delayMillis = (i % 6) * 60,
                    onClick = { onPlayQueue(local, i) },
                )
            }
        }

        if (offline.isNotEmpty()) {
            item(key = "offline-head") {
                Text(
                    "Saved for offline",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.revealOnEnter(),
                )
            }
            itemsIndexed(offline, key = { _, t -> t.id }) { i, t ->
                TrackRow(
                    track = t,
                    active = t.id == currentTrackId,
                    isPlaying = isPlaying,
                    delayMillis = (i % 6) * 60,
                    onClick = { onPlayQueue(offline, i) },
                )
            }
        }

        if (rest.isNotEmpty()) {
            item(key = "rest-head") {
                Text(
                    "Demo & streaming",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.revealOnEnter(),
                )
            }
            itemsIndexed(rest, key = { _, t -> t.id }) { i, t ->
                TrackRow(
                    track = t,
                    active = t.id == currentTrackId,
                    isPlaying = isPlaying,
                    delayMillis = (i % 6) * 60,
                    onClick = { onPlayQueue(rest, i) },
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
}
