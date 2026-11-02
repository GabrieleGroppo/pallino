package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.TaskExtractionProtocol
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.ai.local.AiKeyVault
import com.gabriele.pallino.data.remote.HttpTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * [AiEngine.Cloud]: the steps the user delegated, on Gemini with their Google AI Studio key. Tasks come with every
 * field Pallino keeps ([TaskExtractionProtocol.Full]), the answer checked like the phone's.
 */
class GeminiAiProvider internal constructor(
    private val vault: AiKeyVault,
    private val api: GeminiApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AiProvider {
    constructor(vault: AiKeyVault, transport: HttpTransport) : this(vault, GeminiApi(transport))

    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
        if (engine != AiEngine.Cloud) return AiExtraction.Unavailable
        if (request.text.toByteArray(Charsets.UTF_8).size > MAX_INPUT_BYTES) return AiExtraction.InputTooLong(MAX_INPUT_BYTES)
        val key = withContext(io) { vault.load() } ?: return AiExtraction.KeyMissing
        return when (val reply = api.generate(key, body(TaskExtractionProtocol.Full.input(request)))) {
            is GeminiApi.Reply.Ok -> answer(reply.body)
                ?.let { runCatching { AiExtraction.Success(TaskExtractionProtocol.Full.parse(it, request)) }.getOrNull() }
                ?: AiExtraction.InvalidResponse
            GeminiApi.Reply.KeyRejected -> AiExtraction.KeyRejected
            GeminiApi.Reply.RateLimited -> AiExtraction.RateLimited
            GeminiApi.Reply.Offline -> AiExtraction.Offline
            is GeminiApi.Reply.Failed -> AiExtraction.Failed
        }
    }

    private fun body(input: String): JSONObject {
        fun content(text: String) = JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))
        return JSONObject()
            .put("systemInstruction", content(TaskExtractionProtocol.Full.SYSTEM))
            .put("contents", JSONArray().put(content(input).put("role", "user")))
            .put("generationConfig", JSONObject()
                // Gemini 3 keeps its default temperature: lower ones are advised against. JSON mode, without a
                // responseJsonSchema: one with the protocol's 14 fields is over what Gemini can constrain to (it answers
                // 400 INVALID_ARGUMENT from about 7 fields up, on 2026-11-02); the prompt and the strict parse hold
                // the format instead.
                .put("responseMimeType", "application/json")
                .put("maxOutputTokens", MAX_OUTPUT_TOKENS)
                // LOW put a subtask under the wrong task in 2 runs of 3 on the device; MEDIUM in 1 of 5, ~1 s more
                .put("thinkingConfig", JSONObject().put("thinkingLevel", "MEDIUM")))
    }

    /** The text of the first candidate, if it ended normally; thoughts, when sent, are left out. */
    private fun answer(body: JSONObject): String? {
        val candidate = body.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        if (candidate.optString("finishReason", "STOP") != "STOP") return null
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: return null
        val text = (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }
            .filter { !it.optBoolean("thought") }
            .joinToString("") { it.optString("text") }
        return text.takeIf { it.isNotBlank() }
    }

    internal companion object {
        /** Far more than the phone takes, still a bounded request on the user's quota. */
        const val MAX_INPUT_BYTES = 60_000
        /** 30 tasks with every field, and the thinking, which counts too. */
        const val MAX_OUTPUT_TOKENS = 16_384
    }
}
