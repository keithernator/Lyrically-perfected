package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Line-by-line translation via the free MyMemory API (no key), with an
 * on-disk cache so every line is only ever translated once. Used to show the
 * original lyric with the translation underneath it.
 */
object Translate {

    private const val BASE = "https://api.mymemory.translated.net/get"
    private const val CACHE_FILE = "lyrics-translation-cache.json"
    private val lock = Any()

    /** Translate one line; null when unavailable (offline, rate limit, …). */
    suspend fun line(context: Context, text: String, targetLang: String): String? =
        withContext(Dispatchers.IO) {
            if (text.isBlank() || targetLang.isBlank()) return@withContext null
            val key = sha("$targetLang|$text")
            cached(context, key)?.let { return@withContext it }
            runCatching {
                val q = URLEncoder.encode(text.take(450), "UTF-8")
                val body = httpGet("$BASE?q=$q&langpair=|$targetLang", timeoutMs = 8_000)
                    ?: return@withContext null
                val translated = JSONObject(body)
                    .optJSONObject("responseData")
                    ?.optString("translatedText", "")
                    ?.trim()
                    ?.ifBlank { null }
                    ?: return@withContext null
                if (translated.equals(text, ignoreCase = true)) return@withContext null
                store(context, key, translated)
                translated
            }.getOrNull()
        }

    /** Gentle pacing for batch translation loops. */
    suspend fun breathe() = delay(150)

    private fun file(context: Context): File = File(context.filesDir, CACHE_FILE)

    private fun cached(context: Context, key: String): String? = synchronized(lock) {
        runCatching {
            val f = file(context)
            if (!f.exists()) return null
            JSONObject(f.readText()).optString(key, "").ifBlank { null }
        }.getOrNull()
    }

    private fun store(context: Context, key: String, value: String) = synchronized(lock) {
        runCatching {
            val f = file(context)
            val o = if (f.exists()) JSONObject(f.readText()) else JSONObject()
            if (o.length() > 4000) {
                val fresh = JSONObject()
                val keys = o.keys()
                var i = 0
                while (keys.hasNext() && i < 2000) {
                    val k = keys.next()
                    fresh.put(k, o.optString(k))
                    i++
                }
                fresh.put(key, value)
                f.writeText(fresh.toString())
            } else {
                o.put(key, value)
                f.writeText(o.toString())
            }
        }
        Unit
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
