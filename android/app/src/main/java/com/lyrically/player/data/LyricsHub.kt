package com.lyrically.player.data

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * App-level bridge between the lyrics panel and the AI chat's tools.
 *
 * The lyrics panel (MiniPlayer.kt) publishes what it is showing and installs
 * live apply-callbacks while it is on screen; MainActivity publishes the
 * current track. The AI's tools (AiTools.kt) read and drive this, so the
 * assistant can actually fix lyrics that don't follow or glow — live in the
 * panel when it is open, or persisted to the stores (and picked up on the
 * next fetch) when it is not.
 */
object LyricsHub {
    /** The track the player is on (set by MainActivity). */
    val track = MutableStateFlow<Track?>(null)

    /** The lyrics result currently shown in the panel (set by the panel). */
    val result = MutableStateFlow<LyricsResult?>(null)

    /** The per-song timing offset currently applied in the panel. */
    val offsetMs = MutableStateFlow(0)

    /** True while the lyrics panel is on screen (apply-callbacks installed). */
    val panelOpen = MutableStateFlow(false)

    /** Live update hooks, installed by the panel; null when it isn't shown. */
    var applyResult: ((LyricsResult) -> Unit)? = null
    var applyOffset: ((Int) -> Unit)? = null

    /**
     * Set by "Fix with AI tools" actions anywhere in the app; MainActivity
     * observes it, opens the AI chat and sends this request automatically.
     */
    val chatRequest = MutableStateFlow<String?>(null)
}
