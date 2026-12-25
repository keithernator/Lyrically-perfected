package com.lyrically.player.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The five original demo tracks bundled inside the APK (playable offline). */
object Library {
    fun bundled(): List<Track> = listOf(
        Track(
            "b1", "Midnight Transit", "Low Orbit",
            "asset:///covers/cover-1.jpg", "asset:///audio/midnight-transit.mp3",
            96, TrackSource.BUNDLED,
            album = "City Lines",
            lyrics = "City lights in a window frame,\nthe last train hums your name.\n" +
                "Rails are singing lullabies\nunder violet skies.\n\n" +
                "Midnight transit, carry me home —\nthrough the dark, I'm not alone."
        ),
        Track(
            "b2", "Paper Planets", "Mira Vale",
            "asset:///covers/cover-2.jpg", "asset:///audio/paper-planets.mp3",
            115, TrackSource.BUNDLED,
            album = "Paper Moons",
            lyrics = "We folded worlds out of paper thin,\ndrew little moons with a safety pin.\n" +
                "Orbits quiet, orbits slow —\nwherever the paper planets go."
        ),
        Track(
            "b3", "Cassette Sunrise", "The Sundials",
            "asset:///covers/cover-3.jpg", "asset:///audio/cassette-sunrise.mp3",
            86, TrackSource.BUNDLED,
            album = "Gold Side",
            lyrics = "Rewind the morning, press play on the light,\na cassette sunrise burning bright.\n" +
                "Side A is summer, side B is gold —\na story on magnetic tape, retold."
        ),
        Track(
            "b4", "Rain on Glass", "Ivy Monroe",
            "asset:///covers/cover-4.jpg", "asset:///audio/rain-on-glass.mp3",
            109, TrackSource.BUNDLED,
            album = "Soft Weather",
            lyrics = "Rain on glass, a quiet parade,\nsoft confetti the night has made.\n" +
                "Every drop a word I never said —\nlet the clouds say them instead."
        ),
        Track(
            "b5", "Analog Dreams", "Vector Coast",
            "asset:///covers/cover-5.jpg", "asset:///audio/analog-dreams.mp3",
            79, TrackSource.BUNDLED,
            album = "Neon Grid",
            lyrics = "Neon grid and a plastic sun,\nanalog dreams on the run.\n" +
                "Tape hiss starlight, radio beams —\nwake me up from analog dreams."
        ),
    )
}

/** Songs saved into app storage for offline listening. */
object OfflineStore {
    fun dir(context: Context): File = File(context.filesDir, "offline").apply { mkdirs() }
    private fun indexFile(context: Context): File = File(dir(context), "index.json")

