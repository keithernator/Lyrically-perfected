package com.lyrically.player

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import com.lyrically.player.data.Accounts
import com.lyrically.player.data.Ai
import com.lyrically.player.data.AiChat
import com.lyrically.player.data.Backgrounds
import com.lyrically.player.data.Cloud
import com.lyrically.player.data.Downloader
import com.lyrically.player.data.History
import com.lyrically.player.data.HistoryEntry
import com.lyrically.player.data.Library
import com.lyrically.player.data.LocalMedia
import com.lyrically.player.data.LyricsHub
import com.lyrically.player.data.LyricsProviders
import com.lyrically.player.data.Playlist
import com.lyrically.player.data.Playlists
import com.lyrically.player.data.SearchRepository
import com.lyrically.player.data.Settings
import com.lyrically.player.data.SortMode
import com.lyrically.player.data.Track
import com.lyrically.player.data.Updater
import com.lyrically.player.data.Youtube
import com.lyrically.player.player.PlayerBus
import com.lyrically.player.player.buildController
import com.lyrically.player.player.mediaItemOf
import com.lyrically.player.player.playTracks
import com.lyrically.player.player.rememberPlayerState
import com.lyrically.player.ui.AiBubble
import com.lyrically.player.ui.AiChatSheet
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Artwork
import com.lyrically.player.ui.Avatar
import com.lyrically.player.ui.DetailsDialog
import com.lyrically.player.ui.LocalOnTrackActions
import com.lyrically.player.ui.LocalReduceMotion
import com.lyrically.player.ui.LyricallyTheme
import com.lyrically.player.ui.MiniPlayer
import com.lyrically.player.ui.PhotoOverlay
import com.lyrically.player.ui.PlayerSheet
import com.lyrically.player.ui.SongBackground
import com.lyrically.player.ui.SplashLogo
import com.lyrically.player.ui.TrackActionsSheet
import com.lyrically.player.ui.TrackRow
import com.lyrically.player.ui.WaveIntroBackdrop
import com.lyrically.player.ui.revealOnEnter
import com.lyrically.player.ui.screens.AccountScreen
import com.lyrically.player.ui.screens.AlbumScreen
import com.lyrically.player.ui.screens.ArtistScreen
import com.lyrically.player.ui.screens.HistoryScreen
import com.lyrically.player.ui.screens.HomeScreen
import com.lyrically.player.ui.screens.LibraryScreen
import com.lyrically.player.ui.screens.LyricsProvidersScreen
import com.lyrically.player.ui.screens.PlaylistsScreen
import com.lyrically.player.ui.screens.SearchScreen
import com.lyrically.player.ui.screens.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
            var darkTheme by rememberSaveable {
                mutableStateOf(LyricallyApp.prefs.getBoolean("dark_theme", true))
            }
            var reduceMotion by rememberSaveable {
                mutableStateOf(LyricallyApp.prefs.getBoolean("reduce_motion", false))
            }
            var lowBattery by rememberSaveable {
                mutableStateOf(LyricallyApp.prefs.getBoolean("low_battery", false))
            }

            LyricallyTheme(darkTheme = darkTheme, reduceMotion = reduceMotion, lowBattery = lowBattery) {
                val context = LocalContext.current
                var controller by remember { mutableStateOf<MediaController?>(null) }
                LaunchedEffect(Unit) {
                    buildController(context) { controller = it }
                }

                // Fit the design to the phone's width so nothing looks
                // oversized or oddly small on unusual screens.
                val configuration = LocalConfiguration.current
                val baseDensity = LocalDensity.current
                val uiScale = (configuration.screenWidthDp / 411f).coerceIn(0.88f, 1.15f)
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        baseDensity.density * uiScale,
                        baseDensity.fontScale,
                    )
                ) {
                    AppRoot(
                        controller = controller,
                        darkTheme = darkTheme,
                        reduceMotion = reduceMotion,
                        lowBattery = lowBattery,
                        onToggleTheme = {
                            darkTheme = !darkTheme
                            LyricallyApp.prefs.edit().putBoolean("dark_theme", darkTheme).apply()
                        },
                        onToggleMotion = {
                            reduceMotion = !reduceMotion
                            LyricallyApp.prefs.edit().putBoolean("reduce_motion", reduceMotion).apply()
                        },
                        onToggleLowBattery = {
                            lowBattery = !lowBattery
                            LyricallyApp.prefs.edit().putBoolean("low_battery", lowBattery).apply()
                            com.lyrically.player.data.Settings.setLowBattery(context, lowBattery)
                        },
                    )
                }
            }
        }
    }
}

