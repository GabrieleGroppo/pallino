package me.pallino.data.ai.remote

import me.pallino.data.ai.remote.CloudAiApi.Reply
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One exchange with an AI service, and what the status of its answer means: alike for all of them. */
internal class AiHttp(private val transport: HttpTransport, private val io: CoroutineDispatcher) {
    /**
     * Sends [body] (none: a GET) to [url] with the key in the header [auth], never in the address, so it isn't in logs of
     * URLs. [read] takes the text out of a good answer; [badKey] knows a refused key that doesn't come as a 401 or 403.
     */
    suspend fun send(
        url: String,
        auth: Pair<String, String>,
        body: JSONObject? = null,
        badKey: (HttpResponse) -> Boolean = { false },
        read: (JSONObject) -> String?,
    ): Reply = withContext(io) {
        val headers = buildMap {
            put("Accept", "application/json")
            put(auth.first, auth.second)
            if (body != null) put("Content-Type", "application/json")
        }
        val response = try {
            transport.send(HttpRequest(if (body == null) "GET" else "POST", url, headers, body?.toString()))
        } catch (_: IOException) {
            return@withContext Reply.Offline
        }
        when {
            // not the API's JSON: something between the phone and the service answered
            response.status in 200..299 -> runCatching { Reply.Ok(read(JSONObject(response.body))) }.getOrElse { Reply.Failed(response.status) }
            response.status == 401 || response.status == 403 || badKey(response) -> Reply.KeyRejected
            response.status == 402 -> Reply.NoCredit
            response.status == 429 -> Reply.RateLimited
            else -> Reply.Failed(response.status)
        }
    }
}
