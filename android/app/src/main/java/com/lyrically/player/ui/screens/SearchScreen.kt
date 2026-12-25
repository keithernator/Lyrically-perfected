package com.lyrically.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.SearchRepository
import com.lyrically.player.data.Track
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.revealOnEnter
import com.lyrically.player.ui.TrackRow
import kotlinx.coroutines.launch

/**
 * Process-scoped search state.
 *
 * Bug fix (v0.1.0): the query/results used to live in `remember`, so a
 * rotation (or any configuration change) silently wiped the search. Holding
 * them in a plain object keeps the results across config changes.
 */
object SearchStateHolder {
    var query by mutableStateOf("")
    var backendName by mutableStateOf(SearchRepository.Backend.AUDIUS.name)
    var results by mutableStateOf<List<Track>>(emptyList())
    var error by mutableStateOf<String?>(null)
}

@Composable
fun SearchScreen(
    listState: LazyListState,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onDownload: (Track) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var query by remember { mutableStateOf(SearchStateHolder.query) }
    var backend by remember {
        mutableStateOf(
            runCatching {
                SearchRepository.Backend.valueOf(SearchStateHolder.backendName)
            }.getOrDefault(SearchRepository.Backend.AUDIUS)
        )
    }
    var backendOpen by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var aiFixing by remember { mutableStateOf(false) }
    val results = SearchStateHolder.results
    val error = SearchStateHolder.error
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val aiAvailable = remember { com.lyrically.player.data.Ai.available(context) }

    var recentVersion by remember { mutableStateOf(0) }
    val recent = remember(recentVersion) { com.lyrically.player.data.RecentSearches.list(context) }

    fun search() {
        val q = query.trim()
        SearchStateHolder.query = q
        SearchStateHolder.backendName = backend.name
        if (q.isEmpty()) return
        if (backend == SearchRepository.Backend.SPOTIFY && com.lyrically.player.data.Settings.spotifyClientId(context).isBlank()) {
            SearchStateHolder.error = "Add your Spotify app credentials in Settings to search here."
            SearchStateHolder.results = emptyList()
            return
        }
        com.lyrically.player.data.RecentSearches.add(context, q)
        recentVersion++
        scope.launch {
            loading = true
            SearchStateHolder.error = null
            SearchStateHolder.results = try {
                SearchRepository.search(context, q, backend)
            } catch (e: Exception) {
                SearchStateHolder.error = e.message?.takeIf { it.isNotBlank() }
                    ?: "Search failed — check your connection and try again."
                emptyList()
            }
            loading = false
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "search-head") {
            Column(Modifier.fillMaxWidth().revealOnEnter()) {
                Text(
                    "SEARCH",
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
                    "Audius · iTunes · Spotify · YouTube — downloaded songs join your offline Library.",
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
                                        SearchStateHolder.backendName = b.name
                                        if (query.isNotBlank()) search()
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
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    if (it.contains("Settings")) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = onOpenSettings) { Text("Open Settings") }
                    }
                    if (query.isNotBlank() && aiAvailable) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                aiFixing = true
                                scope.launch {
                                    when (val r = com.lyrically.player.data.Ai.fixQuery(context, query)) {
                                        is com.lyrically.player.data.Ai.Result.Ok -> {
                                            if (!r.value.equals(query.trim(), ignoreCase = true)) {
                                                query = r.value
                                                search()
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "AI search help: \"" + r.value + "\"",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Spelling looks right (AI-OK)",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                        is com.lyrically.player.data.Ai.Result.Err -> {
                                            android.widget.Toast.makeText(
                                                context,
                                                "AI search help failed — ${r.code}: ${r.message}",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                    aiFixing = false
                                }
                            },
                            enabled = !aiFixing,
                        ) {
                            Text(if (aiFixing) "Asking AI…" else "✨ Fix spelling with AI")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (results.isEmpty() && !loading && error == null) {
            // A search that found nothing can still get AI spelling help.
            if (query.isNotBlank() && SearchStateHolder.query == query.trim() && aiAvailable) {
                item(key = "ai-fix") {
                    Row(
                        Modifier.fillMaxWidth().revealOnEnter(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "No results for \"" + query.trim() + "\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                aiFixing = true
                                scope.launch {
                                    when (val r = com.lyrically.player.data.Ai.fixQuery(context, query)) {
                                        is com.lyrically.player.data.Ai.Result.Ok -> {
                                            if (!r.value.equals(query.trim(), ignoreCase = true)) {
                                                query = r.value
                                                search()
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Spelling looks right (AI-OK)",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                        is com.lyrically.player.data.Ai.Result.Err -> {
                                            android.widget.Toast.makeText(
                                                context,
                                                "AI search help failed — ${r.code}: ${r.message}",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                    aiFixing = false
                                }
                            },
                            enabled = !aiFixing,
                        ) {
                            Text(if (aiFixing) "Asking AI…" else "✨ Fix with AI")
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item(key = "recent-head") {
                    Row(
                        Modifier.fillMaxWidth().revealOnEnter(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Recent searches",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            com.lyrically.player.data.RecentSearches.clear(context)
                            recentVersion++
                        }) { Text("Clear") }
                    }
                }
                itemsIndexed(recent, key = { _, s -> "recent-$s" }) { _, s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            AppIcons.Clock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            s,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    query = s
                                    search()
                                },
                        )
                        IconButton(onClick = {
                            query = s
                        }) {
                            Icon(AppIcons.Enter, contentDescription = "Use this search")
                        }
                        IconButton(onClick = {
                            com.lyrically.player.data.RecentSearches.remove(context, s)
                            recentVersion++
                        }) {
                            Icon(AppIcons.Close, contentDescription = "Remove")
                        }
                    }
                }
            } else {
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
        }

        if (results.isNotEmpty()) {
            item(key = "results-head") {
                Row(
                    Modifier.fillMaxWidth().revealOnEnter(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${results.size} results",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { onPlayQueue(results, 0) }) {
                        Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Play all")
                    }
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

                        else -> IconButton(onClick = { onDownload(t) }, enabled = t.downloadUri != null) {
                            Icon(AppIcons.Download, contentDescription = "Save for offline")
                        }
                    }
                },
            )
        }
    }
}
