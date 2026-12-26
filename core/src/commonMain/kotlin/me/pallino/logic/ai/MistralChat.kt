package me.pallino.logic.ai

/**
 * The API of Mistral AI (v1, chat completions), with the user's key: its addresses, what is asked and what is read in an
 * answer. The host makes the exchange (HttpURLConnection, fetch) and reads its status with [AiStatus].
 */
object MistralChat {
    const val BASE = "https://api.mistral.ai/v1"

    /**
     * Mistral Small 4: generally available, reads text and pictures and answers in JSON. Chosen on 2026-12-21 by asking
     * the models Pallino's own questions: Ministral 3 (3B, 8B, 14B) costs little less and got days wrong ("entro
     * venerdì", "wednesday"), and Mistral 5 Nano, in preview, always thinks and took up to 14 seconds.
     */
    const val MODEL = "mistral-small-2603"

    /** A GET of the model's description: answers only to a key that may use it. Carries nothing of the user's. */
    const val KEY_CHECK = "$BASE/models/$MODEL"

    /** Where a [question] is posted. */
    const val QUESTIONS = "$BASE/chat/completions"

    /** The header with the [key], never in the address, so it isn't in logs of URLs. */
    fun authorization(key: String): Pair<String, String> = "Authorization" to "Bearer $key"

    /**
     * The body that asks to do [system] on [input], in at most [maxTokens]: for JSON, or plain text without [json].
     * [jpeg] is a picture to read, in base64.
     */
    fun question(system: String, input: String, maxTokens: Int, json: Boolean = true, jpeg: String? = null): String {
        fun message(role: String, content: Any) = mapOf("role" to role, "content" to content)
        val content: Any = if (jpeg == null) input else listOf(
            mapOf("type" to "image_url", "image_url" to "data:image/jpeg;base64,$jpeg"),
            mapOf("type" to "text", "text" to input),
        )
        return Json.write(
            mapOf(
                "model" to MODEL,
                "messages" to listOf(message("system", system), message("user", content)),
                "max_tokens" to maxTokens,
                // reading what is written, not inventing: the same answer for the same note
                "temperature" to 0,
                // this model thinks at length or not at all: not at all, as the answer is wanted while the user waits
                "reasoning_effort" to "none",
                // JSON mode asks for the word JSON in the prompt, which the protocols have
                "response_format" to mapOf("type" to if (json) "json_object" else "text"),
            ),
        )
    }

    /**
     * The text of the first choice in [body], null if it didn't end by itself or there is none. It comes as text, or in
     * chunks when there are thoughts too. Throws [IllegalArgumentException] when [body] isn't the API's JSON: something
     * between the device and the service answered.
     */
    fun answer(body: String): String? {
        val root = Json.read(body) as? Map<*, *> ?: throw IllegalArgumentException("Not an object")
        val choice = (root["choices"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: return null
        if ("finish_reason" in choice && choice["finish_reason"] != "stop") return null
        val message = choice["message"] as? Map<*, *> ?: return null
        return when (val content = message["content"]) {
            null -> ""
            is String -> content
            is List<*> -> content.filterIsInstance<Map<*, *>>().filter { it["type"] == "text" }.joinToString("") { it["text"] as? String ?: "" }
            else -> null
        }
    }
}
