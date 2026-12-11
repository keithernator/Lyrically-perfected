package com.lyrically.player.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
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
            96, TrackSource.BUNDLED
        ),
        Track(
            "b2", "Paper Planets", "Mira Vale",
            "asset:///covers/cover-2.jpg", "asset:///audio/paper-planets.mp3",
            115, TrackSource.BUNDLED
        ),
        Track(
            "b3", "Cassette Sunrise", "The Sundials",
            "asset:///covers/cover-3.jpg", "asset:///audio/cassette-sunrise.mp3",
            86, TrackSource.BUNDLED
        ),
        Track(
            "b4", "Rain on Glass", "Ivy Monroe",
            "asset:///covers/cover-4.jpg", "asset:///audio/rain-on-glass.mp3",
            109, TrackSource.BUNDLED
        ),
        Track(
            "b5", "Analog Dreams", "Vector Coast",
            "asset:///covers/cover-5.jpg", "asset:///audio/analog-dreams.mp3",
            79, TrackSource.BUNDLED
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
                Track(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    artist = o.getString("artist"),
                    artworkUri = if (o.isNull("artwork")) null else o.optString("artwork").ifBlank { null },
                    mediaUri = Uri.fromFile(file).toString(),
                    durationSec = o.optInt("duration", 0),
                    source = TrackSource.OFFLINE,
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, track: Track, fileName: String) {
        try {
            val existing = try {
                JSONArray(indexFile(context).takeIf { it.exists() }?.readText() ?: "[]")
            } catch (e: Exception) {
                JSONArray()
            }
            // Replace any previous entry with the same id.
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
            })
            indexFile(context).writeText(kept.toString())
        } catch (e: Exception) {
            // index corruption is non-fatal
        }
    }
}

/** Downloads a streamed song into app storage so it works offline. */
object Downloader {
    suspend fun download(context: Context, track: Track): Boolean = withContext(Dispatchers.IO) {
        val source = track.downloadUri ?: return@withContext false
        return@withContext try {
            val dest = File(OfflineStore.dir(context), track.id + ".audio")
            val tmp = File(OfflineStore.dir(context), track.id + ".tmp")
            val conn = URL(source).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            try {
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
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
            if (dest.exists()) dest.delete()
            val ok = tmp.renameTo(dest)
            if (ok) OfflineStore.add(context, track, dest.name)
            ok
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * Online music search.
 *
 * - AUDIUS: full-length tracks from independent artists (free streaming API).
 * - ITUNES: Apple's search API with 30-second official previews.
 * Direct YouTube downloading is intentionally not implemented — it violates
 * YouTube's Terms of Service; the app offers "open on YouTube" instead.
 */
object SearchRepository {
    enum class Backend(val label: String) {
        AUDIUS("Audius · full songs"),
        ITUNES("iTunes · previews"),
        YOUTUBE("YouTube · opens app"),
    }

    suspend fun search(query: String, backend: Backend): List<Track> = withContext(Dispatchers.IO) {
        when (backend) {
            Backend.AUDIUS -> audius(query)
            Backend.ITUNES -> itunes(query)
            Backend.YOUTUBE -> emptyList()
        }
    }

    private fun fetchJson(urlStr: String): JSONObject {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        try {
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun audiusHost(): String =
        fetchJson("https://api.audius.co").getJSONArray("data").getString(0)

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
            val user = t.optJSONObject("user")
            val art = t.optJSONObject("artwork")
            val stream = "$host/v1/tracks/$id/stream?app_name=Lyrically"
            list.add(
                Track(
                    id = "audius-$id",
                    title = t.optString("title", "Unknown"),
                    artist = user?.optString("name")?.ifBlank { null } ?: "Audius artist",
                    artworkUri = art?.optString("480x480")?.ifBlank { null }
                        ?: art?.optString("150x150")?.ifBlank { null },
                    mediaUri = stream,
                    durationSec = t.optInt("duration", 0),
                    source = TrackSource.ONLINE,
                    downloadUri = stream,
                )
            )
        }
        return list
    }

    private fun itunes(query: String): List<Track> {
        val q = URLEncoder.encode(query, "UTF-8")
        val arr = fetchJson("https://itunes.apple.com/search?term=$q&media=music&limit=25")
            .optJSONArray("results") ?: JSONArray()
        val list = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val preview = r.optString("previewUrl")
            if (preview.isBlank()) continue
            list.add(
                Track(
                    id = "itunes-${r.optLong("trackId", i.toLong())}",
                    title = r.optString("trackName", "Unknown"),
                    artist = r.optString("artistName", "Unknown artist"),
                    artworkUri = r.optString("artworkUrl100")
                        .replace("100x100bb", "600x600bb").ifBlank { null },
                    mediaUri = preview,
                    durationSec = (r.optLong("trackTimeMillis") / 1000L).toInt(),
                    source = TrackSource.ONLINE,
                    downloadUri = preview,
                )
            )
        }
        return list
    }
}
