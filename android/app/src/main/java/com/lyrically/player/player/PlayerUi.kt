package com.lyrically.player.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lyrically.player.LyricallyApp
import com.lyrically.player.data.LyricsRepository
import com.lyrically.player.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Binds the UI to the [PlaybackService] media session. */
fun buildController(context: Context, onReady: (MediaController) -> Unit) {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    future.addListener({
        try {
            onReady(future.get())
        } catch (e: Exception) {
            // Service failed to bind; the app stays usable with browsing/search.
        }
    }, ContextCompat.getMainExecutor(context))
}

/** Replaces the controller queue with [tracks] and starts playback at [startIndex]. */
fun playTracks(controller: MediaController, tracks: List<Track>, startIndex: Int) {
    if (tracks.isEmpty()) return
    // Songs that can't play (no resolvable audio) never enter the queue.
    val playable = tracks.filter { it.mediaUri.isNotBlank() }
    if (playable.isEmpty()) return
    PlaybackGate.register(playable)
    val wantedId = tracks.getOrNull(startIndex)?.id
    val start = playable.indexOfFirst { it.id == wantedId }
        .coerceAtLeast(0)
        .coerceAtMost(playable.lastIndex)
    val items = playable.map { t ->
        MediaItem.Builder()
            .setMediaId(t.id)
            .setUri(t.mediaUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setArtist(t.artist)
                    .setArtworkUri(t.artworkUri?.let(Uri::parse))
                    .build()
            )
            .build()
    }
    controller.setMediaItems(items, start, 0L)
    controller.prepare()
    // The song stays paused until its lyrics are loaded, so playback and the
    // karaoke glow start together.
    PlaybackGate.hold(controller, playable[start])
}

/**
 * Holds a song paused until its lyrics have loaded, then starts playback —
 * so the karaoke glow is ready the moment the music begins. Applies to new
 * selections and to auto-advance between queued songs. A generation guard
 * makes sure only the most recent request resumes playback, and a 12 s cap
 * guarantees playback never gets stuck if lyrics are slow or missing.
 */
object PlaybackGate {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val known = java.util.Collections.synchronizedMap(LinkedHashMap<String, Track>(32))
    private var generation = 0

    fun register(tracks: List<Track>) {
        synchronized(known) { for (t in tracks) known[t.id] = t }
    }

    /** Pause now; resume once [track]'s lyrics load (or the cap elapses). */
    fun hold(controller: MediaController, track: Track) {
        val gen = synchronized(this) { ++generation }
        controller.playWhenReady = false
        scope.launch {
            withTimeoutOrNull(12_000) {
                runCatching { LyricsRepository.forTrack(LyricallyApp.app, track) }
            }
            if (gen == generation &&
                controller.currentMediaItem?.mediaId == track.id &&
                !controller.isPlaying
            ) {
                controller.play()
            }
        }
    }

    /** Queue transitions (auto-advance / skip): gate the incoming song too. */
    fun onTrackChanged(controller: MediaController, mediaId: String?) {
        if (mediaId == null) return
        val track = synchronized(known) { known[mediaId] }
        if (track == null) {
            // Unknown item: never stall playback on it.
            controller.play()
        } else {
            hold(controller, track)
        }
    }
}

data class PlayerState(
    val isPlaying: Boolean = false,
    val currentIndex: Int = 0,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffle: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
)

/** Observes a nullable controller and exposes its state as Compose state. */
@Composable
fun rememberPlayerState(controller: MediaController?): PlayerState {
    var isPlaying by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableStateOf(0) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    var shuffle by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    DisposableEffect(controller) {
        if (controller == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(v: Boolean) {
                    isPlaying = v
                }

                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    currentIndex = controller.currentMediaItemIndex
                    duration = controller.duration.coerceAtLeast(0L)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    duration = controller.duration.coerceAtLeast(0L)
                }

                override fun onRepeatModeChanged(mode: Int) {
                    repeatMode = mode
                }

                override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                    shuffle = enabled
                }
            }
            controller.addListener(listener)
            isPlaying = controller.isPlaying
            currentIndex = controller.currentMediaItemIndex
            repeatMode = controller.repeatMode
            shuffle = controller.shuffleModeEnabled
            onDispose { controller.removeListener(listener) }
        }
    }

    LaunchedEffect(controller, isPlaying) {
        while (controller != null) {
            position = controller.currentPosition.coerceAtLeast(0L)
            if (controller.duration > 0) duration = controller.duration
            // 250 ms keeps the lyrics line-following tight and smooth
            delay(if (isPlaying) 250L else 1_500L)
        }
    }

    return PlayerState(isPlaying, currentIndex, repeatMode, shuffle, position, duration)
}
