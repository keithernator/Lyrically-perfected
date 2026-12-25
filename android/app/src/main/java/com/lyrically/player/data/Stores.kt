package com.lyrically.player.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local persistence: accounts, session, history, playlists and settings.
 * Everything stays on-device (SharedPreferences + JSON). Passwords are stored
 * as PBKDF2 hashes with per-user random salts — never in plain text.
 */

private fun prefs(context: Context) =
    context.getSharedPreferences("lyrically_data", Context.MODE_PRIVATE)

private fun readJson(context: Context, key: String, fallback: String = "{}"): JSONObject {
    val raw = prefs(context).getString(key, fallback) ?: fallback
    return try {
        JSONObject(raw)
    } catch (e: Exception) {
        JSONObject()
    }
}

private fun readJsonArr(context: Context, key: String): JSONArray {
    val raw = prefs(context).getString(key, "[]") ?: "[]"
    return try {
        JSONArray(raw)
    } catch (e: Exception) {
        JSONArray()
    }
}

private fun writeJson(context: Context, key: String, obj: JSONObject) {
    prefs(context).edit().putString(key, obj.toString()).apply()
}

private fun writeJsonArr(context: Context, key: String, arr: JSONArray) {
    prefs(context).edit().putString(key, arr.toString()).apply()
}

/* ------------------------------------------------------------- accounts */

object Accounts {
    private const val KEY = "accounts"
    private const val SESSION = "session_user"
    private const val ITERATIONS = 12_000

    private fun hash(password: String, salt: ByteArray): String {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        return Base64.encodeToString(skf.generateSecret(spec).encoded, Base64.NO_WRAP)
    }

    fun register(context: Context, username: String, password: String): String? {
        val name = username.trim()
        if (name.length < 2) return "Username must be at least 2 characters"
        if (password.length < 4) return "Password must be at least 4 characters"
        val root = readJson(context, KEY)
        if (root.has(name)) return "That username is already registered"
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        root.put(name, JSONObject().apply {
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("hash", hash(password, salt))
            put("created", System.currentTimeMillis())
        })
        writeJson(context, KEY, root)
        return login(context, name, password)
    }

    fun login(context: Context, username: String, password: String): String? {
        val name = username.trim()
        val user = readJson(context, KEY).optJSONObject(name)
            ?: return "No account with that username"
        val salt = Base64.decode(user.getString("salt"), Base64.NO_WRAP)
        if (hash(password, salt) != user.getString("hash")) return "Incorrect password"
        prefs(context).edit().putString(SESSION, name).apply()
        return null
    }

    fun logout(context: Context) {
        prefs(context).edit().remove(SESSION).apply()
    }

    fun currentUser(context: Context): String? =
        prefs(context).getString(SESSION, null)
}

/* ------------------------------------------------------------- history */

object History {
    private const val KEY = "history"
    private const val MAX = 100

    fun record(context: Context, track: Track) {
        val arr = readJsonArr(context, KEY)
        // De-duplicate by track id so history stays compact.
        val kept = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getJSONObject("track").optString("id") != track.id) kept.put(o)
        }
        kept.put(JSONObject().apply {
            put("track", track.toJson())
            put("playedAt", System.currentTimeMillis())
        })
        while (kept.length() > MAX) kept.remove(0)
        writeJsonArr(context, KEY, kept)
    }

    fun list(context: Context): List<HistoryEntry> {
        val arr = readJsonArr(context, KEY)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HistoryEntry(Track.fromJson(o.getJSONObject("track")), o.optLong("playedAt"))
        }.reversed()
    }

    /** Most-recently played tracks, deduplicated — feeds "Continue listening". */
    fun recentTracks(context: Context, limit: Int = 12): List<Track> =
        list(context).map { it.track }.distinctBy { it.id }.take(limit)

    fun clear(context: Context) = writeJsonArr(context, KEY, JSONArray())

    /** Raw chronological array for cloud sync. */
    fun toJsonArray(context: Context): JSONArray = readJsonArr(context, KEY)

    /** Replace local history with a cloud copy. */
    fun replaceAll(context: Context, arr: JSONArray) = writeJsonArr(context, KEY, arr)
}

