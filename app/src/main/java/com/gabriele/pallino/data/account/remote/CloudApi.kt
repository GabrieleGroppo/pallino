package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

/** Pallino Cloud's API v1 (the pallino-cloud backend): JSON, a bearer token for what is the user's. */
class CloudApi(private val transport: HttpTransport, private val io: CoroutineDispatcher = Dispatchers.IO) {
    /** A session: the token to send, when it ends, and whom it is for. */
    data class Session(val token: String, val expiresAt: Instant, val profile: CloudProfile)

    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<Unit> =
        call(server, "POST", "/v1/auth/register", body = JSONObject().put("email", email).put("first_name", firstName)
            .put("last_name", lastName).put("password", password)) { }

    suspend fun login(server: String, email: String, password: String): CloudResult<Session> =
        call(server, "POST", "/v1/auth/login", body = JSONObject().put("email", email).put("password", password), signingIn = true) { o ->
            Session(o.getString("access_token"), Instant.parse(o.getString("expires_at")), profileOf(o.getJSONObject("user")))
        }

    suspend fun logout(server: String, token: String): CloudResult<Unit> = call(server, "POST", "/v1/auth/logout", token) { }

    suspend fun me(server: String, token: String): CloudResult<CloudProfile> = call(server, "GET", "/v1/users/me", token, read = ::profileOf)

    suspend fun updateMe(server: String, token: String, firstName: String, lastName: String): CloudResult<CloudProfile> =
        call(server, "PATCH", "/v1/users/me", token, JSONObject().put("first_name", firstName).put("last_name", lastName), read = ::profileOf)

    private fun profileOf(o: JSONObject) = CloudProfile(o.getString("email"), o.getString("first_name"), o.getString("last_name"))

    private suspend fun <T> call(
        server: String, method: String, path: String, token: String? = null, body: JSONObject? = null, signingIn: Boolean = false,
        read: (JSONObject) -> T,
    ): CloudResult<T> = withContext(io) {
        val headers = buildMap {
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
            if (token != null) put("Authorization", "Bearer $token")
        }
        val response = try {
            transport.send(HttpRequest(method, server.trimEnd('/') + path, headers, body?.toString()))
        } catch (_: IOException) {
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        } catch (_: IllegalArgumentException) {
            // not an address at all ("cloud", "http//…")
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        }
        if (response.status in 200..299) {
            runCatching { CloudResult.Ok(read(if (response.body.isBlank()) JSONObject() else JSONObject(response.body))) }
                .getOrElse { CloudResult.Failed(CloudError.Rejected("The server's answer couldn't be read")) }
        } else {
            CloudResult.Failed(errorOf(response, signingIn))
        }
    }

    private fun errorOf(response: HttpResponse, signingIn: Boolean): CloudError {
        val message = runCatching { JSONObject(response.body).getJSONObject("error").getString("message") }.getOrNull()
        return when (response.status) {
            401 -> if (signingIn) CloudError.WrongCredentials else CloudError.SessionEnded
            409 -> CloudError.EmailTaken
            429 -> CloudError.TooManyAttempts
            else -> CloudError.Rejected(message ?: "The server answered ${response.status}")
        }
    }
}
