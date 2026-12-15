package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** One transcribed word with its times in ms — the fuel for forced alignment. */
data class WordTime(val text: String, val startMs: Long, val endMs: Long)

/** One display line of lyrics. [sub] is an optional translation/romanization. */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val sub: String? = null,
    /** Per-word start times in ms (when the source provides them) — powers the karaoke fill. */
    val wordStarts: List<Long>? = null,
)

/** Parsed lyrics from one provider. */
data class LyricsResult(
    val source: String,
    val lines: List<LyricLine>,
) {
    val timed: Boolean get() = lines.any { it.timeMs != Long.MAX_VALUE }

    fun plain(): String = lines.joinToString("\n") { line ->
        line.text + (line.sub?.let { "\n$it" } ?: "")
    }
}

/** Parses LRC, TTML and plain lyric text into structured lines. */
object LyricsParser {

    private val lrcTag = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val metaTag = Regex("\\[(ti|ar|al|by|re|ve|length|offset|tool|la):", RegexOption.IGNORE_CASE)
    private val beginAttr = Regex("begin=\"([^\";]+)\"")
    private val ttmlTime = Regex("^(?:(\\d+):(\\d{2}):(\\d{2})[.,](\\d{1,3})|(\\d+):(\\d{2})[.,](\\d{1,3})|(\\d+(?:\\.\\d+)?)(s|ms))$")

    fun parse(raw: String): List<LyricLine> = parseInner(raw, 0)