/* ------------------------------------------------------------- playlists */

object Playlists {
    private const val KEY = "playlists"

    fun list(context: Context): List<Playlist> {
        val arr = readJsonArr(context, KEY)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Playlist(
                id = o.getString("id"),
                name = o.optString("name", "Playlist"),
                tracks = trackListFromJson(o.optJSONArray("tracks") ?: JSONArray()),
                createdAt = o.optLong("createdAt"),
            )
        }
    }

    fun create(context: Context, name: String): Playlist {
        val playlist = Playlist(
            id = "pl-${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "My playlist" },
            tracks = emptyList(),
            createdAt = System.currentTimeMillis(),
        )
        val arr = readJsonArr(context, KEY)
        arr.put(JSONObject().apply {
            put("id", playlist.id)
            put("name", playlist.name)
            put("createdAt", playlist.createdAt)
            put("tracks", JSONArray())
        })
        writeJsonArr(context, KEY, arr)
        return playlist
    }

    fun delete(context: Context, id: String) {
        val arr = readJsonArr(context, KEY)
        val kept = JSONArray()
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("id") != id) kept.put(arr.getJSONObject(i))
        }
        writeJsonArr(context, KEY, kept)
    }

    fun addTrack(context: Context, playlistId: String, track: Track) {
        val arr = readJsonArr(context, KEY)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == playlistId) {
                val tracks = o.optJSONArray("tracks") ?: JSONArray()
                for (j in 0 until tracks.length()) {
                    if (tracks.getJSONObject(j).optString("id") == track.id) return
                }
                tracks.put(track.toJson())
                o.put("tracks", tracks)
                break
            }
        }
        writeJsonArr(context, KEY, arr)
    }

    fun removeTrack(context: Context, playlistId: String, trackId: String) {
        val arr = readJsonArr(context, KEY)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == playlistId) {
                val tracks = o.optJSONArray("tracks") ?: JSONArray()
                val kept = JSONArray()
                for (j in 0 until tracks.length()) {
                    val t = tracks.getJSONObject(j)
                    if (t.optString("id") != trackId) kept.put(t)
                }
                o.put("tracks", kept)
                break
            }
        }
        writeJsonArr(context, KEY, arr)
    }

    /** Raw array for cloud sync. */
    fun toJsonArray(context: Context): JSONArray = readJsonArr(context, KEY)

    /** Replace local playlists with a cloud copy. */
    fun replaceAll(context: Context, arr: JSONArray) = writeJsonArr(context, KEY, arr)
}

/* ------------------------------------------------------------- settings */

/** Per-song lyric source picks: track id → the provider the user chose. */
object LyricPicks {
    private const val KEY = "lyricPicks"

    fun get(context: Context, trackId: String): String =
        readJson(context, KEY).optString(trackId, "")

    fun set(context: Context, trackId: String, source: String) {
        val o = readJson(context, KEY)
        if (source.isBlank()) o.remove(trackId) else o.put(trackId, source)
        writeJson(context, KEY, o)
    }
}

/**
 * Per-song timing offset in ms (−300…+300): shifts the whole lyric timeline
 * later (+) or earlier (−) to match sources whose timestamps are slightly off.
 */
object LyricOffsets {
    private const val KEY = "lyricOffsets"

    fun get(context: Context, trackId: String): Int =
        readJson(context, KEY).optInt(trackId, 0)

    fun set(context: Context, trackId: String, ms: Int) {
        val o = readJson(context, KEY)
        val v = ms.coerceIn(-300, 300)
        if (v == 0) o.remove(trackId) else o.put(trackId, v)
        writeJson(context, KEY, o)
    }
}

