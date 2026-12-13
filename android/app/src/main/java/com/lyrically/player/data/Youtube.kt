package com.lyrically.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * YouTube search/streaming/captions via the open-source NewPipe Extractor.
 *
 * NOTE: streaming media from YouTube outside the official apps violates
 * YouTube's Terms of Service and may implicate copyright in some countries.
 * This integration is intended for the app owner's personal use.
 */
object Youtube {

    @Volatile
    private var started = false

    val ready: Boolean get() = started

    @Synchronized
    fun start() {
        if (started) return
        started = runCatching { NewPipe.init(HttpDownloader()); true }.getOrDefault(false)
    }

    private fun service() = ServiceList.YouTube

    fun videoIdOf(url: String): String {
        val v = Regex("[?&]v=([\\w-]{6,})").find(url)?.groupValues?.get(1)
        if (v != null) return v
        Regex("/(?:shorts|embed|live)/([\\w-]{6,})").find(url)?.groupValues?.get(1)?.let { return it }
        return url.substringAfterLast('/').substringBefore('?')
    }

    /**
     * Music-first search: queries **YouTube Music** so results are actual
     * songs (Songs shelf first, then top result and music videos). If Music
     * is unreachable, falls back to plain YouTube search filtered down to
     * results that look like real music.
     */
    suspend fun search(query: String): List<Track> {
        val music = musicSearch(query)
        if (music.isNotEmpty()) return music
        return extractorSearch(query).filter { looksLikeMusic(it) }
    }

    /**
     * Video ids of the best YouTube Music matches for a query — lets the
     * lyrics engine find a song's official audio (and its captions) even for
     * tracks that did not come from YouTube.
     */
    suspend fun musicMatches(query: String): List<String> =
        musicSearch(query).map { it.id.removePrefix("yt-") }

