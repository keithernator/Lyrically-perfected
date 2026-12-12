package com.lyrically.player.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * ElevenLabs speech-to-text (Scribe) transcription. When the user stores
 * their own ElevenLabs API key (Settings → Transcription), a track's audio
 * can be transcribed into word-timed lyric lines — which the karaoke glow
 * then sings along to, word for word.
 *
 * Audio goes only to api.elevenlabs.io, using the user's own key and their
 * own ElevenLabs credits. Transcription costs credits/minutes on their
 * account and may also implicate the same copyright considerations as
 * streaming the audio in the first place.
 */
object ElevenLabs {

    private const val MODEL = "scribe_v1"

    /** True when the user has stored their own API key. */
    fun available(context: Context): Boolean =
        Settings.elevenLabsApiKey(context).isNotBlank()

    /**
     * Transcribe a track's audio into timed lyric lines. Returns null when
     * there is no key, no reachable audio, or the transcription failed.
     */
    suspend fun transcribe(context: Context, track: Track): List<LyricLine>? =
        withContext(Dispatchers.IO) {
            val key = Settings.elevenLabsApiKey(context)
            if (key.isBlank()) return@withContext null
            runCatching {
                var t = track
                if (t.mediaUri.isBlank() && t.downloadUri.isNullOrBlank() &&
                    t.source == TrackSource.YOUTUBE
                ) {
                    t = Youtube.resolve(t)
                }
                val audio = loadAudio(context, t) ?: return@runCatching null
                try {
                    val body = post(key, audio.file, audio.name)
                    parseWords(body)
                } finally {
                    if (audio.temp) audio.file.delete()
                }
            }.getOrNull()
        }

    private class AudioSrc(val file: File, val name: String, val temp: Boolean)

    private fun extOf(name: String): String {
        val e = name.substringAfterLast('.', "").lowercase()
        return if (e in setOf("mp3", "m4a", "wav", "ogg", "webm", "mp4", "mpeg", "mpga", "aac", "flac")) {
            e
        } else {
            "mp3"
        }
    }

    /** Find the track's audio as a file: asset, saved offline, or stream URL. */
    private fun loadAudio(context: Context, track: Track): AudioSrc? {
        val uri = track.mediaUri.ifBlank { track.downloadUri ?: "" }
        if (uri.startsWith("asset:///")) {
            val path = uri.removePrefix("asset:///")
            val tmp = File.createTempFile("lyrically-stt-", "." + extOf(path), context.cacheDir)
            return try {
                context.assets.open(path).use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                }
                AudioSrc(tmp, "audio." + extOf(path), temp = true)
            } catch (e: Exception) {
                tmp.delete()
                null
            }
        }
        if (uri.startsWith("file://")) {
            val f = File(Uri.parse(uri).path ?: return null)
            return if (f.exists()) AudioSrc(f, "audio." + extOf(f.name), temp = false) else null
        }
        if (uri.startsWith("http")) {
            val tmp = File.createTempFile("lyrically-stt-", "." + extOf(uri), context.cacheDir)
            return try {
                val conn = URL(uri).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000
                conn.readTimeout = 60000
                try {
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { input.copyTo(it) }
                    }
                } finally {
                    conn.disconnect()
                }
                if (tmp.length() > 80L * 1024 * 1024) {
                    tmp.delete()
                    null
                } else {
                    AudioSrc(tmp, "audio." + extOf(uri.substringBefore('?')), temp = true)
                }
            } catch (e: Exception) {
                tmp.delete()
                null
            }
        }
        return null
    }

    /** Multipart POST to the ElevenLabs speech-to-text endpoint. */
    private fun post(key: String, file: File, fileName: String): String {
        val conn = URL("https://api.elevenlabs.io/v1/speech-to-text")
            .openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 30000
            conn.readTimeout = 300000 // full-song transcription can take a while
            conn.setRequestProperty("xi-api-key", key)
            val boundary = "LyricallyBoundary" + System.nanoTime()
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.writeBytes(value)
                    out.writeBytes("\r\n")
                }
                field("model_id", MODEL)
                field("tag_audio_events", "false")
                field("timestamps_granularity", "word")
                out.writeBytes("--$boundary\r\n")
                out.writeBytes(
                    "Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n"
                )
                out.writeBytes("Content-Type: application/octet-stream\r\n\r\n")
                file.inputStream().use { it.copyTo(out) }
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            if (conn.responseCode !in 200..299) return ""
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Turn the transcript's per-word timings into lyric lines: words are
     * grouped on long pauses or natural length so the karaoke glow can fill
     * them word by word. Audio events ([music], laughter…) are skipped.
     */
    private fun parseWords(text: String): List<LyricLine>? {
        if (text.isBlank()) return null
        val root = JSONObject(text)
        val arr = root.optJSONArray("words")
        val ws = ArrayList<Pair<String, Long>>() // word → start ms
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("type", "word") != "word") continue
                val w = o.optString("text").trim()
                if (w.isEmpty()) continue
                val start = o.optDouble("start", -1.0)
                if (start < 0) continue
                ws.add(w to (start * 1000).toLong())
            }
        }
        if (ws.size < 3) {
            // No usable word timings: keep the plain text as one untimed line.
            val plain = root.optString("text").trim()
            return if (plain.length > 2) {
                listOf(LyricLine(Long.MAX_VALUE, plain))
            } else {
                null
            }
        }
        val lines = ArrayList<LyricLine>()
        var i = 0
        while (i < ws.size) {
            var j = i + 1
            var chars = ws[i].first.length
            while (j < ws.size) {
                val gap = ws[j].second - ws[j - 1].second
                val wlen = ws[j].first.length + 1
                if (gap > 900 || j - i >= 8 || chars + wlen > 44) break
                chars += wlen
                j++
            }
            val chunk = ws.subList(i, j)
            lines.add(
                LyricLine(
                    timeMs = chunk.first().second,
                    text = chunk.joinToString(" ") { it.first },
                    wordStarts = chunk.map { it.second },
                )
            )
            i = j
        }
        return if (lines.isEmpty()) null else lines
    }
}
