package com.lyrically.player.data

import android.content.Context
import com.lyrically.player.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * AI assistance over any OpenAI-compatible chat-completions endpoint.
 *
 * Defaults to FreeAI (https://www.freeai.com/api/v1, model auto/coding:free).
 * The built-in key ships inside the build when CI provides it (as an encrypted
 * repository secret — never in this repository's source); the user can point
 * the app at any other compatible endpoint and key in Settings → AI assistant.
 *
 * Used to help find missing lyrics, correct them and check them, and to fix
 * misspelled search queries. Every failure comes back as a coded error that
 * the UI surfaces — nothing fails silently.
 */
object Ai {

    const val DEFAULT_BASE = "https://www.freeai.com/api/v1"
    const val DEFAULT_MODEL = "auto/coding:free"

    /** Coded result — every failure carries a code the UI can show. */
    sealed class Result<out T> {
        data class Ok<T>(val value: T) : Result<T>()
        data class Err(val code: String, val message: String) : Result<Nothing>()
    }

    /** Answer to "do these lyrics belong to this song?". */
    data class Verdict(val match: String, val notes: String)

    /* ------------------------------------------------- configuration */

    fun base(context: Context): String =
        Settings.aiBase(context).ifBlank { DEFAULT_BASE }.trim().trimEnd('/')

    fun model(context: Context): String =
        Settings.aiModel(context).ifBlank { DEFAULT_MODEL }.trim()

    fun key(context: Context): String =
        Settings.aiKey(context).ifBlank { BuildConfig.FREEAI_API_KEY }.trim()

    /** True when AI help is switched on and a key exists (built-in or user's). */
    fun available(context: Context): Boolean =
        Settings.aiHelpEnabled(context) && key(context).isNotBlank()

    /** Short provider label for "Source:" lines and toasts. */
    fun label(context: Context): String =
        if (base(context).contains("freeai.com")) "FreeAI" else "AI"

    /* ------------------------------------------------- tasks */

    /**
     * Search help: the lyric text of the song, from the model's knowledge.
     * Returns plain lyric text (no timestamps) or a coded error.
     */
    suspend fun findLyrics(context: Context, track: Track): Result<String> {
        val system = "You are a lyrics database assistant. Answer with only the lyric text."
        val user = "Give me the complete lyrics of the song \"${track.title}\" by \"${track.artist}\"" +
            (if (track.album.isNotBlank()) " from the album \"${track.album}\"" else "") +
            ". Output only the lyric lines, in order, with no title, no commentary and no translation. " +
            "If you do not know this exact song, reply with exactly: NOTFOUND"
        return when (val r = chat(context, system, user, 1600)) {
            is Result.Err -> r
            is Result.Ok -> {
                val text = cleanLyrics(r.value)
                when {
                    text.isBlank() -> Result.Err("AI-EMPTY", "AI returned no lyrics")
                    text.uppercase().contains("NOTFOUND") ->
                        Result.Err("AI-NOLYRICS", "AI doesn't know this song's lyrics")
                    looksLikeRefusal(text) -> Result.Err("AI-REFUSED", "AI declined to answer")
                    text.lines().size < 2 -> Result.Err("AI-SHORT", "AI answer was too short to be lyrics")
                    else -> Result.Ok(text)
                }
            }
        }
    }

    /**
     * Correct lyrics: fixes typos, punctuation and line-break errors without
     * adding, removing or reordering lines.
     */
    suspend fun correctLyrics(context: Context, track: Track, lyrics: String): Result<String> {
        val system = "You are a meticulous lyrics editor. Answer with only the corrected lyric text."
        val user = "Fix any typos, punctuation and line-break errors in these lyrics of " +
            "\"${track.title}\" by \"${track.artist}\". Keep the exact same lines in the same order — " +
            "do not add, remove, merge or translate lines. Output only the corrected lyrics.\n\n" +
            lyrics.take(6_000)
        return when (val r = chat(context, system, user, 1600)) {
            is Result.Err -> r
            is Result.Ok -> {
                val text = cleanLyrics(r.value)
                when {
                    text.isBlank() -> Result.Err("AI-EMPTY", "AI returned nothing")
                    looksLikeRefusal(text) -> Result.Err("AI-REFUSED", "AI declined to answer")
                    else -> Result.Ok(text)
                }
            }
        }
    }

    /**
     * Check lyrics: does this text actually belong to this song? Answers
     * MATCH / MISMATCH / UNSURE plus one or two short sentences.
     */
    suspend fun checkLyrics(context: Context, track: Track, lyrics: String): Result<Verdict> {
        val system = "You are a music fact-checker. Be brief and literal."
        val user = "Do these lyrics belong to the song \"${track.title}\" by \"${track.artist}\"? " +
            "Answer in exactly this format:\nVERDICT: MATCH or MISMATCH or UNSURE\n" +
            "NOTES: one or two short sentences.\n\nLyrics:\n" + lyrics.take(4_000)
        return when (val r = chat(context, system, user, 300)) {
            is Result.Err -> r
            is Result.Ok -> Result.Ok(parseVerdict(r.value))
        }
    }

    /** Search help: fix a misspelled song query ("blinding lihts" → "blinding lights"). */
    suspend fun fixQuery(context: Context, query: String): Result<String> {
        val system = "You correct song search queries. Answer with only the corrected query."
        val user = "Fix the spelling and spacing of this music search query. Output only the corrected " +
            "query text — no quotes, no explanation. If it is already correct, output it unchanged.\n\nQuery: $query"
        return when (val r = chat(context, system, user, 120)) {
            is Result.Err -> r
            is Result.Ok -> {
                val q = cleanQuery(r.value)
                if (q.isBlank()) Result.Err("AI-EMPTY", "AI returned nothing") else Result.Ok(q)
            }
        }
    }

    /* ------------------------------------------------- chat completion */

    /** One native tool call requested by the model. */
    data class ToolCall(val id: String, val name: String, val args: String)

    /** A full completion: the assistant text and any tool calls it requested. */
    data class Completion(val content: String, val toolCalls: List<ToolCall>)

    /**
     * Full chat completion over an OpenAI-compatible endpoint, with optional
     * native tool calling. The assistant message (content + tool_calls) or a
     * coded error — callers decide whether to retry without tools.
     */
    suspend fun complete(
        context: Context,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int = 800,
    ): Result<Completion> =
        withContext(Dispatchers.IO) {
            val k = key(context)
            if (k.isBlank()) {
                return@withContext Result.Err("AI-KEY", "No AI key — add one in Settings")
            }
            val body = JSONObject().apply {
                put("model", model(context))
                put("messages", messages)
                if (tools != null) put("tools", tools)
                put("max_tokens", maxTokens)
                put("stream", false)
            }
            try {
                val conn = URL("${base(context)}/chat/completions").openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.connectTimeout = 20_000
                    conn.readTimeout = 90_000
                    conn.setRequestProperty("Authorization", "Bearer $k")
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                    if (code !in 200..299) {
                        val msg = runCatching {
                            JSONObject(text).optJSONObject("error")?.optString("message", "")
                        }.getOrNull().orEmpty()
                        return@withContext Result.Err(
                            "AI-HTTP-$code",
                            msg.ifBlank { "AI request failed (HTTP $code)" },
                        )
                    }
                    val message = runCatching {
                        JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")
                    }.getOrNull()
                        ?: return@withContext Result.Err("AI-PARSE", "AI answer had no message")
                    // Android's org.json turns a JSON null content into the
                    // literal string "null" — models do send null content
                    // alongside tool_calls, so treat it as blank.
                    val rawContent = message.optString("content", "").trim()
                    Result.Ok(
                        Completion(
                            content = if (rawContent.equals("null", ignoreCase = true)) "" else rawContent,
                            toolCalls = extractToolCalls(message),
                        )
                    )
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                Result.Err("AI-NET", "Couldn't reach the AI service — check your connection")
            }
        }

    /** One non-streaming chat completion; the assistant text or a coded error. */
    suspend fun chat(context: Context, system: String, user: String, maxTokens: Int): Result<String> {
        val msgs = JSONArray().apply {
            put(JSONObject().apply { put("role", "system"); put("content", system) })
            put(JSONObject().apply { put("role", "user"); put("content", user) })
        }
        return when (val r = complete(context, msgs, null, maxTokens)) {
            is Result.Err -> r
            is Result.Ok ->
                if (r.value.content.isBlank()) Result.Err("AI-EMPTY", "AI returned an empty answer")
                else Result.Ok(r.value.content)
        }
    }

    /** Native `tool_calls` out of an assistant message (OpenAI format). */
    internal fun extractToolCalls(message: JSONObject): List<ToolCall> {
        val arr = message.optJSONArray("tool_calls") ?: return emptyList()
        val out = ArrayList<ToolCall>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val fn = o.optJSONObject("function") ?: continue
            val name = fn.optString("name", "").trim()
            if (name.isBlank()) continue
            out += ToolCall(o.optString("id", "call_$i"), name, fn.optString("arguments", "{}"))
        }
        return out
    }

    /* ------------------------------------------------- pure helpers (tested) */

    /** Strip markdown fences and preambles the models like to add. */
    internal fun cleanLyrics(raw: String): String {
        var t = raw.trim()
        if (t.startsWith("```")) {
            t = t.removePrefix("```").removePrefix("text").removePrefix("lrc")
            val end = t.lastIndexOf("```")
            if (end >= 0) t = t.substring(0, end)
        }
        val lines = t.lines().map { it.trim() }.toMutableList()
        while (lines.isNotEmpty() && isPreamble(lines.first())) lines.removeAt(0)
        while (lines.isNotEmpty() && isPreamble(lines.last())) lines.removeAt(lines.lastIndex)
        return lines.joinToString("\n").trim()
    }

    internal fun isPreamble(line: String): Boolean {
        val l = line.trim().lowercase()
        if (l.isEmpty()) return false
        return (l.endsWith(":") && l.length < 60) ||
            l.startsWith("here are the lyrics") || l.startsWith("here is the lyric") ||
            l.startsWith("these are the lyrics") || l.startsWith("lyrics:") ||
            l.startsWith("sure") || l.startsWith("certainly") ||
            l.startsWith("i'm sorry") || l.startsWith("i am sorry")
    }

    internal fun looksLikeRefusal(s: String): Boolean {
        val u = s.lowercase()
        return u.startsWith("i'm sorry") || u.startsWith("i am sorry") ||
            u.contains("i can't provide") || u.contains("i cannot provide") ||
            u.contains("i can't help with") || u.contains("cannot assist")
    }

    internal fun cleanQuery(raw: String): String {
        var t = raw.trim().lines().firstOrNull()?.trim().orEmpty()
        t = t.removeSurrounding("\"").removeSurrounding("\u201c", "\u201d").removeSurrounding("'")
        t = t.removePrefix("Query:").removePrefix("query:").trim()
        return t
    }

    internal fun parseVerdict(raw: String): Verdict {
        var match = "UNSURE"
        val notes = StringBuilder()
        for (line in raw.lines()) {
            val t = line.trim()
            val u = t.uppercase()
            when {
                u.startsWith("VERDICT") -> {
                    match = when {
                        u.contains("MISMATCH") -> "MISMATCH"
                        u.contains("MATCH") -> "MATCH"
                        else -> "UNSURE"
                    }
                }
                u.startsWith("NOTES") -> notes.append(t.substringAfter(":").trim())
                t.isNotEmpty() && notes.isNotEmpty() -> notes.append(" ").append(t)
            }
        }
        val note = notes.toString().trim().ifBlank { "The AI didn't add notes." }
        return Verdict(match, note)
    }
}
