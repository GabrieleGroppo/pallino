package com.gabriele.pallino.data.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * One exchange with Pallino Cloud's API v1 (the pallino-cloud backend): a DTO out as JSON, one back, a bearer token
 * for what is the user's. What the server refuses comes back as a [CloudError]; [errorFor] says what a status and the
 * error's code mean for this call (a 401 `invalid_credentials` is a wrong password, a 401 `unauthorized` an ended
 * session).
 */
class CloudHttp(private val transport: HttpTransport, private val io: CoroutineDispatcher = Dispatchers.IO) {
    suspend fun <T> call(
        server: String,
        method: String,
        path: String,
        token: String? = null,
        body: String? = null,
        errorFor: (status: Int, code: String?) -> CloudError? = { _, _ -> null },
        read: (String) -> T,
    ): CloudResult<T> = withContext(io) {
        val headers = buildMap {
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
            if (token != null) put("Authorization", "Bearer $token")
        }
        val response = try {
            transport.send(HttpRequest(method, server.trimEnd('/') + path, headers, body))
        } catch (_: IOException) {
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        } catch (_: IllegalArgumentException) {
            // not an address at all ("cloud", "http//…")
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        }
        if (response.status in 200..299) {
            try {
                CloudResult.Ok(read(response.body))
            } catch (_: SerializationException) {
                unreadable()
            } catch (_: IllegalArgumentException) {
                // a field that isn't what it says (a time that doesn't parse)
                unreadable()
            }
        } else {
            val error = runCatching { CloudJson.decodeFromString<ErrorDto>(response.body).error }.getOrNull()
            CloudResult.Failed(errorFor(response.status, error?.code) ?: errorOf(response.status, error?.message))
        }
    }

    private fun unreadable() = CloudResult.Failed(CloudError.Rejected("The server's answer couldn't be read"))

    private fun errorOf(status: Int, message: String?): CloudError = when (status) {
        401 -> CloudError.SessionEnded
        429 -> CloudError.TooManyAttempts
        else -> CloudError.Rejected(message ?: "The server answered $status")
    }

    /** `{"error":{"code":"…","message":"…"}}`, what every refusal of the API looks like. */
    @Serializable
    private data class ErrorDto(val error: ErrorBody) {
        @Serializable
        data class ErrorBody(val code: String = "", val message: String)
    }
}

/** The JSON of Pallino Cloud's DTOs: fields the app doesn't know (a newer server) are left out, not refused. */
val CloudJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
