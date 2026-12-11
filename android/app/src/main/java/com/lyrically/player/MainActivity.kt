package com.lyrically.player

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.lyrically.player.data.Downloader
import com.lyrically.player.data.Library
import com.lyrically.player.data.SortMode
import com.lyrically.player.data.Track
import com.lyrically.player.player.buildController
import com.lyrically.player.player.playTracks
import com.lyrically.player.player.rememberPlayerState
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.LibraryScreen
import com.lyrically.player.ui.LocalReduceMotion
import com.lyrically.player.ui.LyricallyTheme
import com.lyrically.player.ui.MiniPlayer
import com.lyrically.player.ui.PlayerSheet
import com.lyrically.player.ui.SearchScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            val launcher =
                registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            var darkTheme by remember {
                mutableStateOf(
                    LyricallyApp.prefs.getBoolean(
                        "dark_theme",
                        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                            Configuration.UI_MODE_NIGHT_YES,
                    )
                )
            }
            var reduceMotion by remember {
                mutableStateOf(LyricallyApp.prefs.getBoolean("reduce_motion", false))
            }

            LyricallyTheme(darkTheme = darkTheme, reduceMotion = reduceMotion) {
                val context = LocalContext.current
                var controller by remember { mutableStateOf<MediaController?>(null) }
                LaunchedEffect(Unit) {
                    buildController(context) { controller = it }
                }

                AppRoot(
                    controller = controller,
                    darkTheme = darkTheme,
                    reduceMotion = reduceMotion,
                    onToggleTheme = {
                        darkTheme = !darkTheme
                        LyricallyApp.prefs.edit().putBoolean("dark_theme", darkTheme).apply()
                    },
                    onToggleMotion = {
                        reduceMotion = !reduceMotion
                        LyricallyApp.prefs.edit().putBoolean("reduce_motion", reduceMotion).apply()
                    },
                )
            }
        }
    }
}

