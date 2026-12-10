package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiPrettify
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.data.ai.PhotoTextProtocol
import com.gabriele.pallino.data.ai.TaskExtractionProtocol
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.ai.TaskPrettifyProtocol
import com.gabriele.pallino.data.ai.TaskPrettifyRequest
import com.gabriele.pallino.data.ai.local.AiKeyVault
import com.gabriele.pallino.data.remote.HttpTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * [AiEngine.Cloud]: the steps the user delegated, on Gemini with their Google AI Studio key. Tasks come with every
 * field Pallino keeps ([TaskExtractionProtocol.Full]), the answer checked like the phone's. A photo goes as a JPEG
 * made by [photos] (reduced, without what its camera wrote in it), and its text comes back as Markdown. A task written
 * on Add is tidied with [TaskPrettifyProtocol], checked as on the phone.
 */
class GeminiAiProvider internal constructor(
    private val vault: AiKeyVault,
    private val api: GeminiApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** The photo at a uri as JPEG bytes, or null when it can't be read; none: photos aren't read. */
    private val photos: (suspend (String) -> ByteArray?)? = null,
) : AiProvider {
    constructor(vault: AiKeyVault, transport: HttpTransport, photos: (suspend (String) -> ByteArray?)? = null) :
        this(vault, GeminiApi(transport), photos = photos)

    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
        if (engine != AiEngine.Cloud) return AiExtraction.Unavailable
        if (request.text.toByteArray(Charsets.UTF_8).size > MAX_INPUT_BYTES) return AiExtraction.InputTooLong(MAX_INPUT_BYTES)
        val key = withContext(io) { vault.load() } ?: return AiExtraction.KeyMissing
        return when (val reply = api.generate(key, body(TaskExtractionProtocol.Full.SYSTEM, TaskExtractionProtocol.Full.input(request), MAX_OUTPUT_TOKENS, "MEDIUM"))) {
            is GeminiApi.Reply.Ok -> answer(reply.body)
                ?.let { runCatching { AiExtraction.Success(TaskExtractionProtocol.Full.parse(it, request)) }.getOrNull() }
                ?: AiExtraction.InvalidResponse
            GeminiApi.Reply.KeyRejected -> AiExtraction.KeyRejected
            GeminiApi.Reply.RateLimited -> AiExtraction.RateLimited
            GeminiApi.Reply.Offline -> AiExtraction.Offline
            is GeminiApi.Reply.Failed -> AiExtraction.Failed
        }
    }

    override suspend fun prettifyTask(engine: AiEngine, request: TaskPrettifyRequest): AiPrettify {
        if (engine != AiEngine.Cloud) return AiPrettify.Unavailable
        if (request.written.toByteArray(Charsets.UTF_8).size > TaskPrettifyProtocol.MAX_INPUT_BYTES) {
            return AiPrettify.InputTooLong(TaskPrettifyProtocol.MAX_INPUT_BYTES)
        }
        val key = withContext(io) { vault.load() } ?: return AiPrettify.KeyMissing
        // one task: little to think about, and the answer is wanted while Add is still open
        val body = body(TaskPrettifyProtocol.SYSTEM, TaskPrettifyProtocol.input(request), MAX_PRETTIFY_OUTPUT_TOKENS, "LOW")
        return when (val reply = api.generate(key, body)) {
            is GeminiApi.Reply.Ok -> answer(reply.body)
                ?.let { runCatching { AiPrettify.Success(TaskPrettifyProtocol.parse(it, request)) }.getOrNull() }
                ?: AiPrettify.InvalidResponse
            GeminiApi.Reply.KeyRejected -> AiPrettify.KeyRejected
            GeminiApi.Reply.RateLimited -> AiPrettify.RateLimited
            GeminiApi.Reply.Offline -> AiPrettify.Offline
            is GeminiApi.Reply.Failed -> AiPrettify.Failed
        }
    }

    override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading {
        if (engine != AiEngine.Cloud) return PhotoReading.Unavailable
        val jpeg = photos ?: return PhotoReading.Unavailable
        val key = withContext(io) { vault.load() } ?: return PhotoReading.KeyMissing
        val bytes = jpeg(photo) ?: return PhotoReading.Unreadable
        if (bytes.size > MAX_PHOTO_BYTES) return PhotoReading.Unreadable
        return when (val reply = api.generate(key, photoBody(bytes))) {
            is GeminiApi.Reply.Ok -> {
                val candidate = reply.body.optJSONArray("candidates")?.optJSONObject(0)
                when {
                    candidate == null -> PhotoReading.Failed
                    // an answer that ended on its own: its text, or none
                    candidate.optString("finishReason", "STOP") == "STOP" ->
                        PhotoTextProtocol.read(text(candidate))?.let { PhotoReading.Read(it) } ?: PhotoReading.NoText
                    else -> PhotoReading.Failed
                }
            }
            GeminiApi.Reply.KeyRejected -> PhotoReading.KeyRejected
            GeminiApi.Reply.RateLimited -> PhotoReading.RateLimited
            GeminiApi.Reply.Offline -> PhotoReading.Offline
            is GeminiApi.Reply.Failed -> PhotoReading.Failed
        }
    }

    private fun photoBody(jpeg: ByteArray): JSONObject {
        val image = JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", Base64.getEncoder().encodeToString(jpeg)))
        val parts = JSONArray().put(image).put(JSONObject().put("text", PhotoTextProtocol.PROMPT))
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", PhotoTextProtocol.SYSTEM))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject()
                .put("maxOutputTokens", MAX_PHOTO_OUTPUT_TOKENS)
                // copying what is written needs little thought, and a page of handwriting some
                .put("thinkingConfig", JSONObject().put("thinkingLevel", "LOW")))
    }

    /** A request for JSON in [system]'s format about [input], in at most [maxTokens] (the thinking counts too). */
    private fun body(system: String, input: String, maxTokens: Int, thinking: String): JSONObject {
        fun content(text: String) = JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))
        return JSONObject()
            .put("systemInstruction", content(system))
            .put("contents", JSONArray().put(content(input).put("role", "user")))
            .put("generationConfig", JSONObject()
                // Gemini 3 keeps its default temperature: lower ones are advised against. JSON mode, without a
                // responseJsonSchema: one with the protocol's 14 fields is over what Gemini can constrain to (it answers
                // 400 INVALID_ARGUMENT from about 7 fields up, on 2026-11-02); the prompt and the strict parse hold
                // the format instead.
                .put("responseMimeType", "application/json")
                .put("maxOutputTokens", maxTokens)
                // extraction: LOW put a subtask under the wrong task in 2 runs of 3 on the device; MEDIUM in 1 of 5, ~1 s more
                .put("thinkingConfig", JSONObject().put("thinkingLevel", thinking)))
    }

    /** The text of the first candidate, if it ended normally; thoughts, when sent, are left out. */
    private fun answer(body: JSONObject): String? {
        val candidate = body.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        if (candidate.optString("finishReason", "STOP") != "STOP") return null
        return text(candidate).takeIf { it.isNotBlank() }
    }

    /** What [candidate] wrote, without its thoughts. */
    private fun text(candidate: JSONObject): String {
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }
            .filter { !it.optBoolean("thought") }
            .joinToString("") { it.optString("text") }
    }

    internal companion object {
        /** Far more than the phone takes, still a bounded request on the user's quota. */
        const val MAX_INPUT_BYTES = 60_000
        /** 30 tasks with every field, and the thinking, which counts too. */
        const val MAX_OUTPUT_TOKENS = 16_384
        /** One task's reading, and a little thinking. */
        const val MAX_PRETTIFY_OUTPUT_TOKENS = 2_048
        /** A dense page of text, and the thinking. */
        const val MAX_PHOTO_OUTPUT_TOKENS = 8_192
        /** A JPEG of 2048 px is far less; past this a photo isn't sent. */
        const val MAX_PHOTO_BYTES = 6 * 1024 * 1024
    }
}
