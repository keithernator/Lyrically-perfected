package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Multi-source lyrics engine. Each provider is a best-effort query against a
 * public lyrics API; the engine runs the enabled ones in parallel and returns
 * the first good result (provider order = display order).
 */
object LyricsProviders {

    data class Provider(val name: String, val query: suspend (Track) -> String?)

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    /** Peel JSON wrappers like {"lyrics": "..."} / {"data":{"lyrics": ...}}. */
    private fun unwrapJsonText(raw: String): String? {
        var current: Any? = try {
            JSONObject(raw)
        } catch (e: Exception) {
            try {
                JSONArray(raw)
            } catch (e2: Exception) {
                return null
            }
        }
        repeat(3) {
            when (current) {
                is JSONObject -> {
                    val o = current as JSONObject
                    for (key in listOf("lyrics", "text", "content", "lrc", "ttml", "syncedLyrics", "plainLyrics")) {
                        val v = o.optString(key, "")
                        if (v.isNotBlank()) return v
                    }
                    current = o.optJSONObject("data") ?: o.optJSONObject("result") ?: o.optJSONObject("lyrics")
                    if (current == null) return null
                }
                is JSONArray -> {
                    val a = current as JSONArray
                    if (a.length() == 0) return null
                    current = a.optJSONObject(0) ?: return null
                }
                is String -> return current as String
                else -> return null
            }
        }
        return null
    }

