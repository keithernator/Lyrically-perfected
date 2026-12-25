package com.lyrically.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The tools the AI chat can use to actually fix lyrics that don't follow or
 * glow. The model calls them natively (OpenAI function calling) or, when the
 * endpoint/model can't, through the text protocol `TOOL: name {json}` — the
 * chat loop in AiChat.kt executes either kind.
 *
 * Every tool works on the song the player is currently on (via LyricsHub) and
 * returns a short human-readable result string for the model and the chat log.
 * Tools never throw — failures come back as text the assistant can explain.
 */
object AiTools {

    /** OpenAI-style function definitions for the chat request. */
    fun definitionsJson(): JSONArray = JSONArray().apply {
        put(tool("get_lyrics_status",
            "Inspect the current song's lyrics: source, whether they are timed (follow and glow), " +
                "line count and timing offset. Call this first.",
            emptyProps()))
        put(tool("find_timed_lyrics",
            "Search every lyrics provider for the current song and apply the first source that has " +
                "timestamps, so the lyrics follow the song and glow.",
            emptyProps()))
        put(tool("align_lyrics",
            "Force-align the current untimed lyrics to the song's audio (or transcribe word-timed " +
                "lyrics when none exist), so they follow and glow.",
            emptyProps()))
        put(tool("set_timing_offset",
            "Shift the current song's lyric timing: positive = lyrics later, negative = earlier, " +
                "clamped to ±300 ms.",
            JSONObject().apply {
                put("type", "object")
                put("properties", JSONObject().apply {
                    put("ms", JSONObject().apply {
                        put("type", "integer")
                        put("description", "Milliseconds to shift, between -300 and 300")
                    })
                })
            }))
        put(tool("find_lyrics_ai",
            "Ask the AI to write the song's lyrics from its own knowledge, then time them to the " +
                "audio and apply them. Use when no provider has this song.",
            emptyProps()))
    }

