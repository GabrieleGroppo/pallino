package com.gabriele.pallino.data.blobs.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.ByteRequest
import com.gabriele.pallino.data.remote.ByteTransport
import com.gabriele.pallino.data.remote.CloudJson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException

/**
 * [BlobApi] over HTTP, the picture as the body. 413 and 415 (and a 400 `hash_mismatch`, a 404 of a space this account
 * isn't in) are refusals of the picture; 401 is the session's, and the rest a failure to try again.
 */
internal class HttpBlobApi(private val transport: ByteTransport, private val io: CoroutineDispatcher = Dispatchers.IO) : BlobApi {
    override suspend fun put(server: String, token: String, space: String, sha256: String, mime: String, bytes: ByteArray): CloudResult<BlobUpload> =
        exchange(ByteRequest("PUT", url(server, space, sha256), mapOf("Authorization" to "Bearer $token", "Content-Type" to mime), bytes)) { status, code, _ ->
            when {
                status in 200..299 -> CloudResult.Ok(BlobUpload.Stored)
                status == 413 || status == 415 || status == 404 || (status == 400 && code == "hash_mismatch") ->
                    CloudResult.Ok(BlobUpload.Refused(code ?: if (status == 404) "not_found" else "status $status"))
                else -> null
            }
        }

    override suspend fun get(server: String, token: String, space: String, sha256: String): CloudResult<ByteArray?> =
        exchange(ByteRequest("GET", url(server, space, sha256), mapOf("Authorization" to "Bearer $token", "Accept" to "image/*"))) { status, _, body ->
            when (status) {
                in 200..299 -> CloudResult.Ok(body)
                404 -> CloudResult.Ok(null)
                else -> null
            }
        }

    private fun url(server: String, space: String, sha256: String) = server.trimEnd('/') + "/v1/spaces/$space/blobs/$sha256"

    /** Sends [request]; [read] says what a status means for this call, null for what every call shares. */
    private suspend fun <T> exchange(request: ByteRequest, read: (status: Int, code: String?, body: ByteArray) -> CloudResult<T>?): CloudResult<T> =
        withContext(io) {
            val response = try {
                transport.send(request)
            } catch (_: IOException) {
                return@withContext CloudResult.Failed(CloudError.Unreachable)
            } catch (_: IllegalArgumentException) {
                return@withContext CloudResult.Failed(CloudError.Unreachable)
            }
            val code = if (response.status >= 400) runCatching { CloudJson.decodeFromString<ErrorDto>(response.body.toString(Charsets.UTF_8)).error.code }.getOrNull() else null
            read(response.status, code, response.body) ?: CloudResult.Failed(
                when (response.status) {
                    401 -> CloudError.SessionEnded
                    429 -> CloudError.TooManyAttempts
                    else -> CloudError.Rejected("The server answered ${response.status}")
                },
            )
        }

    @Serializable private data class ErrorDto(val error: ErrorBody) {
        @Serializable data class ErrorBody(val code: String = "", val message: String = "")
    }
}
