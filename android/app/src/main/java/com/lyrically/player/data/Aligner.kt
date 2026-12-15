package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Forced alignment: turn plain (untimed) lyrics into timestamped lyrics using
 * the audio's word timings from a transcription engine (ElevenLabs Scribe or
 * OpenAI-compatible Whisper). The engine transcribes words with times; this
 * object transfers those times onto the source's actual lyric text — so the
 * highlight follows the words the singer sings, never a beat or an estimate.
 *
 * Alignment results are cached on disk per song (see [AlignedLyrics]) so a
 * song is aligned at most once and the user's transcription credits are
 * never spent twice.
 */
object Aligner {

    /** Group consecutive words into lyric lines on pauses or natural length. */
    fun groupWords(ws: List<WordTime>): List<LyricLine>? {
        if (ws.isEmpty()) return null
        val lines = ArrayList<LyricLine>()
        var i = 0
        while (i < ws.size) {
            var j = i + 1
            var chars = ws[i].text.length
            while (j < ws.size) {
                val gap = ws[j].startMs - ws[j - 1].startMs
                val wlen = ws[j].text.length + 1
                if (gap > 900 || j - i >= 8 || chars + wlen > 44) break
                chars += wlen
                j++
            }
            val chunk = ws.subList(i, j)
            lines.add(
                LyricLine(
                    timeMs = chunk.first().startMs,
                    text = chunk.joinToString(" ") { it.text },
                    wordStarts = chunk.map { it.startMs },
                )
            )
            i = j
        }
        return if (lines.isEmpty()) null else lines
    }

    /**
     * Transfer word timings onto plain lyric lines. Each line is matched to a
     * run of transcribed words — fuzzy and in order, so repeated lines like
     * choruses align to their successive occurrences — and lines with no
     * match get an interpolated time between their neighbours. Returns null
     * when the transcript barely matches the lyrics (nothing to trust).
     */
    fun transfer(plain: List<String>, words: List<WordTime>): List<LyricLine>? {
        val lines = plain.map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty() || words.isEmpty()) return null

        val norm = { s: String ->
            s.lowercase().filter { it.isLetterOrDigit() || it.isWhitespace() }
        }

        // Lyric tokens flattened, remembering which line each belongs to.
        val tokText = ArrayList<String>()
        val tokLine = ArrayList<Int>()
        for ((idx, l) in lines.withIndex()) {
            for (t in norm(l).split(Regex("\\s+"))) {
                if (t.isNotEmpty()) {
                    tokText.add(t)
                    tokLine.add(idx)
                }
            }
        }
        if (tokText.isEmpty()) return null
        val wNorm = words.map { norm(it.text).trim() }

        // Sequential fuzzy match: tokens consume words in order; a token may
        // skip over transcribed words it doesn't match (extra sounds, spoken
        // intros), but the lyric order itself is never reordered.
        val matched = Array(lines.size) { ArrayList<Int>() }
        var wi = 0
        var ti = 0
        while (ti < tokText.size && wi < words.size) {
            val t = tokText[ti]
            var hit = -1
            val until = minOf(wi + 24, words.size)
            for (k in wi until until) {
                val w = wNorm[k]
                if (w.isEmpty()) continue
                if (w == t || (t.length >= 3 && w.startsWith(t)) || (w.length >= 3 && t.startsWith(w))) {
                    hit = k
                    break
                }
            }
            if (hit >= 0) {
                matched[tokLine[ti]].add(hit)
                wi = hit + 1
            }
            ti++
        }

        val tokCount = IntArray(lines.size)
        for (i in tokText.indices) tokCount[tokLine[i]]++
        val firstMatch = IntArray(lines.size) { -1 }
        for (li in lines.indices) {
            if (matched[li].isNotEmpty()) firstMatch[li] = matched[li].first()
        }
        val matchedLines = firstMatch.count { it >= 0 }
        if (matchedLines == 0) return null
        if (matchedLines < 2 && lines.size >= 2) return null // too little to trust

        // Line times: matched lines take their first word; the rest interpolate.
        val times = LongArray(lines.size) { -1L }
        for (li in lines.indices) {
            if (firstMatch[li] >= 0) times[li] = words[firstMatch[li]].startMs
        }
        var prev = -1
        for (li in lines.indices) {
            if (times[li] >= 0) {
                prev = li
                continue
            }
            var next = -1
            for (lj in li + 1 until lines.size) {
                if (times[lj] >= 0) {
                    next = lj
                    break
                }
            }
            times[li] = when {
                prev >= 0 && next >= 0 ->
                    times[prev] + (times[next] - times[prev]) * (li - prev) / (next - prev)
                prev >= 0 -> times[prev] + 2800L * (li - prev)
                next >= 0 -> (times[next] - 2800L * (next - li)).coerceAtLeast(0L)
                else -> 2800L * li
            }
        }

        return lines.mapIndexed { li, text ->
            val m = matched[li]
            LyricLine(
                timeMs = times[li],
                text = text,
                wordStarts = if (m.isNotEmpty() && m.size == tokCount[li]) {
                    m.map { words[it].startMs }
                } else {
                    null
                },
            )
        }
    }

    /**
     * Give plain lyrics real timings from the audio (forced alignment) with
     * the user's chosen engine. The result is cached on disk per song. Null
     * when alignment is off, no engine key exists, or the run failed.
     */
    suspend fun maybeAlign(context: Context, track: Track, plain: LyricsResult): LyricsResult? =
        withContext(Dispatchers.IO) {
            if (plain.timed || plain.source == "—") return@withContext null
            AlignedLyrics.get(context, track.id, plain.source)?.let {
                return@withContext LyricsResult(plain.source, it)
            }
            val ws = engineWords(context, track) ?: return@withContext null
            val merged = transfer(plain.lines.map { it.text }, ws) ?: return@withContext null
            val res = LyricsResult(plain.source, merged)
            AlignedLyrics.set(context, track.id, plain.source, merged)
            res
        }

    /**
     * The user's chosen transcription engine as raw word timings: auto uses
     * ElevenLabs when its key exists, otherwise Whisper. Null when the
     * engine is off or no key is configured.
     */
    suspend fun engineWords(context: Context, track: Track): List<WordTime>? =
        when (Settings.alignEngine(context)) {
            "off" -> null
            "whisper" -> Whisper.wordsFor(context, track)
            else -> ElevenLabs.wordsFor(context, track)
                ?: Whisper.wordsFor(context, track)
        }

    /**
     * Fresh timed lines for a song that has no lyrics at all, transcribed
     * with the user's chosen engine. Null when off or unavailable.
     */
    suspend fun transcribeFresh(context: Context, track: Track): List<LyricLine>? {
        val ws = engineWords(context, track) ?: return null
        return groupWords(ws)
    }
}
