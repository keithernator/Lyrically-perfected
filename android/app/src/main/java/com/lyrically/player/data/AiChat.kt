package com.lyrically.player.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The in-app AI chat (opened from the floating ✨ bubble). Session history
 * lives in [messages] as Compose state; the model is the configured FreeAI
 * default (Settings → AI assistant).
 *
 * The assistant can USE TOOLS (AiTools.kt): when the lyrics don't follow or
 * glow it inspects the current song, searches timed sources, force-aligns or
 * transcribes them, and nudges the timing offset — reporting what it did in
 * the transcript as 🔧 tool notes. Native OpenAI function calling is tried
 * first; if the endpoint/model rejects it, the chat retries without tools and
 * the model uses the text protocol `TOOL: name {json}` instead.
 */
object AiChat {

    /** One chat line. role: "user" | "assistant" | "tool" (a 🔧 tool note). */
    data class Msg(val role: String, val text: String)

    /** Session transcript shown in the chat sheet. */
    val messages = mutableStateListOf<Msg>()

    /** True while a request is in flight. */
    val busy = mutableStateOf(false)

    private const val MAX_ROUNDS = 3

    private const val SYSTEM_PROMPT =
        "You are the AI assistant inside Lyrically, a music player app. Be brief, warm and practical. " +
            "You have tools to inspect and FIX the current song's lyrics. When the user says the lyrics " +
            "don't follow or glow (or asks you to fix their timing): first call get_lyrics_status, then " +
            "find_timed_lyrics; if that finds nothing timed, call align_lyrics; if there are no lyrics at " +
            "all, call find_lyrics_ai and then align_lyrics. set_timing_offset nudges lyrics that run " +
            "early or late (positive = lyrics later). Only claim something was done if the tool result " +
            "says so; then answer in one or two plain sentences. If native tool calling is unavailable, " +
            "request tools by writing a line exactly like: TOOL: tool_name {\"arg\": 1} and stop."

    fun clear() {
        messages.clear()
    }

    /**
     * Send one user message and run the tool loop. The final assistant answer
     * (or a coded error) is returned; the transcript is updated as it goes.
     */
    suspend fun send(context: Context, userText: String): Ai.Result<String> = withContext(Dispatchers.IO) {
        messages.add(Msg("user", userText))
        busy.value = true
        try {
            // history: the last 12 user/assistant lines for context
            fun historyJson(): JSONArray = JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", SYSTEM_PROMPT) })
                val hist = messages.filter { it.role == "user" || it.role == "assistant" }.takeLast(12)
                for (m in hist) {
                    put(JSONObject().apply {
                        put("role", if (m.role == "user") "user" else "assistant")
                        put("content", m.text)
                    })
                }
            }

            var toolsNative = true
            var convo = historyJson()
            var rounds = 0
            while (true) {
                val res = Ai.complete(context, convo, if (toolsNative) AiTools.definitionsJson() else null)
                if (res is Ai.Result.Err) {
                    // The endpoint/model may reject the tools parameter — retry
                    // once without it and use the text protocol instead.
                    val code = res.code
                    val toolsRejected = code.startsWith("AI-HTTP-4") && toolsNative
                    if (toolsRejected) {
                        toolsNative = false
                        convo = historyJson()
                        continue
                    }
                    messages.add(Msg("assistant", "⚠ " + res.code + ": " + res.message))
                    return@withContext res
                }
                val completion = (res as Ai.Result.Ok).value
                val textCalls = if (toolsNative && completion.toolCalls.isNotEmpty()) {
                    emptyList()
                } else {
                    AiTools.parseTextToolCalls(completion.content)
                }

                when {
                    // native tool calls
                    toolsNative && completion.toolCalls.isNotEmpty() && rounds < MAX_ROUNDS -> {
                        rounds++
                        convo.put(JSONObject().apply {
                            put("role", "assistant")
                            if (completion.content.isBlank()) put("content", JSONObject.NULL)
                            else put("content", completion.content)
                            put("tool_calls", JSONArray().apply {
                                for (c in completion.toolCalls) {
                                    put(JSONObject().apply {
                                        put("id", c.id)
                                        put("type", "function")
                                        put("function", JSONObject().apply {
                                            put("name", c.name)
                                            put("arguments", c.args)
                                        })
                                    })
                                }
                            })
                        })
                        for (c in completion.toolCalls) {
                            val result = AiTools.execute(context, c.name, c.args)
                            messages.add(Msg("tool", "🔧 ${c.name} → $result"))
                            convo.put(JSONObject().apply {
                                put("role", "tool")
                                put("tool_call_id", c.id)
                                put("content", result)
                            })
                        }
                    }
                    // text-protocol tool calls
                    textCalls.isNotEmpty() && rounds < MAX_ROUNDS -> {
                        rounds++
                        val sb = StringBuilder("TOOL RESULTS:\n")
                        for ((name, args) in textCalls) {
                            val result = AiTools.execute(context, name, args)
                            messages.add(Msg("tool", "🔧 $name → $result"))
                            sb.append(name).append(" → ").append(result).append('\n')
                        }
                        if (completion.content.isNotBlank()) {
                            convo.put(JSONObject().apply {
                                put("role", "assistant"); put("content", completion.content)
                            })
                        }
                        convo.put(JSONObject().apply { put("role", "user"); put("content", sb.toString()) })
                    }
                    // final answer (or round budget spent)
                    else -> {
                        var answer = completion.content
                        if ((completion.toolCalls.isNotEmpty() || textCalls.isNotEmpty()) && rounds >= MAX_ROUNDS) {
                            answer = (answer + "\n(I stopped after " + MAX_ROUNDS + " tool rounds.)").trim()
                        }
                        if (answer.isBlank()) answer = "The AI returned an empty answer (AI-EMPTY)."
                        messages.add(Msg("assistant", answer))
                        return@withContext Ai.Result.Ok(answer)
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable: the tool loop always returns")
        } finally {
            busy.value = false
        }
    }
}