    /** YouTube Music search (WEB_REMIX innertube). Empty on any failure. */
    private suspend fun musicSearch(query: String): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("query", query)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20240101.01.00")
                        put("hl", "en")
                        put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "US")
                    })
                })
            }.toString()
            val conn = URL("https://music.youtube.com/youtubei/v1/search?alt=json")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 12000
                conn.readTimeout = 12000
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Origin", "https://music.youtube.com")
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                )
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return@runCatching emptyList<Track>()
                val text = conn.inputStream.bufferedReader().readText()
                parseYtmSearch(text)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    /** Flatten a `{text: {runs: [...]}}` / `simpleText` / flexColumn node. */
    private fun ytRuns(o: JSONObject?): List<String> {
        if (o == null) return emptyList()
        if (o.has("musicResponsiveListItemFlexColumnRenderer")) {
            return ytRuns(o.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text"))
        }
        if (o.has("runs")) {
            val runs = o.optJSONArray("runs") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until runs.length()) out.add(runs.optJSONObject(i)?.optString("text") ?: "")
            return out
        }
        if (o.has("text")) return ytRuns(o.optJSONObject("text"))
        val simple = o.optString("simpleText")
        return if (simple.isNotEmpty()) listOf(simple) else emptyList()
    }

    /** First string value of a `videoId` key anywhere in the subtree. */
    private fun findVideoId(o: Any?): String? {
        when (o) {
            is JSONObject -> {
                val direct = o.optString("videoId")
                if (direct.isNotEmpty() && o.opt("videoId") is String) return direct
                val keys = o.keys()
                while (keys.hasNext()) {
                    findVideoId(o.get(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until o.length()) {
                    findVideoId(o.get(i))?.let { return it }
                }
            }
        }
        return null
    }

    /** First usable thumbnail url anywhere in the subtree. */
    private fun findArtwork(o: Any?): String? {
        when (o) {
            is JSONObject -> {
                val thumbs = o.optJSONArray("thumbnails")
                if (thumbs != null && thumbs.length() > 0) {
                    val u = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                    if (!u.isNullOrEmpty()) {
                        return if (u.startsWith("//")) "https:$u" else u
                    }
                }
                val keys = o.keys()
                while (keys.hasNext()) {
                    findArtwork(o.get(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until o.length()) {
                    findArtwork(o.get(i))?.let { return it }
                }
            }
        }
        return null
    }

    private val YT_TIME = Regex("^(\\d{1,2}:)?\\d{1,2}:\\d{2}$")

    private fun ytmItemToTrack(o: JSONObject): Track? {
        val vid = findVideoId(o) ?: return null
        var title = ""
        val fields = ArrayList<String>()
        val flex = o.optJSONArray("flexColumns")
        if (flex != null && flex.length() > 0) {
            title = ytRuns(flex.optJSONObject(0)).joinToString("").trim()
            if (flex.length() > 1) {
                for (r in ytRuns(flex.optJSONObject(1))) {
                    val t = r.trim()
                    if (t.isNotEmpty() && t != "•" && t != "• ") fields.add(t)
                }
            }
        } else {
            title = ytRuns(o.optJSONObject("title")).joinToString("").trim()
            for (r in ytRuns(o.optJSONObject("subtitle"))) {
                val t = r.trim()
                if (t.isNotEmpty() && t != "•" && t != "• ") fields.add(t)
            }
            // Cards prefix the subtitle with a type label ("Song", "Video"…).
            while (fields.isNotEmpty() && (
                fields[0].equals("Song", true) || fields[0].equals("Video", true) ||
                    fields[0].equals("Album", true) || fields[0].equals("Single", true)
                )
            ) {
                fields.removeAt(0)
            }
        }
        if (title.isBlank()) return null
        var duration = 0
        var artist = ""
        var album = ""
        for (f in fields) {
            if (YT_TIME.matches(f)) {
                val parts = f.split(":").map { it.toInt() }
                duration = if (parts.size == 3) {
                    parts[0] * 3600 + parts[1] * 60 + parts[2]
                } else {
                    parts[0] * 60 + parts[1]
                }
            } else if (artist.isEmpty()) {
                artist = f
            } else if (album.isEmpty()) {
                album = f
            }
        }
        return Track(
            id = "yt-$vid",
            title = title,
            artist = artist.ifBlank { "YouTube Music" },
            artworkUri = findArtwork(o),
            mediaUri = "",
            durationSec = duration,
            source = TrackSource.YOUTUBE,
            webUri = "https://www.youtube.com/watch?v=$vid",
            album = album,
        )
    }

    /**
     * Pull songs out of a YouTube Music search response: the "Songs" shelf
     * first, then the top-result card (when it is playable), then music
     * videos, then anything else that has a watch id. Dedup keeps the best
     * rank. Album/artist shelves are skipped — they are not playable songs.
     */
    private fun parseYtmSearch(text: String): List<Track> {
        val root = JSONObject(text)
        val out = ArrayList<Pair<Int, Track>>()
        val seen = HashSet<String>()

        fun add(rank: Int, item: JSONObject) {
            val t = ytmItemToTrack(item) ?: return
            if (!seen.add(t.id)) return
            out.add(rank to t)
        }

        fun collect(o: Any?, key: String, into: MutableList<JSONObject>) {
            when (o) {
                is JSONObject -> {
                    if (o.has(key)) into.add(o)
                    val keys = o.keys()
                    while (keys.hasNext()) collect(o.get(keys.next()), key, into)
                }
                is JSONArray -> for (i in 0 until o.length()) collect(o.get(i), key, into)
            }
        }

        // Shelves in document order (Songs before Videos before the rest).
        val shelves = ArrayList<JSONObject>()
        collect(root, "musicShelfRenderer", shelves)
        for (wrapper in shelves) {
            val shelf = wrapper.optJSONObject("musicShelfRenderer") ?: continue
            val title = ytRuns(shelf.optJSONObject("title")).joinToString("")
            if (title.contains("Album", true) || title.contains("Artist", true) ||
                title.contains("Playlist", true) || title.contains("Single", true)
            ) continue
            val rank = when {
                title.contains("Song", true) -> 0
                title.contains("Video", true) -> 1
                else -> 2
            }
            val contents = shelf.optJSONArray("contents") ?: continue
            for (i in 0 until contents.length()) {
                val r = contents.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                add(rank, r)
            }
        }

        // Top-result card, only when it is a playable song/video with a duration.
        val cards = ArrayList<JSONObject>()
        collect(root, "musicCardShelfRenderer", cards)
        for (wrapper in cards) {
            val card = wrapper.optJSONObject("musicCardShelfRenderer") ?: continue
            val joined = ytRuns(card.optJSONObject("subtitle")).joinToString(" ")
            if (Regex("\\d+:\\d+").containsMatchIn(joined)) add(-1, card)
        }

        // Belt and braces: any remaining song rows not covered above.
        val items = ArrayList<JSONObject>()
        collect(root, "musicResponsiveListItemRenderer", items)
        for (wrapper in items) {
            add(3, wrapper.optJSONObject("musicResponsiveListItemRenderer") ?: continue)
        }

        return out.sortedBy { it.first }.map { it.second }
    }

    /** Old extractor search (plain YouTube), kept as a fallback. */
    private suspend fun extractorSearch(query: String): List<Track> = withContext(Dispatchers.IO) {
        start()
        if (!started) return@withContext emptyList()
        runCatching {
            val handler = service().searchQHFactory.fromQuery(query, listOf("videos"), "")
            val ex = service().getSearchExtractor(handler)
            ex.fetchPage()
            ex.initialPage.items.mapNotNull { item ->
                if (item !is StreamInfoItem) return@mapNotNull null
                Track(
                    id = "yt-" + videoIdOf(item.url),
                    title = item.name,
                    artist = item.uploaderName ?: "YouTube",
                    artworkUri = item.thumbnails.firstOrNull()?.url,
                    mediaUri = "",
                    durationSec = item.duration.let { if (it > 0) it.toInt() else 0 },
                    source = TrackSource.YOUTUBE,
                    webUri = item.url,
                )
            }
        }.getOrDefault(emptyList())
    }

    private val NON_MUSIC = Regex(
        "(trailer|teaser|tutorial|how\\s?to|gameplay|walkthrough|podcast|vlog|unbox|review|" +
            "reaction|episode|ep\\s?\\d|season\\s?\\d|highlights|news|lecture|lesson|exam|sermon|" +
            "prank|challenge|stream|compilation|full movie|behind the scenes|bloopers|asmr)",
        RegexOption.IGNORE_CASE,
    )
    private val MUSIC_HINT = Regex(
        "(official\\s?(audio|music\\s?video|video|lyric)|lyrics|audio|topic|vevo|records|" +
            "remix|acoustic|visuali[sz]er)",
        RegexOption.IGNORE_CASE,
    )

    /** Fallback filter: keep results that look like actual music. */
    private fun looksLikeMusic(t: Track): Boolean {
        if (NON_MUSIC.containsMatchIn(t.title)) return false
        val dur = t.durationSec
        if (dur in 45..720) return true // typical song length
        if (dur == 0) return true // unknown duration: can't rule it out
        return MUSIC_HINT.containsMatchIn(t.title) || MUSIC_HINT.containsMatchIn(t.artist)
    }

    /**
     * Resolve the play/save URL of a YouTube track. Returns the track unchanged
     * when it is already playable or the lookup fails. Two independent paths:
     * the NewPipe extractor first, then the youtubei `player` endpoint — one
     * broken lookup source must never make a song unplayable.
     */
    suspend fun resolve(track: Track): Track = withContext(Dispatchers.IO) {
        if (track.mediaUri.isNotEmpty() || track.source != TrackSource.YOUTUBE) {
            return@withContext track
        }
        val pageUrl = track.webUri ?: return@withContext track
        start()
        var url: String? = null
        var length = 0L
        if (started) {
            runCatching {
                val ex = service().getStreamExtractor(pageUrl)
                ex.fetchPage()
                url = ex.audioStreams.maxByOrNull { it.bitrate }?.content
                length = ex.length
            }
        }
        if (url.isNullOrBlank()) url = innertubeAudio(pageUrl)
        if (url.isNullOrBlank()) return@withContext track
        track.copy(
            mediaUri = url!!,
            downloadUri = url!!,
            durationSec = if (track.durationSec == 0 && length > 0) length.toInt() else track.durationSec,
        )
    }

    /**
     * Fallback stream lookup: the youtubei `player` endpoint (ANDROID client)
     * answers with adaptiveFormats carrying direct, unciphered stream URLs —
     * a path independent of the NewPipe extractor. Protocol-level use only.
     */
    private fun innertubeAudio(pageUrl: String): String? {
        val id = pageUrl.substringAfter("v=", "").take(11)
        if (id.length != 11) return null
        return runCatching {
            val payload = JSONObject().apply {
                put("context", JSONObject().put("client", JSONObject().apply {
                    put("clientName", "ANDROID")
                    put("clientVersion", "19.09.37")
                    put("androidSdkVersion", 30)
                }))
                put("videoId", id)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()
            val conn = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 12000
                conn.readTimeout = 12000
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty(
                    "User-Agent",
                    "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip",
                )
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return@runCatching null
                val arr = JSONObject(conn.inputStream.bufferedReader().readText())
                    .optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                    ?: return@runCatching null
                var best: String? = null
                var bestBitrate = -1
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    if (!f.optString("mime").startsWith("audio/")) continue
                    val u = f.optString("url") // unciphered entries only (skip signatureCipher)
                    if (u.isBlank()) continue
                    val br = f.optInt("bitrate", 0)
                    if (br > bestBitrate) {
                        bestBitrate = br
                        best = u
                    }
                }
                best
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Plain-text lyrics from the video's subtitles/captions (manual captions
     * preferred over auto-generated). Used as the "YouTube captions" provider.
     */
    suspend fun captions(track: Track): String? = withContext(Dispatchers.IO) {
        start()
        if (!started) return@withContext null
        val pageUrl = track.webUri ?: return@withContext null
        runCatching {
            val ex = service().getStreamExtractor(pageUrl)
            ex.fetchPage()
            val subs = ex.subtitlesDefault
            val sub = subs.sortedBy { it.isAutoGenerated }.firstOrNull() ?: return@withContext null
            val subUrl = sub.url ?: return@withContext null
            val body = httpGet(subUrl, mapOf("User-Agent" to UA)) ?: return@withContext null
            parseCaptions(body)
        }.getOrNull()
    }

    /**
     * Convert YouTube caption payloads (WebVTT, srv3/xml3, TTML) to LRC so the
     * synced-lyrics view can follow them line by line.
     */
    internal fun parseCaptions(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val cues = ArrayList<Pair<Long, String>>()

        if (text.startsWith("<")) {
            // srv3 / xml3: <text start="5120" dur="3200">line</text> (ms)
            Regex("<text[^>]*start=\"(\\d+)\"[^>]*>(.*?)</text>", RegexOption.DOT_MATCHES_ALL)
                .findAll(text)
                .forEach { m ->
                    val t = decodeEntities(m.groupValues[2].replace(Regex("<[^>]+>"), ""))
                        .trim().ifBlank { null } ?: return@forEach
                    cues += m.groupValues[1].toLong() to t
                }
            if (cues.isEmpty()) {
                // TTML: <p begin="00:00:05.12" end="...">line</p>
                Regex("<p[^>]*begin=\"([0-9:.]+)\"[^>]*>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
                    .findAll(text)
                    .forEach { m ->
                        val t = decodeEntities(m.groupValues[2].replace(Regex("<[^>]+>"), ""))
                            .trim().ifBlank { null } ?: return@forEach
                        cues += parseTtmlTime(m.groupValues[1]) to t
                    }
            }
        } else {
            // WebVTT: cue blocks "00:00:05.120 --> 00:00:08.300" followed by text lines
            var cueMs = -1L
            for (line in text.lineSequence()) {
                val l = decodeEntities(line.replace(Regex("<[^>]+>"), "")).trim()
                val arrow = l.indexOf("-->")
                if (arrow >= 0) {
                    cueMs = parseVttTime(l.substring(0, arrow).trim())
                    continue
                }
                if (l.isEmpty()) {
                    cueMs = -1
                    continue
                }
                if (cueMs >= 0 && !l.startsWith("WEBVTT") &&
                    !l.startsWith("Kind:") && !l.startsWith("Language:")
                ) {
                    cues += cueMs to l
                }
            }
        }

        if (cues.isEmpty()) return null
        // sort + drop exact duplicates; keep consecutive repeats only once
        val sorted = cues.sortedBy { it.first }
        val out = ArrayList<String>()
        var last: Pair<Long, String>? = null
        for (c in sorted) {
            if (c == last) continue
            out += "[${lrcTime(c.first)}]${c.second}"
            last = c
        }
        return out.joinToString("\n").ifBlank { null }
    }

    private fun parseVttTime(s: String): Long {
        val p = s.split(":")
        if (p.size < 2) return -1L
        return try {
            val (h, m) = if (p.size >= 3) p[0].toLong() to p[1].toLong() else 0L to p[0].toLong()
            val sec = p.last()
            h * 3_600_000 + m * 60_000 + (sec.toDouble() * 1000).toLong()
        } catch (e: Exception) {
            -1L
        }
    }

    private fun parseTtmlTime(s: String): Long {
        return if (s.endsWith("ms")) s.removeSuffix("ms").toLongOrNull() ?: -1L
        else if (s.endsWith("s") && !s.contains(":")) ((s.removeSuffix("s").toDoubleOrNull() ?: -1.0) * 1000).toLong()
        else parseVttTime(s)
    }

    private fun lrcTime(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        val hundredths = (ms % 1000) / 10
        return "%02d:%02d.%02d".format(min, sec, hundredths)
    }

    internal const val UA =
        "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
}

/* ------------------------------------------------- HTTP helpers (shared) */

internal fun httpGet(
    url: String,
    headers: Map<String, String> = emptyMap(),
    timeoutMs: Int = 12_000,
): String? = try {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = timeoutMs
    conn.readTimeout = timeoutMs
    conn.instanceFollowRedirects = true
    conn.setRequestProperty("User-Agent", Youtube.UA)
    conn.setRequestProperty("Accept", "*/*")
    headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
    try {
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
} catch (e: Exception) {
    null
}

internal fun decodeEntities(s: String): String = s
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace(Regex("&#x([0-9a-fA-F]+);")) { it.groupValues[1].toInt(16).toChar().toString() }
    .replace(Regex("&#(\\d+);")) { it.groupValues[1].toInt().toChar().toString() }

/** Strip timestamps/bracket noise for plain display. */
internal fun lrcToPlain(lrc: String): String = lrc.lines()
    .map { it.replace(Regex("\\[\\d{1,2}:\\d{2}([.:]\\d{1,3})?\\]"), "").trim() }
    .filter { it.isNotEmpty() }
    .joinToString("\n")

/** TTML/XML lyric document -> plain text lines. */
internal fun ttmlToPlain(ttml: String): String {
    val body = ttml.substringAfter("<body", ttml)
    val lines = Regex("<(?:p|div|span)[^>]*>(.*?)</(?:p|div|span)>", RegexOption.DOT_MATCHES_ALL)
        .findAll(body.ifBlank { ttml })
        .map { decodeEntities(it.groupValues[1].replace(Regex("<[^>]+>"), "")).trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (lines.isNotEmpty()) return lines.joinToString("\n")
    return decodeEntities(ttml.replace(Regex("<[^>]+>"), "\n")).lines()
        .map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}

/* ------------------------------------------------- NewPipe downloader */

private class HttpDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val conn = URL(request.url()).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = true
        conn.requestMethod = request.httpMethod()
        val body = request.dataToSend()
        request.headers().forEach { (k, vs) ->
            vs.forEach { v -> conn.addRequestProperty(k, v) }
        }
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val text = stream?.use {
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = it.read(buf)
                if (r < 0) break
                bos.write(buf, 0, r)
            }
            bos.toString("UTF-8")
        } ?: ""
        val headers = conn.headerFields.filterKeys { it != null }
        val message = conn.responseMessage ?: ""
        conn.disconnect()
        return Response(code, message, headers, text, request.url())
    }
}