    private fun emptyProps(): JSONObject = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject())
    }

    private fun tool(name: String, description: String, params: JSONObject): JSONObject =
        JSONObject().apply {
            put("type", "function")
            put("function", JSONObject().apply {
                put("name", name)
                put("description", description)
                put("parameters", params)
            })
        }

    /**
     * Execute one tool call. [argsJson] is a JSON object string (may be "{}" ).
     * Returns a short result string for the model and the chat transcript.
     */
    suspend fun execute(context: Context, name: String, argsJson: String): String =
        withContext(Dispatchers.IO) {
            runCatching {
                when (name) {
                    "get_lyrics_status" -> getLyricsStatus(context)
                    "find_timed_lyrics" -> findTimedLyrics(context)
                    "align_lyrics" -> alignLyrics(context)
                    "set_timing_offset" -> setTimingOffset(context, argsJson)
                    "find_lyrics_ai" -> findLyricsAi(context)
                    else -> "Unknown tool \"$name\". Available: get_lyrics_status, find_timed_lyrics, " +
                        "align_lyrics, set_timing_offset, find_lyrics_ai."
                }
            }.getOrElse { e -> "Tool $name failed: ${e.message ?: "unknown error"}" }
        }

    /* --------------------------------------------------------- the tools */

    private fun getLyricsStatus(context: Context): String {
        val track = LyricsHub.track.value ?: return "No song is playing right now — start a song first."
        val sb = StringBuilder()
        sb.append("Song: \"").append(track.title).append("\" by ").append(track.artist)
        if (track.album.isNotBlank()) sb.append(" (album: ").append(track.album).append(")")
        sb.append(". Lyrics panel open: ").append(if (LyricsHub.panelOpen.value) "yes" else "no").append(".")
        val res = LyricsHub.result.value
        val offset = if (LyricsHub.panelOpen.value) LyricsHub.offsetMs.value
        else LyricOffsets.get(context, track.id)
        sb.append(" Timing offset: ").append(offset).append(" ms.")
        if (res != null && res.lines.isNotEmpty()) {
            val follows = res.timed
            sb.append(" Current source: ").append(res.source)
            sb.append(", ").append(res.lines.size).append(" lines, ")
            sb.append(if (follows) "timed — they follow and glow." else "plain text — they do NOT follow or glow.")
        } else {
            val pick = LyricPicks.get(context, track.id)
            val fix = AiFixes.get(context, track.id)
            sb.append(" Lyrics aren't loaded in the panel.")
            if (pick.isNotBlank()) sb.append(" Saved source pick: ").append(pick).append(".")
            if (fix != null) sb.append(" An AI correction is saved for this song (source: ").append(fix.source).append(").")
            if (pick.isBlank() && fix == null) sb.append(" Nothing saved for this song yet.")
            sb.append(" Open the lyrics panel (tap the player) to load them.")
        }
        return sb.toString()
    }

    private suspend fun findTimedLyrics(context: Context): String {
        val track = LyricsHub.track.value ?: return "No song is playing right now."
        val candidates = LyricsProviders.fetchAll(context, track)
        val timed = candidates.firstOrNull { it.timed }
        if (timed != null) {
            applyResult(context, track, timed, setPick = true)
            return "Applied timed lyrics from \"${timed.source}\" — ${timed.lines.size} lines that now follow and glow."
        }
        val plain = candidates.firstOrNull { it.lines.isNotEmpty() }
        if (plain != null) {
            applyResult(context, track, plain, setPick = true)
            return "No source has timestamps for this song, so I applied the plain lyrics from " +
                "\"${plain.source}\". Next, call align_lyrics to time them to the audio."
        }
        return "No lyrics provider has this song. Next, call find_lyrics_ai to write them from knowledge."
    }

    private suspend fun alignLyrics(context: Context): String {
        val track = LyricsHub.track.value ?: return "No song is playing right now."
        val current = currentResult(context, track)
        if (current != null && current.lines.isNotEmpty() && !current.timed) {
            val aligned = Aligner.maybeAlign(context, track, current)
            if (aligned != null && aligned.timed) {
                applyResult(context, track, aligned, setPick = false)
                return "Aligned the lyrics to the song's audio — they now follow the words and glow. " +
                    "(Engine: ${aligned.source}.)"
            }
        }
        val fresh = Aligner.transcribeFresh(context, track)
        if (!fresh.isNullOrEmpty()) {
            val engineName = when (Settings.alignEngine(context)) {
                "whisper" -> "Whisper"
                "elevenlabs" -> "ElevenLabs"
                else ->
                    if (Settings.elevenLabsApiKey(context).isNotBlank()) "ElevenLabs" else "Whisper"
            }
            val res = LyricsResult(engineName, fresh)
            applyResult(context, track, res, setPick = false)
            return "Transcribed word-timed lyrics from the audio with $engineName — they now follow and glow."
        }
        return "Couldn't align: no alignment engine is set up (Settings → Lyrics → Timings for plain " +
            "lyrics, or add an ElevenLabs/OpenAI key) or the song's audio isn't reachable for this track."
    }

    private fun setTimingOffset(context: Context, argsJson: String): String {
        val track = LyricsHub.track.value ?: return "No song is playing right now."
        val ms = runCatching { JSONObject(argsJson).optInt("ms", 0) }.getOrDefault(0)
            .coerceIn(-300, 300)
        LyricOffsets.set(context, track.id, ms)
        LyricsHub.applyOffset?.let { cb ->
            kotlinx.coroutines.runBlocking(Dispatchers.Main) { cb(ms) }
        }
        LyricsRepository.invalidate(track.id)
        return "Timing offset for this song set to ${if (ms >= 0) "+" else ""}$ms ms " +
            "(positive = lyrics later, negative = earlier)."
    }

    private suspend fun findLyricsAi(context: Context): String {
        val track = LyricsHub.track.value ?: return "No song is playing right now."
        if (!Ai.available(context)) return "AI isn't available — add a key in Settings → AI assistant (AI-KEY)."
        return when (val r = Ai.findLyrics(context, track)) {
            is Ai.Result.Err -> "AI lyric search failed — ${r.code}: ${r.message}"
            is Ai.Result.Ok -> {
                val parsed = LyricsProviders.sanitize(LyricsParser.parse(r.value))
                if (parsed.isEmpty()) {
                    "AI returned no usable lyrics (AI-EMPTY)."
                } else {
                    val found = LyricsResult("AI · " + Ai.label(context), parsed)
                    val timed = Aligner.maybeAlign(context, track, found) ?: found
                    applyResult(context, track, timed, setPick = false, saveFix = true)
                    if (timed.timed) {
                        "The AI wrote the lyrics and they were timed to the audio — they now follow and glow."
                    } else {
                        "The AI wrote the lyrics and applied them. They have no timestamps yet — " +
                            "call align_lyrics (needs an alignment engine) to make them follow and glow."
                    }
                }
            }
        }
    }

    /* --------------------------------------------------------- helpers */

    /** The lyrics the panel is showing, or the saved AI correction, or null. */
    private fun currentResult(context: Context, track: Track): LyricsResult? =
        LyricsHub.result.value?.takeIf { LyricsHub.track.value?.id == track.id }
            ?: AiFixes.get(context, track.id)

    /**
     * Apply new lyrics: live in the panel when it is open (and invalidate the
     * fetch cache); otherwise persist so the next fetch picks them up.
     * [setPick] remembers the source as the user's per-song pick; [saveFix]
     * stores them as the song's AI-corrected lyrics.
     */
    private suspend fun applyResult(
        context: Context,
        track: Track,
        res: LyricsResult,
        setPick: Boolean,
        saveFix: Boolean = false,
    ) {
        if (setPick) {
            LyricPicks.set(context, track.id, res.source)
            AiFixes.clear(context, track.id)
        }
        if (saveFix) {
            AiFixes.set(context, track.id, res.source, res.lines)
        }
        LyricsRepository.invalidate(track.id)
        val live = LyricsHub.applyResult
        if (live != null && LyricsHub.panelOpen.value) {
            withContext(Dispatchers.Main) { live(res) }
        }
    }

    /** Parse the text tool protocol: lines like `TOOL: name {"arg": 1}`. */
    internal fun parseTextToolCalls(text: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (line in text.lines()) {
            val t = line.trim()
            if (!t.startsWith("TOOL:", ignoreCase = true)) continue
            val rest = t.substring(5).trim()
            if (rest.isEmpty()) continue
            val name = rest.substringBefore(' ').trim()
            val args = rest.substringAfter(' ', "").trim().ifBlank { "{}" }
            if (name.isNotBlank()) out += name to args
        }
        return out
    }
}