@Composable
private fun AppRoot(
    controller: MediaController?,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    onToggleTheme: () -> Unit,
    onToggleMotion: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current

    var tab by rememberSaveable { mutableStateOf(0) }
    var sortModeName by rememberSaveable { mutableStateOf(SortMode.FEATURED.name) }
    val sortMode = SortMode.valueOf(sortModeName)
    var sheetOpen by rememberSaveable { mutableStateOf(false) }

    val offlineTracks by LyricallyApp.offlineTracks.collectAsStateWithLifecycle()
    val bundled = remember { Library.bundled() }
    val libraryTracks = remember(offlineTracks) { bundled + offlineTracks }

    // The queue currently loaded into the player (keeps the UI in sync even
    // when playback advances from the notification).
    var queue by remember { mutableStateOf<List<Track>>(emptyList()) }
    val playerState = rememberPlayerState(controller)
    val current = queue.getOrNull(playerState.currentIndex)

    val downloading = remember { mutableStateOf(setOf<String>()) }
    val downloadedIds = remember(offlineTracks) { offlineTracks.map { it.id }.toSet() }

    fun download(t: Track) {
        if (t.id in downloading.value || t.id in downloadedIds) return
        scope.launch {
            downloading.value = downloading.value + t.id
            val ok = Downloader.download(context, t)
            downloading.value = downloading.value - t.id
            if (ok) LyricallyApp.refreshOffline(context)
        }
    }

    val libraryState = rememberLazyListState()
    val searchState = rememberLazyListState()

    val scrollProgress by remember {
        derivedStateOf {
            val s = if (tab == 0) libraryState else searchState
            val total = s.layoutInfo.totalItemsCount
            if (total <= 1) 0f
            else (s.firstVisibleItemIndex + s.firstVisibleItemScrollOffset / 1200f) / (total - 1)
        }
    }
    val showBackToTop by remember {
        derivedStateOf {
            libraryState.firstVisibleItemIndex > 1 || libraryState.firstVisibleItemScrollOffset > 700
        }
    }

    Scaffold(
        topBar = {
            LyricallyTopBar(
                tab = tab,
                onTab = { tab = it },
                sortMode = sortMode,
                onSort = { sortModeName = it.name },
                darkTheme = darkTheme,
                reduceMotion = reduceMotion,
                onToggleTheme = onToggleTheme,
                onToggleMotion = onToggleMotion,
                scrollProgress = { scrollProgress },
            )
        },
        bottomBar = {
            if (queue.isNotEmpty()) {
                MiniPlayer(
                    state = playerState,
                    track = current,
                    onExpand = { sheetOpen = true },
                    onPlayPause = {
                        if (playerState.isPlaying) controller?.pause() else controller?.play()
                    },
                    onNext = { controller?.seekToNext() },
                )
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                AnimatedVisibility(
                    visible = showBackToTop,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch {
                                if (reduce) libraryState.scrollToItem(0)
                                else libraryState.animateScrollToItem(0)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(AppIcons.ArrowUp, contentDescription = "Back to top")
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            when (tab) {
                0 -> LibraryScreen(
                    tracks = libraryTracks,
                    sortMode = sortMode,
                    listState = libraryState,
                    currentTrackId = current?.id,
                    isPlaying = playerState.isPlaying,
                    downloadedIds = downloadedIds,
                    downloadingIds = downloading.value,
                    onPlayQueue = { list, i ->
                        queue = list
                        controller?.let { playTracks(it, list, i) }
                    },
                    onDownload = ::download,
                )

                else -> SearchScreen(
                    listState = searchState,
                    currentTrackId = current?.id,
                    isPlaying = playerState.isPlaying,
                    downloadedIds = downloadedIds,
                    downloadingIds = downloading.value,
                    onPlayQueue = { list, i ->
                        queue = list
                        controller?.let { playTracks(it, list, i) }
                    },
                    onDownload = ::download,
                )
            }
        }
    }

    if (sheetOpen && queue.isNotEmpty()) {
        PlayerSheet(
            track = current,
            state = playerState,
            controller = controller ?: return,
            downloadedIds = downloadedIds,
            downloadingIds = downloading.value,
            onDownload = ::download,
            onDismiss = { sheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LyricallyTopBar(
    tab: Int,
    onTab: (Int) -> Unit,
    sortMode: SortMode,
    onSort: (SortMode) -> Unit,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    onToggleTheme: () -> Unit,
    onToggleMotion: () -> Unit,
    scrollProgress: () -> Float,
) {
    Column {
        TopAppBar(
            title = {
                Column {
                    Text(
                        "Lyrically",
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.02).sp,
                    )
                    Text(
                        "perfected",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
            actions = {
                var sortOpen by remember { mutableStateOf(false) }
                var settingsOpen by remember { mutableStateOf(false) }

                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { sortOpen = true }) {
                        Icon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sort")
                    }
                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        SortMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label) },
                                trailingIcon = {
                                    if (m == sortMode) Icon(AppIcons.Check, contentDescription = null)
                                },
                                onClick = {
                                    onSort(m)
                                    sortOpen = false
                                },
                            )
                        }
                    }
                }

                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { settingsOpen = true }) {
                        Text("Settings")
                    }
                    DropdownMenu(expanded = settingsOpen, onDismissRequest = { settingsOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (darkTheme) "Light mode" else "Dark mode") },
                            onClick = {
                                onToggleTheme()
                                settingsOpen = false
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (reduceMotion) "Animations: off" else "Animations: on")
                            },
                            onClick = {
                                onToggleMotion()
                                settingsOpen = false
                            },
                        )
                    }
                }
            },
        )

        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { onTab(0) },
                text = { Text("Library") },
                icon = { Icon(AppIcons.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
            Tab(
                selected = tab == 1,
                onClick = { onTab(1) },
                text = { Text("Search") },
                icon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }

        LinearProgressIndicator(
            progress = scrollProgress,
            modifier = Modifier.fillMaxWidth().height(2.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}