/**
 * Forced-alignment results cached on disk: track id → the timed lines built
 * from the audio + the source's plain text. Saved so alignment runs at most
 * once per song and never re-spends the user's transcription credits.
 */
object AlignedLyrics {
    private const val KEY = "alignedLyrics"

    /** Cached lines for this song, only when they were aligned from [source]. */
    fun get(context: Context, trackId: String, source: String): List<LyricLine>? {
        val o = readJson(context, KEY).optJSONObject(trackId) ?: return null
        if (o.optString("source") != source) return null
        val arr = o.optJSONArray("lines") ?: return null
        return buildList {
            for (i in 0 until arr.length()) {
                val l = arr.optJSONArray(i) ?: continue
                val ws = l.optJSONArray(2)
                add(
                    LyricLine(
                        timeMs = l.optLong(0, Long.MAX_VALUE),
                        text = l.optString(1, ""),
                        wordStarts = ws?.let { w -> (0 until w.length()).map { w.optLong(it) } },
                    )
                )
            }
        }.ifEmpty { null }
    }

    fun set(context: Context, trackId: String, source: String, lines: List<LyricLine>) {
        val o = readJson(context, KEY)
        o.put(trackId, JSONObject().apply {
            put("source", source)
            put("lines", JSONArray().apply {
                for (l in lines) {
                    put(JSONArray().apply {
                        put(l.timeMs)
                        put(l.text)
                        put(l.wordStarts?.let { ws -> JSONArray(ws) } ?: JSONObject.NULL)
                    })
                }
            })
        })
        writeJson(context, KEY, o)
    }

    fun clearAll(context: Context) = writeJson(context, KEY, JSONObject())
}

object Settings {
    private const val KEY = "settings"

    private data class Keys(
        val youtubeApiKey: String = "",
        val spotifyClientId: String = "",
        val spotifyClientSecret: String = "",
        val elevenLabsApiKey: String = "",
        val openAiApiKey: String = "",
        val openAiBaseUrl: String = "",
        val alignEngine: String = "",
        val bgImageFile: String = "",
        val bgOpacity: Float = 0.18f,
        val lyricsProviders: String = "",
        val lyricsLanguage: String = "en",
        val translationEnabled: Boolean = true,
        val aiKey: String = "",
        val aiBase: String = "",
        val aiModel: String = "",
        val aiHelpEnabled: Boolean = true,
        val aiLyricsSearch: Boolean = true,
        val lowBattery: Boolean = false,
        val autoUpdateCheck: Boolean = true,
    )

    private fun load(context: Context): Keys {
        val o = readJson(context, KEY)
        return Keys(
            youtubeApiKey = o.optString("youtubeApiKey", ""),
            spotifyClientId = o.optString("spotifyClientId", ""),
            spotifyClientSecret = o.optString("spotifyClientSecret", ""),
            elevenLabsApiKey = o.optString("elevenLabsApiKey", ""),
            openAiApiKey = o.optString("openAiApiKey", ""),
            openAiBaseUrl = o.optString("openAiBaseUrl", ""),
            alignEngine = o.optString("alignEngine", ""),
            bgImageFile = o.optString("bgImageFile", ""),
            bgOpacity = o.optDouble("bgOpacity", 0.18).toFloat(),
            lyricsProviders = o.optString("lyricsProvidersV3", ""),
            lyricsLanguage = o.optString("lyricsLanguage", "en"),
            translationEnabled = o.optBoolean("translationEnabled", true),
            aiKey = o.optString("aiKey", ""),
            aiBase = o.optString("aiBase", ""),
            aiModel = o.optString("aiModel", ""),
            aiHelpEnabled = o.optBoolean("aiHelpEnabled", true),
            aiLyricsSearch = o.optBoolean("aiLyricsSearch", true),
            lowBattery = o.optBoolean("lowBattery", false),
            autoUpdateCheck = o.optBoolean("autoUpdateCheck", true),
        )
    }

