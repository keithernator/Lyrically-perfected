package com.lyrically.player

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.lyrically.player.data.OfflineStore
import com.lyrically.player.data.Track
import com.lyrically.player.data.Updater
import kotlinx.coroutines.flow.MutableStateFlow

class LyricallyApp : Application() {

    companion object {
        /** Live list of songs saved for offline playback. */
        val offlineTracks = MutableStateFlow<List<Track>>(emptyList())

        /** Bumped when settings (e.g. background image) change. */
        val settingsVersion = MutableStateFlow(0)

        /** Application context for background work (playback gating, etc.). */
        lateinit var app: LyricallyApp
            private set

        lateinit var prefs: SharedPreferences
            private set

        fun refreshOffline(context: Context) {
            offlineTracks.value = OfflineStore.load(context)
        }

        fun bumpSettings() {
            settingsVersion.value = settingsVersion.value + 1
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = this
        prefs = getSharedPreferences("lyrically", MODE_PRIVATE)
        refreshOffline(this)
        // Periodic (~6 h) background check for new versions.
        Updater.schedule(this)
    }
}