    private fun parseInner(raw: String, depth: Int): List<LyricLine> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        if (depth < 3 && (text.startsWith("[") || text.startsWith("{"))) {
            val json = parseJson(text, depth)
            if (json.isNotEmpty()) return json
        }
        if (lrcTag.containsMatchIn(text)) return parseLrc(text)
        if (text.contains("<p", ignoreCase = true) || text.contains("<tt", ignoreCase = true) ||
            text.contains("begin=", ignoreCase = true)
        ) {
            val ttml = parseTtml(text)
            if (ttml.isNotEmpty()) return ttml
        }
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(Long.MAX_VALUE, it) }
    }

    /* ------------------------------------------- JSON line payloads */

    private val timeKeys = listOf("time", "startTime", "start", "startMs", "begin", "t", "start_time")
    private val textKeys = listOf("text", "string", "word", "lyric", "line", "content", "sentence")
    private val subKeys = listOf("translation", "roman", "romanization", "transliteration", "sub")
    private val jsonContainers = listOf("lines", "lyrics", "data", "result", "syncedLines", "subs", "sentences", "verses")

    /**
     * Line-based JSON lyric payloads, e.g. YouLyPlus `{"data":[{"time":7506,
     * "duration":6907,"text":"…"}]}` or SimpMusic word arrays
     * `{"words":[{"string":"I ","startTime":2210}]}`. v0.4.0 rendered these
     * raw; now they become proper timed lines.
     */
    private fun parseJson(raw: String, depth: Int): List<LyricLine> {
        val root: Any = try {
            if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONObject(raw)
        } catch (e: Exception) {
            return emptyList()
        }

        // A wrapper object whose lyrics are one big string (LRC/TTML/plain)?
        if (root is JSONObject && depth < 2) {
            for (k in listOf("syncedLyrics", "plainLyrics", "lyrics", "lrc", "ttml", "text", "content")) {
                val v = root.optString(k, "")
                if (v.isNotBlank() && (v.contains('\n') || lrcTag.containsMatchIn(v) || v.contains("<p", true))) {
                    return parseInner(v, depth + 1)
                }
            }
        }

        val entries = ArrayList<Any>()
        collectJsonEntries(root, entries, depth)
        if (entries.isEmpty()) return emptyList()

        // first pass: gather raw (time, text, sub, wordStarts) — time unit decided per payload
        class R(val time: Long?, val text: String, val sub: String?, val words: List<Long>?)
        val rows = ArrayList<R>()
        for (e in entries) {
            when (e) {
                is String -> if (e.isNotBlank()) rows += R(null, e.trim(), null, null)
                is JSONObject -> {
                    val words = e.optJSONArray("words")
                    if (words != null && words.length() > 0) {
                        val sb = StringBuilder()
                        val starts = ArrayList<Long>()
                        for (i in 0 until words.length()) {
                            val w = words.optJSONObject(i) ?: continue
                            val s = w.optString("string", "").ifBlank { w.optString("text", "") }
                            val t = jsonTime(w)
                            if (s.isNotBlank()) {
                                if (sb.isNotEmpty() && !sb.endsWith(' ') && !s.startsWith(' ')) sb.append(' ')
                                sb.append(s)
                                starts += t ?: -1L
                            }
                        }
                        val s = sb.toString().trim()
                        if (s.isNotEmpty()) {
                            val clean = starts.map { it }.takeIf { l -> l.all { it >= 0 } && l.size > 1 }
                            rows += R(starts.firstOrNull { it >= 0 }, s, null, clean)
                        }
                    } else {
                        var s = ""
                        for (k in textKeys) {
                            val v = e.optString(k, "")
                            if (v.isNotBlank()) {
                                s = v.trim()
                                break
                            }
                        }
                        if (s.isBlank()) continue
                        val sub = subKeys.firstNotNullOfOrNull { k -> e.optString(k, "").trim().ifBlank { null } }
                        rows += R(jsonTime(e), s, sub, null)
                    }
                }
            }
        }
        if (rows.isEmpty()) return emptyList()

        // time unit: big integers are ms (YouLyPlus/SimpMusic); small values are seconds
        val ms = rows.any { (it.time ?: 0L) >= 1200 }
        val scaled = rows
            .map { r ->
                val scale = { v: Long -> if (ms) v else v * 1000 }
                LyricLine(
                    r.time?.let { scale(it) } ?: Long.MAX_VALUE,
                    r.text,
                    r.sub,
                    r.words?.map { scale(it) },
                )
            }
            .sortedBy { it.timeMs }
        return pairTranslations(scaled)
    }

    private fun collectJsonEntries(node: Any, out: ArrayList<Any>, depth: Int) {
        if (depth > 3) return
        when (node) {
            is JSONArray -> for (i in 0 until node.length()) {
                val v = node.opt(i) ?: continue
                when (v) {
                    is JSONObject -> {
                        if (v.has("words") || textKeys.any { v.has(it) }) out += v
                        else collectJsonEntries(v, out, depth + 1)
                    }
                    is JSONArray -> collectJsonEntries(v, out, depth + 1)
                    is String -> out += v
                }
            }
            is JSONObject -> {
                if (node.has("words") || textKeys.any { node.has(it) }) {
                    out += node
                    return
                }
                for (k in jsonContainers) {
                    val v = node.opt(k) ?: continue
                    if (v is JSONArray || v is JSONObject) collectJsonEntries(v, out, depth + 1)
                }
            }
        }
    }

    private fun jsonTime(o: JSONObject): Long? {
        for (k in timeKeys) {
            val v = o.opt(k) ?: continue
            val d = when (v) {
                is Number -> v.toDouble()
                is String -> v.toDoubleOrNull()
                else -> null
            } ?: continue
            if (d >= 0) return d.toLong()
        }
        return null
    }

    private fun parseLrc(text: String): List<LyricLine> {
        val collected = ArrayList<LyricLine>()
        for (line in text.lines()) {
            if (metaTag.containsMatchIn(line)) continue
            val tags = lrcTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val body = lrcTag.replace(line, "").trim()
            if (body.isEmpty()) continue
            for (tag in tags) {
                val min = tag.groupValues[1].toLong()
                val sec = tag.groupValues[2].toLong()
                val frac = tag.groupValues[3]
                val ms = when {
                    frac.isEmpty() -> 0L
                    frac.length == 1 -> frac.toLong() * 100
                    frac.length == 2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                collected += LyricLine(min * 60_000 + sec * 1000 + ms, body)
            }
        }
        if (collected.isEmpty()) {
            return text.lines()
                .map { lrcTag.replace(it, "").trim() }
                .filter { it.isNotEmpty() }
                .map { LyricLine(Long.MAX_VALUE, it) }
        }
        return pairTranslations(collected.sortedBy { it.timeMs })
    }

    private fun parseTtml(text: String): List<LyricLine> {
        val collected = ArrayList<LyricLine>()
        val pBlocks = Regex("<p[^>]*>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(text)
        for (block in pBlocks) {
            val openTag = text.substring(
                block.range.first.coerceAtLeast(0),
                (block.range.first + block.value.indexOf('>') + 1).coerceAtMost(text.length),
            )
            val timeMs = beginAttr.find(openTag)?.groupValues?.get(1)?.let { parseTtmlTime(it) }
            val content = block.groupValues[1]
            val parts = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
                .split(content)
                .map { decodeEntities(it.replace(Regex("<[^>]+>"), "")).trim() }
                .filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            val main = parts.first()
            val sub = parts.drop(1).joinToString("\n").ifBlank { null }
            collected += LyricLine(timeMs ?: Long.MAX_VALUE, main, sub)
        }
        if (collected.isEmpty()) return emptyList()
        return pairTranslations(collected.sortedBy { it.timeMs })
    }

    private fun parseTtmlTime(v: String): Long? {
        val m = ttmlTime.find(v.trim()) ?: return null
        return when {
            m.groupValues[1].isNotEmpty() -> {
                val h = m.groupValues[1].toLong()
                val min = m.groupValues[2].toLong()
                val s = m.groupValues[3].toLong()
                val frac = m.groupValues[4].padEnd(3, '0').take(3).toLong()
                h * 3_600_000 + min * 60_000 + s * 1000 + frac
            }
            m.groupValues[5].isNotEmpty() -> {
                val min = m.groupValues[5].toLong()
                val s = m.groupValues[6].toLong()
                val frac = m.groupValues[7].padEnd(3, '0').take(3).toLong()
                min * 60_000 + s * 1000 + frac
            }
            m.groupValues[9] == "ms" -> m.groupValues[8].toLongOrNull()
            else -> ((m.groupValues[8].toDoubleOrNull() ?: return null) * 1000).toLong()
        }
    }

    /** Two lines sharing a timestamp = original + translation of each other. */
    private fun pairTranslations(sorted: List<LyricLine>): List<LyricLine> {
        val out = ArrayList<LyricLine>(sorted.size)
        var i = 0
        while (i < sorted.size) {
            val a = sorted[i]
            if (i + 1 < sorted.size && a.timeMs == sorted[i + 1].timeMs && a.sub == null) {
                out += a.copy(sub = sorted[i + 1].text)
                i += 2
            } else {
                out += a
                i += 1
            }
        }
        return out
    }
}

/**
 * Multi-source lyrics engine. Providers return RAW lyric text (LRC / TTML /
 * plain) — parsing keeps timestamps intact so the UI can sync and glow.
 */
object LyricsProviders {

    data class Provider(val name: String, val query: suspend (Track) -> String?)

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    /** Peel JSON wrappers like {"lyrics": "..."} / {"data":{"lyrics": ...}}. */
    private fun timeKeysAny(o: JSONObject): Boolean =
        listOf("time", "startTime", "start", "startMs", "begin").any { o.has(it) }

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
                    val isLineEntry = timeKeysAny(o)
                    for (key in listOf("lyrics", "syncedLyrics", "plainLyrics", "text", "content", "lrc", "ttml")) {
                        // line entries ("text": "Fools on parade…", "time": 7506) must
                        // stay together — return null so the raw JSON reaches the
                        // parser, which turns every entry into a timed line.
                        if (isLineEntry && (key == "text" || key == "content")) continue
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

    /** SimpMusic-style word JSON -> LRC text (keeps timings). */
    private fun wordSoupLrc(raw: String): String? {
        val root: Any = try {
            JSONObject(raw)
        } catch (e: Exception) {
            try {
                JSONArray(raw)
            } catch (e2: Exception) {
                return null
            }
        }
        val lines = ArrayList<String>()
        fun walkLines(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val words = node.optJSONArray("words")
                    if (words != null && words.length() > 0) {
                        val sb = StringBuilder()
                        var startMs: Long? = null
                        for (i in 0 until words.length()) {
                            val w = words.optJSONObject(i) ?: continue
                            val s = w.optString("string", "").ifBlank { w.optString("text", "") }
                            if (startMs == null) {
                                startMs = w.optLong("startTime", -1).takeIf { it >= 0 }
                            }
                            if (s.isNotBlank()) {
                                if (sb.isNotEmpty()) sb.append(' ')
                                sb.append(s)
                            }
                        }
                        if (sb.isNotEmpty()) {
                            val t = startMs
                            lines += if (t != null) "[${lrcStamp(t)}]$sb" else sb.toString()
                        }
                    } else {
                        for (k in node.keys()) walkLines(node.opt(k))
                    }
                }
                is JSONArray -> for (i in 0 until node.length()) walkLines(node.opt(i))
            }
        }
        walkLines(root)
        return if (lines.isEmpty()) null else lines.joinToString("\n")
    }

    private fun lrcStamp(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        val frac = (ms % 1000) / 10
        return "%02d:%02d.%02d".format(min, sec, frac)
    }

    private fun clean(raw: String?): String? = raw?.trim()?.ifBlank { null }?.take(60_000)

    /* ------------------------------------------------ providers */

    private fun boidu(path: String) =
        Provider(if (path == "qq/getLyrics") "BetterLyrics Portato" else "BetterLyrics") { t ->
            val url = "https://lyrics-api.boidu.dev/$path?s=${enc(t.title)}&a=${enc(t.artist)}" +
                (if (t.durationSec > 0) "&d=${t.durationSec}" else "")
            val body = httpGet(url) ?: return@Provider null
            clean(unwrapJsonText(body) ?: body)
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
            clean(lrc)?.let { return@Provider it }
            val ttml = httpGet("${base}v1/ttml/get?$q")?.let { b -> unwrapJsonText(b) ?: b }
            clean(ttml)?.let { return@Provider it }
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
            clean(ttml)?.let { return@Provider it }
        }
        null
    }

    private val lrcRed = Provider("lrc.red") { t ->
        val body = httpGet("https://lrc.red/search.json?q=${enc(t.title + " " + t.artist)}")
            ?: return@Provider null
        val isrc = Regex("\"isrc\"\\s*:\\s*\"([A-Z0-9]{12})\"").find(body)?.groupValues?.get(1)
        if (isrc != null) {
            val lrc = httpGet("https://lrc.red/s/$isrc.lrc")
            clean(lrc)?.let { return@Provider it }
        }
        clean(unwrapJsonText(body))
    }

    private val lrcLib = Provider("LrcLib") { t ->
        val exact = httpGet(
            "https://lrclib.net/api/get?track_name=${enc(t.title)}&artist_name=${enc(t.artist)}" +
                (if (t.durationSec > 0) "&duration=${t.durationSec}" else "")
        )
        if (exact != null) {
            val o = JSONObject(exact)
            val synced = o.optString("syncedLyrics", "")
            if (synced.isNotBlank()) return@Provider clean(synced)
            val plain = o.optString("plainLyrics", "")
            if (plain.isNotBlank()) return@Provider clean(plain)
        }
        val q = httpGet("https://lrclib.net/api/search?q=${enc(t.title + " " + t.artist)}")
            ?: return@Provider null
        val arr = JSONArray(q)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val synced = o.optString("syncedLyrics", "")
            if (synced.isNotBlank()) return@Provider clean(synced)
            val plain = o.optString("plainLyrics", "")
            if (plain.isNotBlank()) return@Provider clean(plain)
        }
        null
    }

    private fun kuGouDownload(id: Long, key: String): String? {
        val dl = httpGet(
            "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1&id=$id&accesskey=$key"
        ) ?: return null
        val content = JSONObject(dl).optString("content", "")
        if (content.isBlank()) return null
        return String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), Charsets.UTF_8)
    }

    private val kuGou = Provider("KuGou") { t ->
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
                    val lrc = kuGouDownload(cand.optLong("id", 0), cand.optString("accesskey", ""))
                    clean(lrc)?.let { return@Provider it }
                }
            }
        }
        val byKeyword = httpGet(
            "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&duration=${t.durationSec * 1000}" +
                "&keyword=${enc(t.title + " - " + t.artist)}"
        )?.let { JSONObject(it).optJSONArray("candidates") }?.optJSONObject(0)
        if (byKeyword != null) {
            clean(kuGouDownload(byKeyword.optLong("id", 0), byKeyword.optString("accesskey", "")))
        } else null
    }

    private val megalobiz = Provider("Megalobiz") { t ->
        val html = httpGet("https://www.megalobiz.com/search/all?qry=${enc(t.artist + " " + t.title)}")
            ?: return@Provider null
        val links = Regex("href=\"([^\"]*-lyrics[^\"]*)\"").findAll(html).map { it.groupValues[1] }.toList()
        val page = links.firstOrNull { it.contains(Regex("lyrics/(.+)-", RegexOption.IGNORE_CASE)) }
            ?: links.firstOrNull() ?: return@Provider null
        val url = if (page.startsWith("http")) page else "https://www.megalobiz.com$page"
        val lyricHtml = httpGet(url) ?: return@Provider null
        val span = Regex("id=\"lrc_[^\"]*_lyrics\"[^>]*>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
            .find(lyricHtml)?.groupValues?.get(1) ?: return@Provider null
        clean(
            decodeEntities(
                span.replace(Regex("<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), "")
            )
        )
    }

    private val simpMusic = Provider("SimpMusic") { t ->
        val videoId = if (t.id.startsWith("yt-")) t.id.removePrefix("yt-") else t.id
        if (videoId.length !in 6..15) return@Provider null
        val body = httpGet("https://api-lyrics.simpmusic.org/v1/$videoId") ?: return@Provider null
        // return the raw word-JSON so per-word timings survive for the karaoke fill
        clean(body)
    }

    private val azLyrics = Provider("AZLyrics") { t ->
        fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        // AZLyrics URLs are deterministic: /lyrics/<artistslug>/<songsung>.html
        val direct = "https://www.azlyrics.com/lyrics/${slug(t.artist)}/${slug(t.title)}.html"
        var html = httpGet(direct)
        if (html == null || !html.contains("<!-- Usage of azlyrics.com content", ignoreCase = true)) {
            // fall back to their search page and take the first matching song link
            val q = URLEncoder.encode("${t.artist} ${t.title}", "UTF-8")
            val search = httpGet("https://search.azlyrics.com/search.php?q=$q")
                ?: httpGet("https://www.azlyrics.com/search.php?q=$q")
            if (search != null) {
                val links = Regex("https?://www\\.azlyrics\\.com/lyrics/[a-z0-9]+/[a-z0-9]+\\.html")
                    .findAll(search).map { it.value }.distinct().toList()
                val pick = links.firstOrNull { l ->
                    l.contains("/" + slug(t.artist) + "/") ||
                        l.contains("/" + slug(t.title) + ".html")
                } ?: links.firstOrNull()
                html = pick?.let { httpGet(it) }
            }
        }
        extractAzLyrics(html ?: return@Provider null)
    }

    /**
     * AZLyrics puts the lyric body in the first plain <div> right after its
     * "Usage of azlyrics.com content…" comment. Falls back to the div after
     * the artist header when the marker is missing.
     */
    private fun extractAzLyrics(html: String): String? {
        val marker = html.indexOf("<!-- Usage of azlyrics.com content", ignoreCase = true)
        val from = when {
            marker >= 0 -> html.indexOf("<div", marker)
            else -> {
                val header = Regex("class=\"lyricsh\"", RegexOption.IGNORE_CASE).find(html)
                    ?: return null
                html.indexOf("<div", header.range.last)
            }
        }
        if (from < 0) return null
        val to = html.indexOf("</div>", from)
        if (to < 0) return null
        val inner = html.substring(from, to)
        val withBreaks = inner
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), "")
        return clean(decodeEntities(withBreaks))
    }

    private val youtubeCaptions = Provider("YouTube captions") { t ->
        if (t.source != TrackSource.YOUTUBE && t.webUri == null) return@Provider null
        Youtube.captions(t)
    }

    /**
     * Genius (genius.com) — plain untimed text like AZLyrics. Search goes
     * through the site's public JSON search endpoint; the lyric body lives
     * in the divs marked data-lyrics-container="true".
     * ToS note: genius.com prohibits third-party scraping — this provider is
     * for the app owner's personal reference only.
     */
    private val genius = Provider("Genius") { t ->
        val search = httpGet("https://genius.com/api/search/song?q=${enc(t.artist + " " + t.title)}")
            ?: return@Provider null
        var url = ""
        var urlScore = -1
        val sections = JSONObject(search).optJSONObject("response")?.optJSONArray("sections")
        if (sections != null) {
            for (s in 0 until sections.length()) {
                val hits = sections.optJSONObject(s)?.optJSONArray("hits") ?: continue
                for (i in 0 until hits.length()) {
                    val r = hits.optJSONObject(i)?.optJSONObject("result") ?: continue
                    if (r.optString("type") != "song") continue
                    val u = r.optString("url")
                    if (u.isBlank()) continue
                    val title = r.optString("title")
                    val artist = r.optJSONObject("primary_artist")?.optString("name") ?: ""
                    val titleOk = title.contains(t.title, true) || t.title.contains(title, true)
                    val artistOk = artist.contains(t.artist, true) || t.artist.contains(artist, true)
                    val score = (if (titleOk) 2 else 0) + (if (artistOk) 1 else 0)
                    if (score > urlScore) {
                        urlScore = score
                        url = u
                    }
                }
            }
        }
        if (url.isBlank()) return@Provider null
        extractGeniusLyrics(httpGet(url) ?: return@Provider null)
    }

    /**
     * Genius marks each lyric block with data-lyrics-container="true"; inside,
     * lines are separated by <br>. Walks nested divs so a container is never
     * cut short at an inner tag.
     */
    private fun extractGeniusLyrics(html: String): String? {
        val out = StringBuilder()
        val marker = "data-lyrics-container=\"true\""
        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val open = html.indexOf('>', idx)
            if (open < 0) break
            var depth = 1
            var end = -1
            val tag = Regex("</?div\\b", RegexOption.IGNORE_CASE)
            var m = tag.find(html, open + 1)
            while (m != null) {
                if (m.value.startsWith("</")) depth-- else depth++
                if (depth == 0) {
                    end = m.range.first
                    break
                }
                m = tag.find(html, m.range.last + 1)
            }
            out.append(html, open + 1, if (end >= 0) end else html.length).append('\n')
            idx = html.indexOf(marker, open + 1)
        }
        if (out.isEmpty()) return null
        val text = out.toString()
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6])>"), "\n")
            .replace(Regex("<[^>]+>"), "")
        return clean(decodeEntities(text))
    }

    /**
     * Finds the song on YouTube Music (official audio match) and reads the
     * matched video's captions — so even tracks that did not come from
     * YouTube (iTunes, Audius, local files…) can get timed lyrics.
     */
    private val youtubeMusic = Provider("YouTube Music") { t ->
        val ids = Youtube.musicMatches("${t.title} ${t.artist}")
        for (id in ids.take(2)) {
            if (id.isBlank()) continue
            val fake = Track(
                id = "yt-$id",
                title = t.title,
                artist = t.artist,
                artworkUri = null,
                mediaUri = "",
                durationSec = 0,
                source = TrackSource.YOUTUBE,
                webUri = "https://www.youtube.com/watch?v=$id",
            )
            val lrc = Youtube.captions(fake)
            if (!lrc.isNullOrBlank()) return@Provider lrc
        }
        null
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
        azLyrics,
        genius,
        simpMusic,
        youtubeCaptions,
        youtubeMusic,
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
     * Query every enabled provider in parallel (with a per-provider timeout).
     * Results are parsed and timed lines win over untimed ones.
     */
    suspend fun forTrack(context: Context, track: Track): LyricsResult? = withContext(Dispatchers.IO) {
        track.lyrics?.let {
            return@withContext LyricsResult("Bundled", LyricsParser.parse(it))
        }
        val enabled = enabledNames(context)
        val providers = ALL.filter { it.name in enabled }

        suspend fun raceOnce(): LyricsResult? {
            val results = coroutineScope {
                providers.map { p ->
                    async {
                        p.name to withTimeoutOrNull(10_000) {
                            runCatching { p.query(track) }.getOrNull()
                        }
                    }
                }.awaitAll()
            }
            var best: LyricsResult? = null
            for ((name, raw) in results) {
                val text = raw ?: continue
                val parsed = sanitize(LyricsParser.parse(text))
                if (parsed.isEmpty()) continue
                val candidate = LyricsResult(name, parsed)
                if (best == null) best = candidate
                if (candidate.timed) {
                    best = candidate
                    break
                }
            }
            return best
        }

        raceOnce() ?: run {
            // Bug fix: a single flaky wave used to surface as "Lyrics not
            // found" for songs that do have lyrics. Retry the whole race
            // once after a short pause before giving up.
            delay(700)
            raceOnce()
        }
    }

    /**
     * Query a single provider by name — for the user's per-song source pick
     * and for the side-by-side comparison view.
     */
    suspend fun forName(context: Context, track: Track, name: String): LyricsResult? =
        withContext(Dispatchers.IO) {
            if (name == "Bundled") {
                val l = track.lyrics ?: return@withContext null
                return@withContext LyricsResult("Bundled", sanitize(LyricsParser.parse(l)))
            }
            val p = ALL.firstOrNull { it.name == name } ?: return@withContext null
            val raw = withTimeoutOrNull(10_000) {
                runCatching { p.query(track) }.getOrNull()
            } ?: return@withContext null
            val parsed = sanitize(LyricsParser.parse(raw))
            if (parsed.isEmpty()) null else LyricsResult(name, parsed)
        }

    /**
     * Every result every enabled provider has for this song — powers the
     * side-by-side comparison view. Order = provider order.
     */
    suspend fun fetchAll(context: Context, track: Track): List<LyricsResult> =
        withContext(Dispatchers.IO) {
            track.lyrics?.let {
                return@withContext listOf(LyricsResult("Bundled", sanitize(LyricsParser.parse(it))))
            }
            val enabled = enabledNames(context)
            val providers = ALL.filter { it.name in enabled }
            val results = coroutineScope {
                providers.map { p ->
                    async {
                        p.name to withTimeoutOrNull(10_000) {
                            runCatching { p.query(track) }.getOrNull()
                        }
                    }
                }.awaitAll()
            }
            val out = ArrayList<LyricsResult>()
            for ((name, raw) in results) {
                val text = raw ?: continue
                val parsed = sanitize(LyricsParser.parse(text))
                if (parsed.isEmpty()) continue
                out += LyricsResult(name, parsed)
            }
            out
        }

    /**
     * Sort timed lines and demote absurd timestamps (a source confusing
     * epoch seconds for ms would otherwise light up nothing or everything).
     */
    fun sanitize(lines: List<LyricLine>): List<LyricLine> {
        val sane = lines.map { l ->
            if (l.timeMs != Long.MAX_VALUE && (l.timeMs < 0 || l.timeMs > 2 * 60 * 60 * 1000)) {
                l.copy(timeMs = Long.MAX_VALUE)
            } else l
        }
        val timed = sane.filter { it.timeMs != Long.MAX_VALUE }.sortedBy { it.timeMs }
        val untimed = sane.filter { it.timeMs == Long.MAX_VALUE }
        return if (timed.isNotEmpty()) timed + untimed else sane
    }
}
