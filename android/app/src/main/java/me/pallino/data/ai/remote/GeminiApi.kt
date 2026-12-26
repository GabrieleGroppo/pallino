package me.pallino.data.ai.remote

import me.pallino.data.remote.HttpTransport
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject

/** The Gemini API of Google AI Studio (v1beta), with the user's key. */
internal class GeminiApi(transport: HttpTransport, io: CoroutineDispatcher = Dispatchers.IO) : CloudAiApi {
    private val http = AiHttp(transport, io)

    override suspend fun checkKey(key: String) = call(key, "models/$MODEL", null)

    override suspend fun ask(key: String, question: AiQuestion) = call(key, "models/$MODEL:generateContent", body(question))

    private suspend fun call(key: String, path: String, body: JSONObject?) = http.send(
        "$BASE/$path", "x-goog-api-key" to key, body?.toString(),
        // a key that is wrong, expired or deleted: 400 INVALID_ARGUMENT with this reason
        badKey = { it.status == 400 && "API_KEY_INVALID" in it.body },
        read = { answer(JSONObject(it)) },
    )

    private fun body(question: AiQuestion): JSONObject {
        fun part(text: String) = JSONObject().put("text", text)
        val parts = JSONArray()
        question.jpeg?.let {
            parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", Base64.getEncoder().encodeToString(it))))
        }
        parts.put(part(question.input))
        // Gemini 3 keeps its default temperature: lower ones are advised against
        val config = JSONObject()
            .put("maxOutputTokens", question.maxTokens)
            // extraction: LOW put a subtask under the wrong task in 2 runs of 3 on the device; MEDIUM in 1 of 5, ~1 s more
            .put("thinkingConfig", JSONObject().put("thinkingLevel", if (question.careful) "MEDIUM" else "LOW"))
        // JSON mode, without a responseJsonSchema: one with the protocol's 14 fields is over what Gemini can constrain to
        // (it answers 400 INVALID_ARGUMENT from about 7 fields up, on 2026-11-02); the prompt and the strict parse hold
        // the format instead
        if (question.json) config.put("responseMimeType", "application/json")
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(part(question.system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
    }

    /** The text of the first candidate, without its thoughts, if it ended by itself. */
    private fun answer(body: JSONObject): String? {
        val candidate = body.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        if (candidate.optString("finishReason", "STOP") != "STOP") return null
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }
            .filter { !it.optBoolean("thought") }
            .joinToString("") { it.optString("text") }
    }

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"

        /**
         * Gemini 3.5 Flash-Lite: stable, the fastest and cheapest of the 3.5 models, with a free tier, JSON output
         * and minimal thinking by default; what Google suggests to new projects with 3.8 Flash. Chosen on
         * 2026-11-02 for task extraction.
         */
        const val MODEL = "gemini-3.5-flash-lite"
    }
}
