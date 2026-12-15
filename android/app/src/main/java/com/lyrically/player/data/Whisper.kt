package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * OpenAI-compatible Whisper transcription (word timestamps) — the second
 * forced-alignment engine. With the user's own key (Settings → Integrations),
 * a track's audio becomes word timings; [Aligner] then transfers those timings
 * onto the source's plain lyrics so the karaoke glow follows the words.
 *
 * Audio goes only to the configured endpoint (api.openai.com by default;
 * Groq and other OpenAI-compatible hosts work too), using the user's own key
 * and their own credits.
 */
object Whisper {

    private const val MODEL = "whisper-1"

    private fun base(context: Context): String =
        Settings.openAiBaseUrl(context)
            .ifBlank { "https://api.openai.com/v1" }
            .trimEnd('/')

    /**
     * Word timings for the track's audio, or null when there is no key, no
     * reachable audio, or the transcription failed.
     */
    suspend fun wordsFor(context: Context, track: Track): List<WordTime>? =
        withContext(Dispatchers.IO) {
            val key = Settings.openAiApiKey(context)
            if (key.isBlank()) return@withContext null
            runCatching {
                var t = track
                if (t.mediaUri.isBlank() && t.downloadUri.isNullOrBlank() &&
                    t.source == TrackSource.YOUTUBE
                ) {
                    t = Youtube.resolve(t)
                }
                val audio = AudioSrcs.load(context, t) ?: return@runCatching null
                try {
                    parseWords(post(key, base(context), audio.file, audio.name))
                } finally {
                    if (audio.temp) audio.file.delete()
                }
            }.getOrNull()
        }

    /**
     * Word timings from a verbose_json transcription. Accepts both shapes:
     * a top-level `words` array, or words nested inside `segments`.
     */
    private fun parseWords(text: String): List<WordTime>? {
        if (text.isBlank()) return null
        val root = JSONObject(text)
        val ws = ArrayList<WordTime>()

        fun add(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val w = o.optString("word", o.optString("text")).trim()
                if (w.isEmpty()) continue
                val start = o.optDouble("start", -1.0)
                if (start < 0) continue
                val end = o.optDouble("end", start + 0.25)
                ws.add(WordTime(w, (start * 1000).toLong(), (end * 1000).toLong()))
            }
        }

        add(root.optJSONArray("words"))
        if (ws.isEmpty()) {
            val segs = root.optJSONArray("segments")
            if (segs != null) {
                for (i in 0 until segs.length()) {
                    add(segs.optJSONObject(i)?.optJSONArray("words"))
                }
            }
        }
        return if (ws.isEmpty()) null else ws
    }

    /** Multipart POST to an OpenAI-compatible /audio/transcriptions endpoint. */
    private fun post(key: String, base: String, file: File, fileName: String): String {
        val conn = URL("$base/audio/transcriptions").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 30000
            conn.readTimeout = 300000 // full-song transcription can take a while
            conn.setRequestProperty("Authorization", "Bearer $key")
            val boundary = "LyricallyBoundary" + System.nanoTime()
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.writeBytes(value)
                    out.writeBytes("\r\n")
                }
                field("model", MODEL)
                field("response_format", "verbose_json")
                field("timestamp_granularities[]", "word")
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
}
