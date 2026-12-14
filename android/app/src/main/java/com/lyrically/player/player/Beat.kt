package com.lyrically.player.player

import androidx.compose.runtime.mutableStateOf

/**
 * Beat bus: bumps [beatState] on every beat so UI effects can pulse in time
 * with the music. Beats come from the word onsets of the timed lyrics — the
 * audio-tap processor that used to feed this was removed along with the
 * custom audio sink (the player's audio path is stock now).
 */
object BeatBus {
    val beatState = mutableStateOf(0L)

    internal fun onBeat() {
        beatState.value = beatState.value + 1
    }
}