/* ============================================================ root */

@Composable
private fun AppRoot(
    controller: MediaController?,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    lowBattery: Boolean,
    onToggleTheme: () -> Unit,
    onToggleMotion: () -> Unit,
    onToggleLowBattery: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { Cloud.init(context) }

    /* ---------- animated intro ---------- */
    var showIntro by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2000)
        showIntro = false
    }

    /* ---------- navigation ---------- */
    var screen by rememberSaveable { mutableStateOf("home") }
    var seeAllKind by rememberSaveable { mutableStateOf("") }
    var seeAllTitle by rememberSaveable { mutableStateOf("") }
    var openPlaylistId by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }

    /* ---------- account + data ---------- */
    var sessionUser by rememberSaveable {
        mutableStateOf(
            Accounts.currentUser(context)
                ?: Cloud.auth()?.currentUser?.email?.substringBefore('@')
        )
    }
    var dataVersion by remember { mutableIntStateOf(0) }

    // Perf fix: JSON stores are read off the composition thread; previously
    // every play (dataVersion++) re-read them synchronously during
    // recomposition and caused visible stutter.
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var history by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var continueListening by remember { mutableStateOf<List<Track>>(emptyList()) }
    var recommendations by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(dataVersion) {
        val loaded = withContext(Dispatchers.IO) {
            val p = Playlists.list(context)
            val h = History.list(context)
            val c = History.recentTracks(context)
            Triple(p, h, c)
        }
        playlists = loaded.first
        history = loaded.second
        continueListening = loaded.third
    }

    val offlineTracks by LyricallyApp.offlineTracks.collectAsStateWithLifecycle()
    val settingsVersion by LyricallyApp.settingsVersion.collectAsStateWithLifecycle()
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    val bundled = remember { Library.bundled() }
    val libraryTracks = remember(offlineTracks, localTracks) { bundled + localTracks + offlineTracks }

    var trending by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(Unit) {
        trending = SearchRepository.trendingAllTime() +
            SearchRepository.trendingYouTube(context)
    }
    LaunchedEffect(dataVersion, trending, libraryTracks) {
        val rec = withContext(Dispatchers.IO) {
            SearchRepository.recommend(History.list(context), trending + libraryTracks)
        }
        recommendations = rec
    }

    /* ---------- player ---------- */
    var queue by remember { mutableStateOf<List<Track>>(emptyList()) }
    val playerState = rememberPlayerState(controller)
    val current = queue.getOrNull(playerState.currentIndex)
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }

    /* ---------- check for app updates (notify "update now or later") ---------- */
    LaunchedEffect(Unit) {
        Updater.autoCheck(context)
    }

    /* ---------- floating AI chat (bubble) ---------- */
    var aiChatOpen by rememberSaveable { mutableStateOf(false) }
    // Keep the AI's tools pointed at whatever song is playing.
    LaunchedEffect(current?.id) { LyricsHub.track.value = current }
    // "Fix with AI tools" anywhere in the app opens the chat and sends this.
    val aiChatRequest by LyricsHub.chatRequest.collectAsStateWithLifecycle()
    LaunchedEffect(aiChatRequest) {
        val req = aiChatRequest
        if (!req.isNullOrBlank()) {
            aiChatOpen = true
            LyricsHub.chatRequest.value = null
            if (!AiChat.busy.value) {
                val r = AiChat.send(context, req)
                if (r is Ai.Result.Err) {
                    Toast.makeText(context, "AI chat — ${r.code}: ${r.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /* track actions sheet (long-press / •••) + Go-to navigation */
    var actionsTrack by remember { mutableStateOf<Track?>(null) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }
    var artistSeed by remember { mutableStateOf<Track?>(null) }
    var albumName by remember { mutableStateOf("") }
    var albumTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var albumSeed by remember { mutableStateOf<Track?>(null) }

    val downloading = remember { mutableStateOf(setOf<String>()) }
    val downloadedIds = remember(offlineTracks) { offlineTracks.map { it.id }.toSet() }

    fun playQueue(list: List<Track>, index: Int) {
        val t = list.getOrNull(index) ?: return
        scope.launch {
            // Start the tapped song fast: resolve only its stream (bounded),
            // never the whole queue up front — one slow lookup used to block
            // playback of everything.
            val first = withTimeoutOrNull(12_000) {
                runCatching { Youtube.resolve(t) }.getOrDefault(t)
            } ?: t
            if (first.mediaUri.isBlank()) {
                // Never queue an item with no URI — the player would just stall
                // at 0:00 with no error. Say so instead of failing silently.
                Toast.makeText(
                    context, "Couldn't get audio for \u201C${first.title}\u201D", Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            val initial = list.mapIndexed { i, tr -> if (i == index) first else tr }
            queue = initial
            // Wait briefly for the media session to bind instead of dropping
            // the request when the controller isn't ready yet. Read the LIVE
            // controller (PlayerBus): a captured `controller` val goes stale
            // during this suspend and silently drops taps made while binding.
            withTimeoutOrNull(8_000) {
                while (PlayerBus.controller.value == null) delay(100)
            }
            val c = PlayerBus.controller.value ?: controller
            if (c == null || !c.isConnected) {
                Toast.makeText(context, "Player isn't ready — try again", Toast.LENGTH_SHORT).show()
                return@launch
            }
            playTracks(c, initial, index)
            History.record(context, initial.getOrNull(index) ?: t)
            dataVersion++
            sheetOpen = true
            // Watchdog: if the player ends up idle right after prepare+play
            // (commands dropped, session gone), say so with its state —
            // nothing may fail silently anymore.
            scope.launch {
                delay(2500)
                if (c.playbackState == Player.STATE_IDLE || c.playerError != null) {
                    Toast.makeText(
                        context,
                        "Playback didn't start (state=${c.playbackState}, " +
                            "error=${c.playerError?.errorCodeName})",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            // Fill the remaining songs' streams in the background so
            // auto-advance works; each resolved song is swapped in place.
            for (i in initial.indices) {
                if (i == index) continue
                val tr = initial[i]
                if (tr.mediaUri.isNotBlank()) continue
                val r = withTimeoutOrNull(12_000) {
                    runCatching { Youtube.resolve(tr) }.getOrNull()
                } ?: continue
                if (r.mediaUri.isBlank()) continue
                queue = queue.mapIndexed { j, x -> if (j == i) r else x }
                runCatching { c.replaceMediaItem(i, mediaItemOf(r)) }
            }
        }
    }

    fun download(t: Track) {
        if (t.id in downloading.value || t.id in downloadedIds) return
        scope.launch {
            downloading.value = downloading.value + t.id
            val ok = Downloader.download(context, t)
            downloading.value = downloading.value - t.id
            if (ok) LyricallyApp.refreshOffline(context)
        }
    }

    fun scanLocal() {
        if (scanning) return
        scope.launch {
            scanning = true
            localTracks = withContext(Dispatchers.IO) { LocalMedia.scan(context) }
            scanning = false
        }
    }

    fun nav(tag: String) {
        menuOpen = false
        if (tag == "playlists") openPlaylistId = ""
        screen = tag
    }

    /* ---------- list states (one per screen) ---------- */
    val homeList = rememberLazyListState()
    val searchList = rememberLazyListState()
    val libraryList = rememberLazyListState()
    val subList = rememberLazyListState()

    val activeListState = when (screen) {
        "home" -> homeList
        "search" -> searchList
        "library" -> libraryList
        else -> subList
    }
    val showBackToTop by remember {
        derivedStateOf {
            activeListState.firstVisibleItemIndex > 1 ||
                activeListState.firstVisibleItemScrollOffset > 700
        }
    }

    /* ============================ UI ============================ */

    CompositionLocalProvider(LocalOnTrackActions provides { actionsTrack = it }) {
    Box(Modifier.fillMaxSize()) {
        /* background: song-colored gradient + optional blurry photo overlay */
        SongBackground(current?.artworkUri)
        var bgFile by remember { mutableStateOf<java.io.File?>(null) }
        var bgOpacity by remember { mutableStateOf(0.18f) }
        LaunchedEffect(settingsVersion) {
            withContext(Dispatchers.IO) {
                val f = Backgrounds.file(context)
                val o = Settings.bgOpacity(context)
                bgFile = f
                bgOpacity = o
            }
        }
        PhotoOverlay(bgFile, bgOpacity)

        if (showIntro) {
            IntroScreen()
        } else {
            Scaffold(
                topBar = {
                    AppTopBar(
                        screen = screen,
                        sessionUser = sessionUser,
                        menuOpen = menuOpen,
                        onMenuToggle = { menuOpen = !menuOpen },
                        onBack = {
                            when (screen) {
                                "playlists" -> if (openPlaylistId.isNotEmpty()) openPlaylistId = ""
                                else -> nav("home")
                            }
                        },
                    )
                },
                bottomBar = {
                    Column(
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (queue.isNotEmpty()) {
                            MiniPlayer(
                                state = playerState,
                                track = current,
                                onExpand = { sheetOpen = true },
                                onPlayPause = {
                                    if (playerState.isPlaying) controller?.pause() else controller?.play()
                                },
                                onNext = { controller?.seekToNext() },
                                onPrev = { controller?.seekToPrevious() },
                            )
                        }
                        BottomNav(
                            current = screen,
                            onSelect = { nav(it) },
                        )
                    }
                },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = showBackToTop,
                        enter = scaleIn() + fadeIn(),
                        exit = fadeOut(),
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    activeListState.scrollToItem(0)
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Icon(AppIcons.ArrowUp, contentDescription = "Back to top")
                        }
                    }
                },
                containerColor = Color.Transparent,
            ) { padding ->
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                    },
                    label = "screen",
                    modifier = Modifier.padding(padding),
                ) { tag ->
                    when (tag) {
                        "home" -> HomeScreen(
                            trending = trending,
                            recommendations = recommendations,
                            continueListening = continueListening,
                            libraryTracks = libraryTracks,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            listState = homeList,
                            onPlayQueue = ::playQueue,
                            onSeeAll = { kind ->
                                when (kind) {
                                    "history" -> nav("history")
                                    "library" -> nav("library")
                                    else -> {
                                        seeAllKind = kind
                                        seeAllTitle =
                                            if (kind == "trending") "Trending all-time" else "For you"
                                        nav("seeall")
                                    }
                                }
                            },
                        )

                        "search" -> SearchScreen(
                            listState = searchList,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            downloadedIds = downloadedIds,
                            downloadingIds = downloading.value,
                            onPlayQueue = ::playQueue,
                            onDownload = ::download,
                            onOpenSettings = { nav("settings") },
                        )

                        "library" -> LibraryScreen(
                            tracks = libraryTracks,
                            listState = libraryList,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            downloadedIds = downloadedIds,
                            downloadingIds = downloading.value,
                            scanning = scanning,
                            onPlayQueue = ::playQueue,
                            onDownload = ::download,
                            onScanLocal = ::scanLocal,
                            onOpenPlaylists = { nav("playlists") },
                        )

                        "playlists" -> PlaylistsScreen(
                            listState = subList,
                            playlists = playlists,
                            openPlaylistId = openPlaylistId.ifBlank { null },
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            onPlayQueue = ::playQueue,
                            onCreate = {
                                Playlists.create(context, it)
                                dataVersion++
                            },
                            onDelete = {
                                Playlists.delete(context, it)
                                openPlaylistId = ""
                                dataVersion++
                            },
                            onRemoveTrack = { plId, tId ->
                                Playlists.removeTrack(context, plId, tId)
                                dataVersion++
                            },
                            onOpenPlaylist = { openPlaylistId = it ?: "" },
                        )

                        "history" -> HistoryScreen(
                            listState = subList,
                            history = history,
                            currentTrackId = current?.id,
                            onPlayQueue = ::playQueue,
                            onClear = {
                                History.clear(context)
                                dataVersion++
                            },
                        )

                        "settings" -> SettingsScreen(
                            listState = subList,
                            darkTheme = darkTheme,
                            reduceMotion = reduceMotion,
                            lowBattery = lowBattery,
                            onToggleTheme = onToggleTheme,
                            onToggleMotion = onToggleMotion,
                            onToggleLowBattery = onToggleLowBattery,
                            onBackgroundChanged = { LyricallyApp.bumpSettings() },
                            onOpenLyrics = { nav("lyricsproviders") },
                        )

                        "lyricsproviders" -> LyricsProvidersScreen(
                            listState = subList,
                            initialEnabled = LyricsProviders.enabledNames(context),
                            onCancel = { nav("settings") },
                            onSave = {
                                LyricsProviders.setEnabledNames(context, it)
                                nav("settings")
                            },
                        )

                        "account" -> AccountScreen(
                            listState = subList,
                            sessionUser = sessionUser,
                            onAuthChanged = {
                                sessionUser = Accounts.currentUser(context)
                                    ?: Cloud.auth()?.currentUser?.email?.substringBefore('@')
                            },
                        )

                        "news" -> InfoScreen(
                            "News From Developers",
                            "v0.19.0 — the app updates itself\n\n" +
                                "• Automatic update checks: Lyrically now watches its GitHub releases — on every launch and about every 6 hours in the background (Settings → App updates to switch off)\n" +
                                "• Update now or later: when a new version is ready you get a notification — Update now downloads the APK and launches the installer all by itself (Android asks you to confirm once, that's required by the system); Later snoozes it for a day\n" +
                                "• Check any time in Settings → App updates → Check now\n" +
                                "• One-time note: this version is signed with Lyrically's own permanent key, so install v0.19.0 manually once (uninstall the old version first — Android won't replace a differently-signed app); every update after this installs automatically\n\n" +
                            "v0.18.0 — your AI, one drag away\n\n" +
                                "• The ✨ bubble floats over every screen — drag it anywhere you like and it remembers its spot\n" +
                                "• Tap the bubble to chat with the built-in AI about anything, including your music\n" +
                                "• The AI now uses tools: when lyrics don't follow the song or don't glow, tell it in the chat (or tap Fix with AI tools under plain lyrics) and it inspects the song, finds a timed source, force-aligns or re-times the lyrics itself — every step it took shows in the chat\n\n" +
                            "v0.17.0 — AI help, FreeAI by default\n\n" +
                                "• AI assistant built in: when no lyrics source has the song, AI now searches them for you — FreeAI by default, with your key built in (add your own endpoint and key in Settings → AI assistant)\n" +
                                "• Correct lyrics with AI: typos and formatting fixed in place — timings are kept where the lines match, and the correction is saved per song\n" +
                                "• Check lyrics with AI: does this text really belong to this song? MATCH / MISMATCH / UNSURE with short notes\n" +
                                "• Search help: misspelled song queries get fixed with one tap in Search\n" +
                                "• Low battery mode (Settings): the karaoke star, trail and letter glow go quiet and position ticks slow down — lighter on the battery\n\n" +
                            "v0.16.0 — lyrics that follow the words\n\n" +
                                "• Plain lyrics get real timings: forced alignment maps the text onto the audio's word timings (ElevenLabs or Whisper) — no more drifting estimates\n" +
                                "• Per-song timing offset (±300 ms) locks lyrics that run early or late\n\n" +
                            "v0.15.1 — stardust trail\n\n" +
                                "• The karaoke star’s broken trail is alive now: dashes form behind it as it flies, linger a beat, then slowly fade away — no more rigid strip\n\n" +
                            "v0.15.0 — compare lyric sources\n\n" +
                                "• The Source ▾ picker compares every provider’s lyrics for the current song side by side — timed sources say “⏱ follows”, plain ones say so too\n" +
                                "• Tap Use these lyrics and the pick is remembered for that song\n" +
                                "• New provider: Genius — plain-text fallback like AZLyrics\n" +
                                "• Why lyrics sometimes didn’t follow: no timed source had the song; the panel now labels plain text and the picker switches to one that follows\n\n" +
                            "v0.14.1 — nothing fails silently\n\n" +
                                "• Stock audio path: the custom beat-tap audio sink is gone — the karaoke star now pulses with the word onsets of the timed lyrics\n" +
                                "• Stream requests use a YouTube-compatible player identity, so the songs get their audio\n" +
                                "• Every playback failure now shows its exact error code\n\n" +
                            "v0.14.0 — songs really play\n\n" +
                                "• Full play-chain inspection: playback can no longer be " +
                                "silently blocked (audio-focus suppression and a stale " +
                                "player connection are fixed)\n" +
                                "• Two independent stream sources back up YouTube " +
                                "playback\n" +
                                "• Tapping a song that can't play now says why instead " +
                                "of doing nothing\n\n" +
                                "v0.13.0 — gate removed & timer fixed\n\n" +
                                "• Removed the lyrics-wait playback gate — tapping a " +
                                "song plays it immediately, always\n" +
                                "• Fixed garbled time labels like 2296:21\n\n" +
                                "v0.12.0 — playback & providers\n\n" +
                                "• Songs now start only once their lyrics are loaded — instantly " +
                                "when they're already in memory, and never stuck (12 s cap)\n" +
                                "• New lyrics provider: YouTube Music (official-audio match + " +
                                "captions, works for any track source)\n" +
                                "• Songs that won't play are dropped from the queue automatically\n" +
                                "• Fixed: \"Lyrics not found\" appearing intermittently for songs " +
                                "that do have lyrics\n\n" +
                                "v0.11.0 — playback waits for lyrics\n\n" +
                                "• The song stays paused until its lyrics load, then the karaoke " +
                                "glow starts together with the music\n" +
                                "• Queue cleanup: unplayable songs never enter the queue\n\n" +
                                "v0.10.0 — ElevenLabs transcription\n\n" +
                                "• Bring your own ElevenLabs API key (Settings) and transcribe " +
                                "songs into word-timed lyrics when no provider has them\n\n" +
                                "v0.9.0 — YouTube Music search & beat\n\n" +
                                "• Search queries YouTube Music first — real songs, not random " +
                                "videos\n" +
                                "• The karaoke star flies smoothly and pulses to the beat, " +
                                "detected from the playing audio\n\n" +
                                "v0.8.0 — karaoke glow v2\n\n" +
                                "• Per-letter glow: each letter lights up smoothly as it's sung\n" +
                                "• A star hops word to word with a broken glowing trail\n\n" +
                                "v0.7.0 — karaoke & AZLyrics\n\n" +
                                "• Karaoke-style lyric fill synced to the singer\n" +
                                "• AZLyrics provider (untimed fallback)\n\n" +
                                "v0.6.0 — artist & album pages\n\n" +
                                "• Long-press any track: start radio, add to playlist, download, " +
                                "copy link, view artist/album, details\n" +
                                "• Smoother scrolling everywhere\n\n" +
                                "v0.5.0 — the wave identity\n\n" +
                                "• Rolling wave logo, wave-rush intro, ocean-blue theme\n" +
                                "• Song-colored gradient background\n\n" +
                                "v0.4.1 — smoother & smarter translations\n\n" +
                                "• Translation no longer shows API error text as lyrics\n\n" +
                                "v0.4.0 — synced lyrics that light up\n\n" +
                                "• LRC/TTML timestamps kept so the current line glows and " +
                                "auto-scrolls\n" +
                                "• Multi-provider lyrics engine (10 providers, first good result " +
                                "wins)\n\n" +
                                "v0.3.0 — YouTube & Firebase\n\n" +
                                "• YouTube streaming in-app (NewPipe Extractor), offline saving\n" +
                                "• Firebase login sync, on-device scanning\n\n" +
                                "v0.2.0 — the big one\n\n" +
                                "• ArchiveTune-inspired refresh: warm dark palette, overlapping " +
                                "cards, floating mini player\n" +
                                "• Accounts: register / log in (stored locally, hashed)\n" +
                                "• History + Continue listening + For-you recommendations\n" +
                                "• Playlists\n" +
                                "• Spotify + YouTube search backends (your own keys)\n" +
                                "• On-device song scanning\n" +
                                "• Lyrics on every song (LRCLIB + bundled)\n" +
                                "• Blurry photo background, animated intro\n" +
                                "• Bug fixes: rotation losing search, offline artwork, " +
                                "duplicate list keys\n\n" +
                                "v0.1.0 — first release\n\n" +
                                "• The original Lyrically: bundled demo tracks, search, " +
                                "library, mini player",
                        )

                        "releases" -> InfoScreen(
                            "New Releases",
                            "v0.2.0 (current)\n" +
                                "Full redesign + accounts, playlists, history, lyrics, " +
                                "YouTube/Spotify integrations, local songs, animated intro.\n\n" +
                                "v0.1.0\n" +
                                "First Android build: player, offline mode, online search.",
                        )

                        "artist" -> ArtistScreen(
                            listState = subList,
                            seed = artistSeed,
                            libraryTracks = libraryTracks,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            onPlayQueue = ::playQueue,
                            onOpenAlbum = { name, tracks ->
                                albumName = name
                                albumTracks = tracks
                                albumSeed = artistSeed
                                nav("album")
                            },
                        )

                        "album" -> AlbumScreen(
                            listState = subList,
                            albumName = albumName,
                            seed = albumSeed,
                            initialTracks = albumTracks,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            onPlayQueue = ::playQueue,
                        )

                        "seeall" -> SeeAllScreen(
                            listState = subList,
                            title = seeAllTitle,
                            tracks = when (seeAllKind) {
                                "trending" -> trending
                                else -> recommendations
                            },
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            onPlayQueue = ::playQueue,
                        )

                        else -> HomeScreen(
                            trending = trending,
                            recommendations = recommendations,
                            continueListening = continueListening,
                            libraryTracks = libraryTracks,
                            currentTrackId = current?.id,
                            isPlaying = playerState.isPlaying,
                            listState = homeList,
                            onPlayQueue = ::playQueue,
                            onSeeAll = { nav("history") },
                        )
                    }
                }
            }

            /* ---------------- animated ••• menu ---------------- */
            AnimatedVisibility(
                visible = menuOpen,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f) +
                    slideInVertically(tween(220)) { -it / 6 },
                exit = fadeOut(tween(140)),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.38f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { menuOpen = false },
                    )
                    MenuPanel(
                        sessionUser = sessionUser,
                        onProfile = { nav("account") },
                        onReleases = { nav("releases") },
                        onNews = { nav("news") },
                        onHistory = { nav("history") },
                        onSettings = { nav("settings") },
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp),
                    )
                }
            }
        }

        /* ---------- draggable floating AI bubble (over every screen) ---------- */
        if (!showIntro && !menuOpen) {
            AiBubble(onClick = { aiChatOpen = true })
        }
    }
    }

    /* ---------- full player sheet ---------- */
    if (sheetOpen && queue.isNotEmpty() && controller != null) {
        PlayerSheet(
            track = current,
            state = playerState,
            controller = controller,
            downloadedIds = downloadedIds,
            downloadingIds = downloading.value,
            onDownload = ::download,
            onAddToPlaylist = { addToPlaylistTrack = it },
            onOpenExternal = { t ->
                t.webUri?.let { uri ->
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(uri)
                            )
                        )
                    }
                }
            },
            onDismiss = { sheetOpen = false },
            onActions = { actionsTrack = it },
        )
    }

    /* ---------- track actions sheet (long-press / •••) ---------- */
    actionsTrack?.let { t ->
        TrackActionsSheet(
            track = t,
            downloaded = t.id in downloadedIds,
            downloading = t.id in downloading.value,
            onDismiss = { actionsTrack = null },
            onPlaySimilar = { tr ->
                actionsTrack = null
                scope.launch {
                    val rec = withContext(Dispatchers.IO) {
                        SearchRepository.recommend(
                            History.list(context),
                            trending + libraryTracks + recommendations,
                        )
                    }
                    val list = (listOf(tr) + rec.filter { it.id != tr.id }).distinctBy { it.id }
                    playQueue(list, 0)
                }
            },
            onAddToPlaylist = {
                addToPlaylistTrack = it
                actionsTrack = null
            },
            onDownload = { download(it) },
            onCopyLink = { tr ->
                actionsTrack = null
                val link = tr.webUri ?: tr.mediaUri
                if (link.isNotBlank()) {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    cm?.setPrimaryClip(
                        android.content.ClipData.newPlainText("Lyrically link", link)
                    )
                }
            },
            onViewArtist = {
                artistSeed = it
                actionsTrack = null
                nav("artist")
            },
            onViewAlbum = {
                albumName = it.album
                albumTracks = emptyList()
                albumSeed = it
                actionsTrack = null
                nav("album")
            },
            onDetails = {
                detailsTrack = it
                actionsTrack = null
            },
        )
    }

    detailsTrack?.let { t ->
        DetailsDialog(track = t, onDismiss = { detailsTrack = null })
    }

    /* ---------- AI chat sheet (from the ✨ bubble) ---------- */
    if (aiChatOpen) {
        AiChatSheet(onDismiss = { aiChatOpen = false })
    }

    /* ---------- add-to-playlist dialog ---------- */
    addToPlaylistTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { addToPlaylistTrack = null },
            title = { Text("Add to playlist") },
            text = {
                Column(
                    Modifier
                        .height(280.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    playlists.forEach { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    Playlists.addTrack(context, p.id, track)
                                    dataVersion++
                                    addToPlaylistTrack = null
                                }
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.name, fontWeight = FontWeight.Bold)
                                Text(
                                    "${p.tracks.size} songs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val p = Playlists.create(context, "My playlist")
                        Playlists.addTrack(context, p.id, track)
                        dataVersion++
                        addToPlaylistTrack = null
                    }) {
                        Icon(AppIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("New playlist")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addToPlaylistTrack = null }) { Text("Close") }
            },
        )
    }
}