    fun load(context: Context): List<Track> {
        val index = indexFile(context)
        if (!index.exists()) return emptyList()
        return try {
            val arr = JSONArray(index.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val file = File(dir(context), o.getString("file"))
                if (!file.exists()) return@mapNotNull null
                // Bug fix (v0.1.0): prefer the locally saved artwork so covers
                // still render with no network.
                val artFile = File(dir(context), o.optString("artFile", ""))
                val artwork = when {
                    artFile.exists() -> Uri.fromFile(artFile).toString()
                    else -> o.optString("artwork").ifBlank { null }
                }
                Track(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    artist = o.getString("artist"),
                    artworkUri = artwork,
                    mediaUri = Uri.fromFile(file).toString(),
                    durationSec = o.optInt("duration", 0),
                    source = TrackSource.OFFLINE,
                    webUri = o.optString("web").ifBlank { null },
                    album = o.optString("album", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, track: Track, fileName: String, artFileName: String?) {
        try {
            val existing = readIndex(context)
            val kept = JSONArray()
            for (i in 0 until existing.length()) {
                val o = existing.getJSONObject(i)
                if (o.optString("id") != track.id) kept.put(o)
            }
            kept.put(JSONObject().apply {
                put("id", track.id)
                put("title", track.title)
                put("artist", track.artist)
                put("artwork", track.artworkUri ?: JSONObject.NULL)
                put("duration", track.durationSec)
                put("file", fileName)
                put("artFile", artFileName ?: "")
                put("web", track.webUri ?: JSONObject.NULL)
                put("album", track.album)
            })
            writeIndex(context, kept)
        } catch (e: Exception) {
            // index corruption is non-fatal
        }
    }

    private fun readIndex(context: Context): JSONArray {
        val f = indexFile(context)
        if (!f.exists()) return JSONArray()
        return try {
            JSONArray(f.readText())
        } catch (e: Exception) {
            JSONArray()
        }
    }

    private fun writeIndex(context: Context, arr: JSONArray) {
        indexFile(context).writeText(arr.toString())
    }
}

/** Downloads a streamed song (and its artwork) into app storage for offline use. */
object Downloader {
    suspend fun download(context: Context, track: Track): Boolean = withContext(Dispatchers.IO) {
        val source = track.downloadUri ?: return@withContext false
        return@withContext try {
            val dest = File(OfflineStore.dir(context), track.id + ".audio")
            val tmp = File(OfflineStore.dir(context), track.id + ".tmp")
            fetchTo(source, tmp)
            if (dest.exists()) dest.delete()
            val ok = tmp.renameTo(dest)

            // Bug fix (v0.1.0): save artwork locally too, so covers work offline.
            var artFileName: String? = null
            val art = track.artworkUri
            if (ok && art != null && art.startsWith("http")) {
                try {
                    val artFile = File(OfflineStore.dir(context), track.id + ".art")
                    fetchTo(art, artFile)
                    if (artFile.length() > 0) artFileName = artFile.name
                } catch (e: Exception) {
                    // artwork is best-effort
                }
            }
            if (ok) OfflineStore.add(context, track, dest.name, artFileName)
            ok
        } catch (e: Exception) {
            false
        }
    }

    private fun fetchTo(urlStr: String, dest: File) {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        try {
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}

/** Scan the phone's local music (MediaStore) into the library. */
object LocalMedia {
    fun scan(context: Context): List<Track> {
        val tracks = ArrayList<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        )
        val uri: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            uri, projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val albumNameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val title = c.getString(titleCol)?.ifBlank { null } ?: "Unknown title"
                val artist = c.getString(artistCol)?.ifBlank { null } ?: "Unknown artist"
                val durMs = c.getLong(durCol)
                val albumId = c.getLong(albumCol)
                tracks.add(
                    Track(
                        id = "local-$id",
                        title = title,
                        artist = artist,
                        artworkUri = ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"), albumId
                        ).toString(),
                        mediaUri = ContentUris.withAppendedId(uri, id).toString(),
                        durationSec = (durMs / 1000L).toInt(),
                        source = TrackSource.LOCAL,
                        album = c.getString(albumNameCol)?.ifBlank { null } ?: "",
                    )
                )
            }
        }
        return tracks
    }
}

/**
 * Online music search.
 *
 * - AUDIUS: full-length tracks from independent artists (free streaming API).
 * - ITUNES: Apple's search API with 30-second official previews.
 * - SPOTIFY: requires the user's own app credentials (Settings → Integrations);
 *   plays 30s previews when available and deep-links to Spotify otherwise.
 * - YOUTUBE: requires the user's own YouTube Data API key; results open in the
 *   YouTube app (downloading YouTube media violates YouTube's ToS).
 */
object SearchRepository {
    enum class Backend(val label: String) {
        AUDIUS("Audius · full songs"),
        ITUNES("iTunes · previews"),
        SPOTIFY("Spotify"),
        YOUTUBE("YouTube · plays in app"),
    }

    suspend fun search(context: Context, query: String, backend: Backend): List<Track> =
        withContext(Dispatchers.IO) {
            val found = when (backend) {
                Backend.AUDIUS -> audius(query)
                Backend.ITUNES -> itunes(query)
                Backend.SPOTIFY -> spotify(context, query)
                Backend.YOUTUBE -> youtube(query)
            }
            // Bug fix (v0.1.0): de-duplicate — APIs can return the same id twice,
            // which used to crash LazyColumn ("Key was already used").
            found.distinctBy { it.id }
        }

    /* ---------------------------------------------------- shared HTTP */

    private fun fetchJson(urlStr: String, headers: Map<String, String> = emptyMap()): JSONObject {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        try {
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun audiusHost(): String =
        fetchJson("https://api.audius.co").getJSONArray("data").getString(0)

    /* ---------------------------------------------------- Audius */

    private fun audius(query: String): List<Track> {
        val host = audiusHost()
        val q = URLEncoder.encode(query, "UTF-8")
        val data = fetchJson("$host/v1/tracks/search?query=$q&app_name=Lyrically")
            .optJSONArray("data") ?: JSONArray()
        val list = ArrayList<Track>()
        for (i in 0 until data.length()) {
            if (list.size >= 25) break
            val t = data.getJSONObject(i)
            val id = t.optString("id")
            if (id.isBlank()) continue
            list.add(audiusTrack(host, t))
        }
        return list
    }

    private fun audiusTrack(host: String, t: JSONObject): Track {
        val id = t.optString("id")
        val user = t.optJSONObject("user")
        val art = t.optJSONObject("artwork")
        val stream = "$host/v1/tracks/$id/stream?app_name=Lyrically"
        return Track(
            id = "audius-$id",
            title = t.optString("title", "Unknown"),
            artist = user?.optString("name", "")?.ifBlank { null } ?: "Audius artist",
            artworkUri = art?.optString("480x480", "")?.ifBlank { null }
                ?: art?.optString("150x150", "")?.ifBlank { null },
            mediaUri = stream,
            durationSec = t.optInt("duration", 0),
            source = TrackSource.ONLINE,
            downloadUri = stream,
            album = t.optString("album", ""),
        )
    }

    /* ---------------------------------------------------- iTunes */

    private fun itunes(query: String): List<Track> {
        val q = URLEncoder.encode(query, "UTF-8")
        val arr = fetchJson("https://itunes.apple.com/search?term=$q&media=music&limit=25")
            .optJSONArray("results") ?: JSONArray()
        val list = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val preview = r.optString("previewUrl", "")
            if (preview.isBlank()) continue
            list.add(
                Track(
                    id = "itunes-${r.optLong("trackId", i.toLong())}",
                    title = r.optString("trackName", "Unknown"),
                    artist = r.optString("artistName", "Unknown artist"),
                    artworkUri = r.optString("artworkUrl100", "")
                        .replace("100x100bb", "600x600bb").ifBlank { null },
                    mediaUri = preview,
                    durationSec = (r.optLong("trackTimeMillis") / 1000L).toInt(),
                    source = TrackSource.ONLINE,
                    downloadUri = preview,
                    album = r.optString("collectionName", ""),
                )
            )
        }
        return list
    }

    /* ---------------------------------------------------- Spotify */

    private var cachedToken: String? = null
    private var tokenExpiresAt = 0L

    private fun spotifyToken(context: Context): String? {
        val id = Settings.spotifyClientId(context)
        val secret = Settings.spotifyClientSecret(context)
        if (id.isBlank() || secret.isBlank()) return null
        cachedToken?.let { if (System.currentTimeMillis() < tokenExpiresAt) return it }
        return try {
            val conn = URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            val basic = android.util.Base64.encodeToString(
                "$id:$secret".toByteArray(), android.util.Base64.NO_WRAP
            )
            conn.setRequestProperty("Authorization", "Basic $basic")
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write("grant_type=client_credentials".toByteArray()) }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val token = JSONObject(text).getString("access_token")
            cachedToken = token
            tokenExpiresAt = System.currentTimeMillis() + 55 * 60 * 1000L
            token
        } catch (e: Exception) {
            null
        }
    }

    private fun spotify(context: Context, query: String): List<Track> {
        val token = spotifyToken(context)
            ?: throw IllegalStateException("Connect Spotify in Settings first")
        val q = URLEncoder.encode(query, "UTF-8")
        val json = fetchJson(
            "https://api.spotify.com/v1/search?q=$q&type=track&limit=25",
            mapOf("Authorization" to "Bearer $token")
        )
        val items = json.optJSONObject("tracks")?.optJSONArray("items") ?: JSONArray()
        val list = ArrayList<Track>()
        for (i in 0 until items.length()) {
            val t = items.getJSONObject(i)
            val id = t.optString("id")
            if (id.isBlank()) continue
            val artists = t.optJSONArray("artists")
            val artistName = if (artists != null && artists.length() > 0) {
                artists.getJSONObject(0).optString("name", "Unknown artist")
            } else "Unknown artist"
            val albumArt = t.optJSONObject("album")?.optJSONArray("images")
            val artwork = if (albumArt != null && albumArt.length() > 0) {
                albumArt.getJSONObject(0).optString("url", "").ifBlank { null }
            } else null
            val preview = t.optString("previewUrl", "").ifBlank { null }
            val web = t.optJSONObject("external_urls")?.optString("spotify", "")?.ifBlank { null }
            list.add(
                Track(
                    id = "spotify-$id",
                    title = t.optString("name", "Unknown"),
                    artist = artistName,
                    artworkUri = artwork,
                    mediaUri = preview ?: web ?: "",
                    durationSec = (t.optInt("duration_ms") / 1000),
                    source = TrackSource.ONLINE,
                    downloadUri = preview,
                    webUri = web,
                    album = t.optJSONObject("album")?.optString("name", "") ?: "",
                )
            )
        }
        return list.filter { it.mediaUri.isNotBlank() }
    }

    /* ---------------------------------------------------- YouTube */

    private suspend fun youtube(query: String): List<Track> = Youtube.search(query)

    /* ---------------------------------------------------- trending */

    /** All-time trending (Audius, keyless) — powers "Trending now". */
    suspend fun trendingAllTime(): List<Track> = withContext(Dispatchers.IO) {
        try {
            val host = audiusHost()
            val data = fetchJson("$host/v1/tracks/trending?app_name=Lyrically&time=allTime")
                .optJSONArray("data") ?: JSONArray()
            (0 until data.length()).take(12).map { audiusTrack(host, data.getJSONObject(it)) }
                .distinctBy { it.id }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** YouTube's most-popular music (needs API key) — merged into trending. */
    suspend fun trendingYouTube(context: Context): List<Track> = withContext(Dispatchers.IO) {
        if (Settings.youtubeApiKey(context).isBlank()) return@withContext emptyList()
        try {
            youtubeChart(context)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun youtubeChart(context: Context): List<Track> {
        val key = Settings.youtubeApiKey(context)
        val json = fetchJson(
            "https://www.googleapis.com/youtube/v3/videos?part=snippet" +
                "&chart=mostPopular&videoCategoryId=10&maxResults=12&regionCode=US&key=$key"
        )
        val items = json.optJSONArray("items") ?: JSONArray()
        val list = ArrayList<Track>()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val vid = it.optString("id", "")
            if (vid.isBlank()) continue
            val sn = it.optJSONObject("snippet") ?: continue
            val web = "https://www.youtube.com/watch?v=$vid"
            list.add(
                Track(
                    id = "yt-$vid",
                    title = sn.optString("title", "YouTube video"),
                    artist = sn.optString("channelTitle", "YouTube"),
                    artworkUri = sn.optJSONObject("thumbnails")?.optJSONObject("medium")
                        ?.optString("url", "")?.ifBlank { null },
                    mediaUri = web,
                    durationSec = 0,
                    source = TrackSource.ONLINE,
                    webUri = web,
                )
            )
        }
        return list
    }

    /**
     * Recommendations ("For you"): score the trending/catalog pool against the
     * artists and titles the user actually plays (history), with recency boost.
     */
    fun recommend(history: List<HistoryEntry>, candidates: List<Track>, limit: Int = 12): List<Track> {
        if (history.isEmpty()) return candidates.take(limit)
        val recent = history.take(30)
        val artistWeights = HashMap<String, Int>()
        val titleTokens = HashSet<String>()
        recent.forEachIndexed { idx, entry ->
            val w = 30 - idx
            val artist = entry.track.artist.lowercase()
            artistWeights[artist] = (artistWeights[artist] ?: 0) + w
            entry.track.title.lowercase().split(Regex("\\W+")).filter { it.length > 3 }
                .forEach { titleTokens.add(it) }
        }
        val played = recent.map { it.track.id }.toSet()
        return candidates
            .filter { it.id !in played }
            .map { t ->
                val artistScore = artistWeights[t.artist.lowercase()] ?: 0
                val tokenScore = t.title.lowercase().split(Regex("\\W+"))
                    .count { it in titleTokens } * 6
                t to (artistScore + tokenScore + (t.durationSec % 7))
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}

/**
 * Lyrics: bundled text first, then the enabled multi-provider engine, then
 * ElevenLabs transcription. Results are cached (session for found lyrics,
 * two minutes for "not found" so transient failures self-heal), and
 * concurrent requests for the same song share a single fetch — which also
 * prevents double transcription.
 */
object LyricsRepository {
    private class Entry(val result: LyricsResult, val at: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = HashMap<String, Entry>()
    private val inflight = HashMap<String, Deferred<LyricsResult>>()

    suspend fun forTrack(context: android.content.Context, track: Track): LyricsResult {
        val now = System.currentTimeMillis()
        val pick = LyricPicks.get(context, track.id)
        synchronized(cache) {
            cache[track.id]?.let { e ->
                // A cached result only counts while it matches the user's
                // per-song source pick (if there is one).
                val pickOk = pick.isBlank() || e.result.source == pick
                if (pickOk && (e.result.source != "—" || now - e.at < 120_000)) return e.result
            }
        }
        val deferred = synchronized(cache) {
            inflight[track.id] ?: scope.async {
                val result = try {
                    fetch(context, track)
                } finally {
                    synchronized(cache) { inflight.remove(track.id) }
                }
                synchronized(cache) {
                    if (cache.size > 32) cache.clear()
                    cache[track.id] = Entry(result, System.currentTimeMillis())
                }
                result
            }.also { inflight[track.id] = it }
        }
        return deferred.await()
    }

    private suspend fun fetch(context: android.content.Context, track: Track): LyricsResult =
        withContext(Dispatchers.IO) {
            runCatching {
                // The user's AI-corrected lyrics (Fix with AI) win outright.
                AiFixes.get(context, track.id)?.let { fixed ->
                    if (fixed.lines.isNotEmpty()) return@runCatching fixed
                }
                // The user's per-song source pick wins outright.
                val pick = LyricPicks.get(context, track.id)
                val providers = (if (pick.isNotBlank()) LyricsProviders.forName(context, track, pick) else null)
                    ?: LyricsProviders.forTrack(context, track)
                // AI search help (default on): when no provider had the song,
                // ask the AI for the lyric text before spending any credits on
                // audio transcription. Failures are recorded, never blocking.
                var aiError: String? = null
                val found = providers ?: run {
                    if (Settings.aiLyricsSearch(context) && Ai.available(context)) {
                        when (val r = Ai.findLyrics(context, track)) {
                            is Ai.Result.Ok -> {
                                val parsed = LyricsProviders.sanitize(LyricsParser.parse(r.value))
                                if (parsed.isEmpty()) {
                                    aiError = "AI-EMPTY: AI returned no usable lyrics"
                                    null
                                } else {
                                    LyricsResult("AI · " + Ai.label(context), parsed)
                                }
                            }
                            is Ai.Result.Err -> {
                                aiError = "${r.code}: ${r.message}"
                                null
                            }
                        }
                    } else {
                        null
                    }
                }
                val base = found ?: run {
                    // Last resort: transcribe with the user's own engine
                    // (ElevenLabs or Whisper) — word-timed lyrics the
                    // karaoke glow can follow.
                    val lines = Aligner.transcribeFresh(context, track)
                    if (!lines.isNullOrEmpty()) {
                        val engineName = when (Settings.alignEngine(context)) {
                            "whisper" -> "Whisper"
                            "elevenlabs" -> "ElevenLabs"
                            else ->
                                if (Settings.elevenLabsApiKey(context).isNotBlank()) "ElevenLabs"
                                else "Whisper"
                        }
                        LyricsResult(engineName, lines)
                    } else {
                        LyricsResult(
                            "—",
                            listOf(
                                LyricLine(
                                    Long.MAX_VALUE,
                                    "Lyrics not found for this song." +
                                        (aiError?.let { "\nAI help — $it" } ?: ""),
                                )
                            ),
                        )
                    }
                }
                // Plain lyrics can't follow the words — force-align their text
                // to the audio's word timings so the highlight lands on time.
                if (base.source != "—" && !base.timed) {
                    Aligner.maybeAlign(context, track, base) ?: base
                } else {
                    base
                }
            }.getOrElse {
                LyricsResult("—", listOf(LyricLine(Long.MAX_VALUE, "Lyrics not found for this song.")))
            }
        }

    /** Drop the cached result for a song (after AI corrections or picks change). */
    fun invalidate(trackId: String) {
        synchronized(cache) { cache.remove(trackId) }
    }
}
