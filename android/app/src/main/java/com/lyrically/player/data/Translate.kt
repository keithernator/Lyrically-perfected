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
 *
 * MyMemory quirks handled here (all verified against live responses):
 *  - `langpair` requires BOTH languages (no auto-detect); an empty source
 *    returns responseStatus 403 with the error text placed *inside*
 *    `responseData.translatedText` — the bug that leaked "INVALID LANGUAGE
 *    PAIR SPECIFIED…" into the lyrics panel in v0.4.0.
 *  - Identical source/target pairs are rejected ("PLEASE SELECT TWO DISTINCT
 *    LANGUAGES"), so same-language lines are skipped client-side.
 *  - The service answers HTTP 200 even for errors; `responseStatus` in the
 *    body is the real status and must be checked before trusting the text.
 */
object Translate {

    private const val BASE = "https://api.mymemory.translated.net/get"
    private const val CACHE_FILE = "lyrics-translation-cache-v2.json"
    private val lock = Any()

    /** Translate one line; null when unavailable (offline, rate limit, …). */
    suspend fun line(context: Context, text: String, targetLang: String): String? =
        withContext(Dispatchers.IO) {
            if (text.isBlank() || targetLang.isBlank()) return@withContext null
            val target = normalizeLang(targetLang)
            val source = detectSourceLang(text)
            if (source == baseLang(target)) return@withContext null
            val key = sha("$target|$text")
            cached(context, key)?.let { return@withContext it }
            runCatching {
                val q = URLEncoder.encode(text.take(450), "UTF-8")
                val body = httpGet("$BASE?q=$q&langpair=$source|$target", timeoutMs = 8_000)
                    ?: return@withContext null
                val o = JSONObject(body)
                if (o.optInt("responseStatus", 0) != 200) return@withContext null
                if (o.optBoolean("quotaFinished", false)) return@withContext null
                val translated = o.optJSONObject("responseData")
                    ?.optString("translatedText", "")
                    ?.trim()
                    ?.ifBlank { null }
                    ?: return@withContext null
                if (!looksLikeTranslation(translated)) return@withContext null
                if (translated.equals(text, ignoreCase = true)) return@withContext null
                store(context, key, translated)
                translated
            }.getOrNull()
        }

    /** Gentle pacing for batch translation loops. */
    suspend fun breathe() = delay(150)

    /* ------------------------------------------------- language handling */

    /** MyMemory wants 2-letter ISO or RFC3066 (e.g. zh-CN). */
    private fun normalizeLang(code: String): String = when (code.trim().lowercase()) {
        "fil" -> "tl"          // Filipino → ISO 639-1 Tagalog
        "zh" -> "zh-CN"
        else -> code.trim().lowercase()
    }

    private fun baseLang(code: String): String = code.substringBefore('-').lowercase()

    /**
     * Cheap source-language detection from the writing system. Catches the
     * big non-Latin cases (K-pop / J-pop / C-pop lyrics) exactly and defaults
     * Latin-script text to "en".
     */
    internal fun detectSourceLang(text: String): String {
        for (ch in text) {
            when {
                ch in '\u3040'..'\u30ff' -> return "ja"   // Hiragana / Katakana
                ch in '\uac00'..'\ud7af' -> return "ko"   // Hangul
                ch in '\u4e00'..'\u9fff' -> return "zh"   // Han
                ch in '\u0400'..'\u04ff' -> return "ru"   // Cyrillic
                ch in '\u0600'..'\u06ff' -> return "ar"   // Arabic
                ch in '\u0900'..'\u097f' -> return "hi"   // Devanagari
                ch in '\u0e00'..'\u0e7f' -> return "th"   // Thai
                ch in '\u0370'..'\u03ff' -> return "el"   // Greek
                ch in '\u0590'..'\u05ff' -> return "he"   // Hebrew
            }
        }
        return "en"
    }

    /** Never let a provider error/warning string pass for a translation. */
    private fun looksLikeTranslation(s: String): Boolean {
        val u = s.uppercase()
        val bad = listOf(
            "INVALID LANGUAGE", "QUERY LENGTH LIMIT", "MYMEMORY", "QUOTA",
            "PLEASE SELECT", "SPECIFIED", "HTTP ERROR", "UPGRADE KEY",
            "DAILY LIMIT", "TRANSLATION FROM", "LANGPAIR",
        )
        return s.length <= 4_000 && bad.none { u.contains(it) }
    }

    /* ------------------------------------------------------------- cache */

    private fun file(context: Context): File = File(context.filesDir, CACHE_FILE)

    private fun cached(context: Context, key: String): String? = synchronized(lock) {
        runCatching {
            val f = file(context)
            if (!f.exists()) return null
            val v = JSONObject(f.readText()).optString(key, "").ifBlank { null } ?: return null
            // validate cached values too (defends old poisoned caches)
            if (!looksLikeTranslation(v)) null else v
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
                    val v = o.optString(k)
                    if (v.isNotBlank()) fresh.put(k, v)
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
