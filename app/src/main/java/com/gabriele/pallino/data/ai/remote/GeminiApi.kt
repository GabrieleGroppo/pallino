package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpTransport
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The Gemini API of Google AI Studio (v1beta), with the user's key. The key goes in a header, never in the address,
 * so it isn't in logs of URLs.
 */
internal class GeminiApi(private val transport: HttpTransport, private val io: CoroutineDispatcher = Dispatchers.IO) {
    /** What an exchange came to. */
    sealed interface Reply {
        data class Ok(val body: JSONObject) : Reply
        data object KeyRejected : Reply
        data object RateLimited : Reply
        data object Offline : Reply
        data class Failed(val status: Int) : Reply
    }

    /** The model's description: answers only to a key that may use it. Carries nothing of the user's. */
    suspend fun checkKey(key: String): Reply = call(key, "GET", "models/$MODEL", null)

    suspend fun generate(key: String, request: JSONObject): Reply = call(key, "POST", "models/$MODEL:generateContent", request)

    private suspend fun call(key: String, method: String, path: String, body: JSONObject?): Reply = withContext(io) {
        val headers = buildMap {
            put("Accept", "application/json")
            put("x-goog-api-key", key)
            if (body != null) put("Content-Type", "application/json")
        }
        val response = try {
            transport.send(HttpRequest(method, "$BASE/$path", headers, body?.toString()))
        } catch (_: IOException) {
            return@withContext Reply.Offline
        }
        when (response.status) {
            in 200..299 -> runCatching { Reply.Ok(JSONObject(response.body)) }.getOrElse { Reply.Failed(response.status) }
            401, 403 -> Reply.KeyRejected
            // a key that is wrong, expired or deleted: 400 INVALID_ARGUMENT with this reason
            400 -> if ("API_KEY_INVALID" in response.body) Reply.KeyRejected else Reply.Failed(400)
            429 -> Reply.RateLimited
            else -> Reply.Failed(response.status)
        }
    }

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"

        /**
         * Gemini 3.5 Flash-Lite: stable, the fastest and cheapest of the 3.5 models, with a free tier, JSON Schema
         * output and minimal thinking by default; what Google suggests to new projects with 3.8 Flash. Chosen on
         * 2026-11-02 for task extraction.
         */
        const val MODEL = "gemini-3.5-flash-lite"
    }
}
