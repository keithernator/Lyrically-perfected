package com.lyrically.player.player

import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Background playback service: notification and lock-screen controls come
 * from Media3. The audio path is STOCK — no custom sinks or processors stand
 * between decoded audio and the speaker. (The beat-tap sink that used to wrap
 * every buffer here is gone; the karaoke star pulses from the timed lyrics.)
 * Every playback failure is reported in a toast: nothing fails silently.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // The stream URLs come from YouTube's ANDROID client and can reject
        // other user agents with 403s — send a matching one on every request.
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip")
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                // handleAudioFocus = false: with true, a denied/failed focus request
                // leaves the player "ready but suppressed": the song loads (duration
                // shows) yet stays frozen at 0:00 with no audio and no error. This is
                // a music app; never let focus arbitration decide whether the tapped
                // song may play.
                /* handleAudioFocus = */ false
            )
            .build()
        // Songs that can't play are dropped from the queue automatically —
        // and every failure, drop or not, is now visible.
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val name = error.errorCodeName
                val permanent = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                    PlaybackException.ERROR_CODE_REMOTE_ERROR -> true
                    else -> false
                }
                val idx = player.currentMediaItemIndex
                if (permanent && idx in 0 until player.mediaItemCount) {
                    player.removeMediaItems(idx, idx + 1)
                    Toast.makeText(
                        applicationContext, "Removed an unplayable song ($name)", Toast.LENGTH_SHORT
                    ).show()
                    if (player.mediaItemCount > 0) {
                        player.prepare()
                        player.play()
                    } else {
                        Toast.makeText(
                            applicationContext, "Nothing left in the queue", Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        applicationContext,
                        "Playback problem ($name) — tap play to retry",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
