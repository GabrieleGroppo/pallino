package me.pallino.data.ai.remote

import me.pallino.data.remote.HttpTransport
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject

/** The API of Mistral AI (v1, chat completions), with the user's key. */
internal class MistralApi(transport: HttpTransport, io: CoroutineDispatcher = Dispatchers.IO) : CloudAiApi {
    private val http = AiHttp(transport, io)

    override suspend fun checkKey(key: String) = call(key, "models/$MODEL", null)

    override suspend fun ask(key: String, question: AiQuestion): CloudAiApi.Reply {
        suspend fun ask(body: JSONObject) = call(key, "chat/completions", body)
        if (!question.note) return ask(body(question))
        // how much Nano thinks can't be told to it, as far as its page says; GLM thinks at least a little
        fun asked(model: String) = body(question).put("model", model).put("max_tokens", question.maxTokens + THINKING_TOKENS)
        val reply = ask(asked(NOTE_MODEL).apply { remove("reasoning_effort") })
        val nothing = reply is CloudAiApi.Reply.Failed || reply is CloudAiApi.Reply.Ok && reply.text == null
        return if (nothing) ask(asked(NOTE_FALLBACK).put("reasoning_effort", "low")) else reply
    }

    private suspend fun call(key: String, path: String, body: JSONObject?) =
        http.send("$BASE/$path", "Authorization" to "Bearer $key", body, read = ::answer)

    private fun body(question: AiQuestion): JSONObject {
        fun message(role: String, content: Any) = JSONObject().put("role", role).put("content", content)
        val content: Any = question.jpeg?.let { jpeg ->
            JSONArray()
                .put(JSONObject().put("type", "image_url").put("image_url", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg)))
                .put(JSONObject().put("type", "text").put("text", question.input))
        } ?: question.input
        return JSONObject()
            .put("model", MODEL)
            .put("messages", JSONArray().put(message("system", question.system)).put(message("user", content)))
            .put("max_tokens", question.maxTokens)
            // reading what is written, not inventing: the same answer for the same note
            .put("temperature", 0)
            // this model thinks at length or not at all (AiQuestion.careful has no middle here): not at all, as the
            // answer is wanted while the user waits
            .put("reasoning_effort", "none")
            // JSON mode asks for the word JSON in the prompt, which the protocols have
            .put("response_format", JSONObject().put("type", if (question.json) "json_object" else "text"))
    }

    /** The text of the first choice, if it ended by itself. It comes as text, or in chunks when there are thoughts too. */
    private fun answer(body: JSONObject): String? {
        val choice = body.optJSONArray("choices")?.optJSONObject(0) ?: return null
        if (choice.optString("finish_reason", "stop") != "stop") return null
        val message = choice.optJSONObject("message") ?: return null
        val chunks = message.optJSONArray("content") ?: return if (message.isNull("content")) "" else message.optString("content")
        return (0 until chunks.length()).mapNotNull { chunks.optJSONObject(it) }
            .filter { it.optString("type") == "text" }
            .joinToString("") { it.optString("text") }
    }

    companion object {
        const val BASE = "https://api.mistral.ai/v1"

        /**
         * Mistral Small 4: generally available, reads text and pictures and answers in JSON. Chosen on 2026-12-21 by asking
         * the models Pallino's own questions: Ministral 3 (3B, 8B, 14B) costs little less and got days wrong ("entro
         * venerdì", "wednesday"), and Mistral 5 Nano, in preview, always thinks and took up to 14 seconds.
         */
        const val MODEL = "mistral-small-2603"

        /** Mistral 5 Nano, for the notes, as on the web: quick and cheap on long texts. In public preview since 2026-12-17. */
        const val NOTE_MODEL = "mistral-5-nano"

        /** Where Nano isn't there (a preview may go), or stops halfway: GLM 5.3 Flash of Z.ai, on Mistral's API with the same key. */
        const val NOTE_FALLBACK = "zai-glm-5-3-flash"

        /** They may think before they answer, and what they think counts in the tokens: room for it. */
        const val THINKING_TOKENS = 8_192
    }
}
