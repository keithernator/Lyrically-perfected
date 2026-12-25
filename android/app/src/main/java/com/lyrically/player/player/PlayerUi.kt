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
import com.lyrically.player.data.Track
import kotlinx.coroutines.delay

/** Binds the UI to the [PlaybackService] media session. */
fun buildController(context: Context, onReady: (MediaController) -> Unit) {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    future.addListener({
        try {
            val c = future.get()
            PlayerBus.controller.value = c
            onReady(c)
        } catch (e: Exception) {
            // Service failed to bind; the app stays usable with browsing/search.
        }
    }, ContextCompat.getMainExecutor(context))
}

/**
 * Live view of the connected controller. [buildController] publishes it here.
 * Code that may run after a suspension point (playQueue's bind-wait) must read
 * THIS instead of a captured `controller` variable — a captured value stays null
 * for the whole bind window and silently drops the tap.
 */
object PlayerBus {
    val controller = kotlinx.coroutines.flow.MutableStateFlow<MediaController?>(null)
}

/** Builds the queue media item for a track. */
fun mediaItemOf(t: Track): MediaItem =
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

/** Replaces the controller queue with [tracks] and starts playback at [startIndex]. */
fun playTracks(controller: MediaController, tracks: List<Track>, startIndex: Int) {
    if (tracks.isEmpty()) return
    val items = tracks.map { mediaItemOf(it) }
    controller.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
    controller.prepare()
    // Tap = play. (The lyrics-loading gate that used to pause playback here
    // was removed — it could leave songs stuck paused at 0:00.)
    controller.play()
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
    val lowPower = com.lyrically.player.ui.LocalLowBattery.current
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

    LaunchedEffect(controller, isPlaying, lowPower) {
        while (controller != null) {
            // Re-read the player's position every tick: the highlight can
            // never drift and always reflects seeks and pauses.
            position = controller.currentPosition.coerceAtLeast(0L)
            if (controller.duration > 0) duration = controller.duration
            // ~100 ms keeps the lyrics line-following tight and smooth;
            // low battery mode relaxes it to 250 ms to save power.
            delay(
                when {
                    !isPlaying -> 1_500L
                    lowPower -> 250L
                    else -> 100L
                }
            )
        }
    }

    return PlayerState(isPlaying, currentIndex, repeatMode, shuffle, position, duration)
}