    private fun save(context: Context, keys: Keys) = writeJson(context, KEY, JSONObject().apply {
        put("youtubeApiKey", keys.youtubeApiKey)
        put("spotifyClientId", keys.spotifyClientId)
        put("spotifyClientSecret", keys.spotifyClientSecret)
        put("elevenLabsApiKey", keys.elevenLabsApiKey)
        put("openAiApiKey", keys.openAiApiKey)
        put("openAiBaseUrl", keys.openAiBaseUrl)
        put("alignEngine", keys.alignEngine)
        put("bgImageFile", keys.bgImageFile)
        put("bgOpacity", keys.bgOpacity.toDouble())
        put("lyricsProvidersV3", keys.lyricsProviders)
        put("lyricsLanguage", keys.lyricsLanguage)
        put("translationEnabled", keys.translationEnabled)
        put("aiKey", keys.aiKey)
        put("aiBase", keys.aiBase)
        put("aiModel", keys.aiModel)
        put("aiHelpEnabled", keys.aiHelpEnabled)
        put("aiLyricsSearch", keys.aiLyricsSearch)
        put("lowBattery", keys.lowBattery)
        put("autoUpdateCheck", keys.autoUpdateCheck)
    })

    fun youtubeApiKey(context: Context): String = load(context).youtubeApiKey
    fun spotifyClientId(context: Context): String = load(context).spotifyClientId
    fun spotifyClientSecret(context: Context): String = load(context).spotifyClientSecret
    fun elevenLabsApiKey(context: Context): String = load(context).elevenLabsApiKey
    fun openAiApiKey(context: Context): String = load(context).openAiApiKey
    fun openAiBaseUrl(context: Context): String = load(context).openAiBaseUrl
    fun alignEngine(context: Context): String = load(context).alignEngine
    fun bgImageFile(context: Context): String = load(context).bgImageFile
    fun bgOpacity(context: Context): Float = load(context).bgOpacity
    fun lyricsProviders(context: Context): String = load(context).lyricsProviders
    fun lyricsLanguage(context: Context): String = load(context).lyricsLanguage
    fun translationEnabled(context: Context): Boolean = load(context).translationEnabled
    fun aiKey(context: Context): String = load(context).aiKey
    fun aiBase(context: Context): String = load(context).aiBase
    fun aiModel(context: Context): String = load(context).aiModel
    fun aiHelpEnabled(context: Context): Boolean = load(context).aiHelpEnabled
    fun aiLyricsSearch(context: Context): Boolean = load(context).aiLyricsSearch
    fun lowBattery(context: Context): Boolean = load(context).lowBattery
    fun autoUpdateCheck(context: Context): Boolean = load(context).autoUpdateCheck

    fun setYoutubeApiKey(context: Context, v: String) =
        save(context, load(context).copy(youtubeApiKey = v.trim()))

    fun setSpotifyClientId(context: Context, v: String) =
        save(context, load(context).copy(spotifyClientId = v.trim()))

    fun setSpotifyClientSecret(context: Context, v: String) =
        save(context, load(context).copy(spotifyClientSecret = v.trim()))

    fun setElevenLabsApiKey(context: Context, v: String) =
        save(context, load(context).copy(elevenLabsApiKey = v.trim()))

    fun setOpenAiApiKey(context: Context, v: String) =
        save(context, load(context).copy(openAiApiKey = v.trim()))

    fun setOpenAiBaseUrl(context: Context, v: String) =
        save(context, load(context).copy(openAiBaseUrl = v.trim()))

    fun setAlignEngine(context: Context, v: String) =
        save(context, load(context).copy(alignEngine = v.trim()))

    fun setBgImageFile(context: Context, v: String) =
        save(context, load(context).copy(bgImageFile = v))

    fun setBgOpacity(context: Context, v: Float) =
        save(context, load(context).copy(bgOpacity = v))

    fun setLyricsProviders(context: Context, v: String) =
        save(context, load(context).copy(lyricsProviders = v))