/* ============================================================ intro */

@Composable
private fun IntroScreen() {
    val reduce = LocalReduceMotion.current
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduce) {
            enter.snapTo(1f)
        } else {
            enter.animateTo(
                1f,
                animationSpec = tween(650, delayMillis = 320, easing = FastOutSlowInEasing),
            )
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        // waves rush in from the left and keep rolling
        WaveIntroBackdrop(Modifier.fillMaxSize())
        Column(
            Modifier.graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 46f
                scaleX = 0.9f + enter.value * 0.1f
                scaleY = 0.9f + enter.value * 0.1f
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SplashLogo(size = 112.dp)
            Spacer(Modifier.height(22.dp))
            Text(
                "Lyrically",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.03).sp,
            )
            Text(
                "music, perfected",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.18.sp,
            )
        }
    }
}

/* ============================================================ top bar + menu */

@Composable
private fun AppTopBar(
    screen: String,
    sessionUser: String?,
    menuOpen: Boolean,
    onMenuToggle: () -> Unit,
    onBack: () -> Unit,
) {
    val rootScreen = screen == "home" || screen == "search" || screen == "library"
    val title = when (screen) {
        "home" -> "Lyrically"
        "search" -> "Search"
        "library" -> "Library"
        "playlists" -> "Playlists"
        "history" -> "History"
        "settings" -> "Settings"
        "lyricsproviders" -> "Lyrics"
        "account" -> "Account"
        "news" -> "News From Developers"
        "releases" -> "New Releases"
        "artist" -> "Artist"
        "album" -> "Album"
        else -> "Browse"
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rootScreen) {
            SplashLogo(size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
            )
        } else {
            IconButton(onClick = onBack) {
                Icon(AppIcons.ArrowLeft, contentDescription = "Back")
            }
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        if (rootScreen) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .clickable(onClick = onMenuToggle),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "•••",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = if (menuOpen) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // small notification dot like the reference design
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(9.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun MenuPanel(
    sessionUser: String?,
    onProfile: () -> Unit,
    onReleases: () -> Unit,
    onNews: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.width(290.dp),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onProfile)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(sessionUser, size = 46.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        sessionUser ?: "Guest",
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (sessionUser != null) "View profile" else "Log in or register",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(AppIcons.ChevronRight, contentDescription = null)
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            MenuItem("New releases", AppIcons.Star, onClick = onReleases)
            MenuItem("News From Developers", AppIcons.Lines, badge = true, onClick = onNews)
            MenuItem("History", AppIcons.Clock, onClick = onHistory)
            MenuItem("Settings", AppIcons.Gear, onClick = onSettings)
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, badge: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (badge) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/* ============================================================ bottom nav */

@Composable
private fun BottomNav(current: String, onSelect: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            NavItem("home", "Home", AppIcons.Home, current == "home") { onSelect("home") }
            NavItem("search", "Search", AppIcons.Search, current == "search") { onSelect("search") }
            NavItem("library", "Library", AppIcons.Grid, current == "library") { onSelect("library") }
        }
    }
}

@Composable
private fun NavItem(
    tag: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    else Color.Transparent
                )
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/* ============================================================ simple screens */

@Composable
private fun InfoScreen(title: String, body: String) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Card(
            Modifier.fillMaxWidth().revealOnEnter(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.02).sp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SeeAllScreen(
    listState: androidx.compose.foundation.lazy.LazyListState,
    title: String,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "head") {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.revealOnEnter(),
            )
        }
        itemsIndexed(
            tracks, key = { _, t -> t.id }
        ) { i, t ->
            TrackRow(
                track = t,
                active = t.id == currentTrackId,
                isPlaying = isPlaying,
                delayMillis = (i % 6) * 60,
                onClick = { onPlayQueue(tracks, i) },
            )
        }
    }
}
