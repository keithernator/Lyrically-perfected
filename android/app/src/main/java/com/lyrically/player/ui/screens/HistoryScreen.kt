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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.HistoryEntry
import com.lyrically.player.data.Track
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Artwork
import com.lyrically.player.ui.revealOnEnter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    listState: LazyListState,
    history: List<HistoryEntry>,
    currentTrackId: String?,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onClear: () -> Unit,
) {
    val fmt = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "head") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.revealOnEnter()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "HISTORY",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.16.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "What you played",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.03).sp,
                    )
                    Text(
                        "Feeds Continue listening and For you",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (history.isNotEmpty()) {
                    OutlinedButton(onClick = onClear) {
                        Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Nothing here yet — play something and it shows up in history.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            }
        }

        itemsIndexed(history, key = { _, e -> "${e.track.id}-${e.playedAt}" }) { i, e ->
            Card(
                onClick = { onPlayQueue(history.map { it.track }, i) },
                modifier = Modifier.fillMaxWidth().revealOnEnter((i % 6) * 50),
                colors = CardDefaults.cardColors(
                    containerColor = if (e.track.id == currentTrackId) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(e.track.artworkUri, modifier = Modifier.size(48.dp), cornerRadius = 11.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            e.track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Text(
                        fmt.format(Date(e.playedAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