    fun setLyricsLanguage(context: Context, v: String) =
        save(context, load(context).copy(lyricsLanguage = v))

    fun setTranslationEnabled(context: Context, v: Boolean) =
        save(context, load(context).copy(translationEnabled = v))

    fun setAiKey(context: Context, v: String) =
        save(context, load(context).copy(aiKey = v.trim()))

    fun setAiBase(context: Context, v: String) =
        save(context, load(context).copy(aiBase = v.trim()))

    fun setAiModel(context: Context, v: String) =
        save(context, load(context).copy(aiModel = v.trim()))

    fun setAiHelpEnabled(context: Context, v: Boolean) =
        save(context, load(context).copy(aiHelpEnabled = v))

    fun setAiLyricsSearch(context: Context, v: Boolean) =
        save(context, load(context).copy(aiLyricsSearch = v))

    fun setLowBattery(context: Context, v: Boolean) =
        save(context, load(context).copy(lowBattery = v))

    fun setAutoUpdateCheck(context: Context, v: Boolean) =
        save(context, load(context).copy(autoUpdateCheck = v))
}

/**
 * AI-corrected lyrics per song (track id → the corrected lines, timings
 * preserved where the correction kept the same line count). Once the user
 * applies a correction it wins over every provider for that song; picking a
 * source again in the compare view clears it.
 */
object AiFixes {
    private const val KEY = "aiFixes"

    fun get(context: Context, trackId: String): LyricsResult? {
        val o = readJson(context, KEY).optJSONObject(trackId) ?: return null
        val arr = o.optJSONArray("lines") ?: return null
        val lines = buildList {
            for (i in 0 until arr.length()) {
                val l = arr.optJSONArray(i) ?: continue
                val ws = l.optJSONArray(2)
                add(
                    LyricLine(
                        timeMs = l.optLong(0, Long.MAX_VALUE),
                        text = l.optString(1, ""),
                        wordStarts = ws?.let { w -> (0 until w.length()).map { w.optLong(it) } },
                    )
                )
            }
        }.ifEmpty { null } ?: return null
        return LyricsResult(o.optString("source", "AI · corrected"), lines)
    }

    fun set(context: Context, trackId: String, source: String, lines: List<LyricLine>) {
        val o = readJson(context, KEY)
        o.put(trackId, JSONObject().apply {
            put("source", source)
            put("lines", JSONArray().apply {
                for (l in lines) {
                    put(JSONArray().apply {
                        put(l.timeMs)
                        put(l.text)
                        put(l.wordStarts?.let { ws -> JSONArray(ws) } ?: JSONObject.NULL)
                    })
                }
            })
        })
        writeJson(context, KEY, o)
    }

    fun clear(context: Context, trackId: String) {
        val o = readJson(context, KEY)
        o.remove(trackId)
        writeJson(context, KEY, o)
    }
}

/* --------------------------------------------------- recent searches */

object RecentSearches {
    private const val KEY = "recent_searches"
    private const val MAX = 12

    fun list(context: Context): List<String> {
        val arr = readJsonArr(context, KEY)
        return (0 until arr.length()).mapNotNull { i -> arr.optString(i).ifBlank { null } }
    }

    fun add(context: Context, query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val kept = JSONArray()
        kept.put(q)
        val arr = readJsonArr(context, KEY)
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotBlank() && !s.equals(q, ignoreCase = true)) kept.put(s)
        }
        while (kept.length() > MAX) kept.remove(kept.length() - 1)
        writeJsonArr(context, KEY, kept)
    }

    fun remove(context: Context, query: String) {
        val kept = JSONArray()
        val arr = readJsonArr(context, KEY)
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotBlank() && !s.equals(query, ignoreCase = true)) kept.put(s)
        }
        writeJsonArr(context, KEY, kept)
    }

    fun clear(context: Context) = writeJsonArr(context, KEY, JSONArray())
}