    /** JSON -> display text: any nested "string"/"text"/"line" word fields. */
    private fun wordSoup(raw: String): String? {
        fun walk(node: Any?, acc: MutableList<String>) {
            when (node) {
                is JSONObject -> {
                    val s = node.optString("string", "").ifBlank { node.optString("text", "") }
                        .ifBlank { node.optString("line", "") }
                    if (s.isNotBlank()) acc += s
                    else for (k in node.keys()) walk(node.opt(k), acc)
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), acc)
            }
        }
        val root: Any = try {
            JSONObject(raw)
        } catch (e: Exception) {
            try {
                JSONArray(raw)
            } catch (e2: Exception) {
                return null
            }
        }
        // Prefer per-line grouping when present.
        val lines = ArrayList<String>()
        fun walkLines(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val words = node.optJSONArray("words")
                    if (words != null) {
                        val sb = StringBuilder()
                        for (i in 0 until words.length()) {
                            val w = words.optJSONObject(i) ?: continue
                            val s = w.optString("string", "").ifBlank { w.optString("text", "") }
                            if (s.isNotBlank()) {
                                if (sb.isNotEmpty()) sb.append(' ')
                                sb.append(s)
                            }
                        }
                        if (sb.isNotEmpty()) lines += sb.toString()
                    } else {
                        for (k in node.keys()) walkLines(node.opt(k))
                    }
                }
                is JSONArray -> for (i in 0 until node.length()) walkLines(node.opt(i))
            }
        }
        walkLines(root)
        if (lines.isNotEmpty()) return lines.joinToString("\n")
        val flat = ArrayList<String>()
        walk(root, flat)
        return if (flat.isEmpty()) null else flat.joinToString("\n")
    }

    private fun finish(text: String?): String? {
        if (text == null) return null
        val t = if (text.contains(Regex("\\[\\d{1,2}:\\d{2}"))) lrcToPlain(text) else text
        val cleaned = if (t.contains(Regex("<(p|ttml|tt|body|div)"))) ttmlToPlain(t) else t
        return cleaned.trim().ifBlank { null }?.take(40_000)
    }

    /* ------------------------------------------------ providers */

    /** boidu.dev aggregator: raw TTML or JSON {lyrics, score}. */
    private fun boidu(path: String) = Provider(if (path == "qq/getLyrics") "BetterLyrics Portato" else "BetterLyrics") { t ->
        val url = "https://lyrics-api.boidu.dev/$path?s=${enc(t.title)}&a=${enc(t.artist)}" +
            (if (t.durationSec > 0) "&d=${t.durationSec}" else "")
        val body = httpGet(url) ?: return@Provider null
        val text = unwrapJsonText(body) ?: body
        finish(text)
    }

    private val youLyPlus = Provider("YouLyPlus") { t ->
        val mirrors = listOf(
            "https://lyricsplus.binimum.org/",
            "https://lyricsplus.prjktla.my.id/",
            "https://lyricsplus.prjktla.workers.dev/",
            "https://lyricsplus.atomix.one/",
            "https://lyricsplus-seven.vercel.app/",
        )
        for (base in mirrors) {
            val q = "title=${enc(t.title)}&artist=${enc(t.artist)}" +
                (if (t.durationSec > 0) "&duration=${t.durationSec}" else "")
            val lrc = httpGet("${base}v2/lyrics/get?$q")?.let { b -> unwrapJsonText(b) ?: b }
            finish(lrc)?.let { return@Provider it }
            val ttml = httpGet("${base}v1/ttml/get?$q")?.let { b -> unwrapJsonText(b) ?: b }
            finish(ttml)?.let { return@Provider it }
        }
        null
    }

    private val binimum = Provider("Binimum") { t ->
        val q = "track=${enc(t.title)}&artist=${enc(t.artist)}" +
            (if (t.durationSec > 0) "&duration=${t.durationSec}" else "")
        val body = httpGet("https://lyrics-api.binimum.org/?$q") ?: return@Provider null
        val obj = JSONObject(body)
        val results = obj.optJSONArray("results") ?: return@Provider null
        for (i in 0 until results.length()) {
            val url = results.optJSONObject(i)?.optString("lyricsUrl", "") ?: continue
            if (url.isBlank()) continue
            val ttml = httpGet(url) ?: continue
            finish(ttml)?.let { return@Provider it }
        }
        null
    }

    private val lrcRed = Provider("lrc.red") { t ->
        val body = httpGet("https://lrc.red/search.json?q=${enc(t.title + " " + t.artist)}")
            ?: return@Provider null
        val isrc = Regex("\"isrc\"\\s*:\\s*\"([A-Z0-9]{12})\"").find(body)?.groupValues?.get(1)
        if (isrc != null) {
            val lrc = httpGet("https://lrc.red/s/$isrc.lrc")
            finish(lrc)?.let { return@Provider it }
        }
        // Some responses embed the lyric text directly.
        finish(unwrapJsonText(body))
    }

    private val lrcLib = Provider("LrcLib") { t ->
        val exact = httpGet(
            "https://lrclib.net/api/get?track_name=${enc(t.title)}&artist_name=${enc(t.artist)}" +
                (if (t.durationSec > 0) "&duration=${t.durationSec}" else "")
        )
        if (exact != null) {
            val o = JSONObject(exact)
            val synced = o.optString("syncedLyrics", "")
            val plain = o.optString("plainLyrics", "")
            val text = if (synced.isNotBlank()) synced else plain
            if (text.isNotBlank()) return@Provider finish(text)
        }
        val q = httpGet("https://lrclib.net/api/search?q=${enc(t.title + " " + t.artist)}")
            ?: return@Provider null
        val arr = JSONArray(q)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val synced = o.optString("syncedLyrics", "")
            val plain = o.optString("plainLyrics", "")
            val text = if (synced.isNotBlank()) synced else plain
            if (text.isNotBlank()) return@Provider finish(text)
        }
        null
    }

    private val kuGou = Provider("KuGou") { t ->
        // 1) find the song  2) find its lyric candidate  3) download (base64 LRC)
        val songs = httpGet(
            "https://mobileservice.kugou.com/api/v3/search/song?version=9108&plat=0" +
                "&pagesize=30&showtype=0&keyword=${enc(t.title + " - " + t.artist)}"
        )?.let { JSONObject(it).optJSONObject("data")?.optJSONArray("info") }
        if (songs != null) {
            for (i in 0 until songs.length()) {
                val song = songs.optJSONObject(i) ?: continue
                val hash = song.optString("hash", "")
                if (hash.isBlank()) continue
                val dur = song.optInt("duration", 0)
                if (t.durationSec > 0 && dur > 0 && kotlin.math.abs(dur - t.durationSec) > 20) continue
                val cand = httpGet("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&hash=$hash")
                    ?.let { JSONObject(it).optJSONArray("candidates") }
                    ?.optJSONObject(0)
                if (cand != null) {
                    val id = cand.optLong("id", 0)
                    val key = cand.optString("accesskey", "")
                    val dl = httpGet(
                        "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1&id=$id&accesskey=$key"
                    )
                    val content = dl?.let { JSONObject(it).optString("content", "") }
                    if (!content.isNullOrBlank()) {
                        val decoded = String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), Charsets.UTF_8)
                        finish(decoded)?.let { return@Provider it }
                    }
                }
            }
        }
        val byKeyword = httpGet(
            "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&duration=${t.durationSec * 1000}" +
                "&keyword=${enc(t.title + " - " + t.artist)}"
        )?.let { JSONObject(it).optJSONArray("candidates") }?.optJSONObject(0)
        if (byKeyword != null) {
            val dl = httpGet(
                "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1" +
                    "&id=${byKeyword.optLong("id", 0)}&accesskey=${byKeyword.optString("accesskey", "")}"
            )
            val content = dl?.let { JSONObject(it).optString("content", "") }
            if (!content.isNullOrBlank()) {
                val decoded = String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), Charsets.UTF_8)
                finish(decoded)?.let { return@Provider it }
            }
        }
        null
    }

    private val megalobiz = Provider("Megalobiz") { t ->
        val html = httpGet("https://www.megalobiz.com/search/all?qry=${enc(t.artist + " " + t.title)}")
            ?: return@Provider null
        val links = Regex("href=\"([^\"]*-lyrics[^\"]*)\"").findAll(html).map { it.groupValues[1] }.toList()
        val page = links.firstOrNull { it.contains(Regex("lyrics/(.+)-", RegexOption.IGNORE_CASE)) } ?: links.firstOrNull()
        if (page == null) return@Provider null
        val url = if (page.startsWith("http")) page else "https://www.megalobiz.com$page"
        val lyricHtml = httpGet(url) ?: return@Provider null
        val span = Regex("id=\"lrc_[^\"]*_lyrics\"[^>]*>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
            .find(lyricHtml)?.groupValues?.get(1) ?: return@Provider null
        finish(decodeEntities(span.replace(Regex("<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), "")))
    }

    private val simpMusic = Provider("SimpMusic") { t ->
        val videoId = if (t.id.startsWith("yt-")) t.id.removePrefix("yt-") else t.id
        if (videoId.length !in 6..15) return@Provider null
        val body = httpGet("https://api-lyrics.simpmusic.org/v1/$videoId") ?: return@Provider null
        finish(wordSoup(body))
    }

    private val youtubeCaptions = Provider("YouTube captions") { t ->
        if (t.source != TrackSource.YOUTUBE && t.webUri == null) return@Provider null
        Youtube.captions(t)
    }

    /** Display order (matches the reference "Enabled providers" list). */
    val ALL: List<Provider> = listOf(
        boidu("getLyrics"),
        boidu("qq/getLyrics"),
        youLyPlus,
        binimum,
        lrcRed,
        lrcLib,
        kuGou,
        megalobiz,
        simpMusic,
        youtubeCaptions,
    )

    val NAMES: List<String> = ALL.map { it.name }

    fun enabledNames(context: Context): Set<String> {
        val raw = Settings.lyricsProviders(context)
        return if (raw.isBlank()) NAMES.toSet()
        else raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setEnabledNames(context: Context, names: Set<String>) =
        Settings.setLyricsProviders(context, names.joinToString(","))

    /**
     * Query every enabled provider in parallel (with a per-provider timeout) and
     * return the first result in provider order. Bundled lyrics always win.
     */
    suspend fun forTrack(context: Context, track: Track): String? = withContext(Dispatchers.IO) {
        track.lyrics?.let { return@withContext it }
        val enabled = enabledNames(context)
        val results = coroutineScope {
            ALL.filter { it.name in enabled }.map { p ->
                async {
                    p.name to withTimeoutOrNull(10_000) {
                        runCatching { p.query(track) }.getOrNull()
                    }
                }
            }.awaitAll()
        }
        results.firstOrNull { !it.second.isNullOrBlank() }?.second?.trim()
    }
}
