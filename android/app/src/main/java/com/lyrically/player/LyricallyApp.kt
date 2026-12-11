package com.lyrically.player

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.lyrically.player.data.OfflineStore
import com.lyrically.player.data.Track
import kotlinx.coroutines.flow.MutableStateFlow

class LyricallyApp : Application() {

    companion object {
        /** Live list of songs saved for offline playback. */
        val offlineTracks = MutableStateFlow<List<Track>>(emptyList())

        /** Bumped when settings (e.g. background image) change. */
        val settingsVersion = MutableStateFlow(0)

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
        prefs = getSharedPreferences("lyrically", MODE_PRIVATE)
        refreshOffline(this)
    }
}
