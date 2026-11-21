package com.gabriele.pallino.data.keys.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.keys.KeyRefusal
import com.gabriele.pallino.data.keys.KeyResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson

/** [ApiKeysApi] over HTTP, as JSON. */
internal class HttpApiKeysApi(private val http: CloudHttp) : ApiKeysApi {
    override suspend fun list(server: String, token: String) =
        answer { errorFor -> http.call(server, "GET", "/v1/keys", token, errorFor = errorFor) { CloudJson.decodeFromString<List<KeyDto>>(it) } }

    override suspend fun create(server: String, token: String, request: CreateKeyDto) =
        answer { errorFor -> http.call(server, "POST", "/v1/keys", token, CloudJson.encodeToString(request), errorFor) {
            // a key made without its secret is of no use: an answer that can't be read
            CloudJson.decodeFromString<KeyDto>(it).also { k -> require(!k.secret.isNullOrEmpty()) }
        } }

    override suspend fun edit(server: String, token: String, id: String, request: EditKeyDto) =
        answer { errorFor -> http.call(server, "PATCH", "/v1/keys/$id", token, CloudJson.encodeToString(request), errorFor) {
            CloudJson.decodeFromString<KeyDto>(it)
        } }

    override suspend fun revoke(server: String, token: String, id: String) =
        answer { errorFor -> http.call(server, "DELETE", "/v1/keys/$id", token, errorFor = errorFor) { } }

    /** [call], with what the account refused (API.md, «Chiavi API») read as an answer of its own. */
    private suspend fun <T> answer(call: suspend (errorFor: (Int, String?) -> CloudError?) -> CloudResult<T>): CloudResult<KeyResult<T>> {
        var refused: KeyRefusal? = null
        val result = call { status, code -> refusalOf(status, code)?.let { refused = it; CloudError.Rejected(it.name) } }
        return when (result) {
            is CloudResult.Ok -> CloudResult.Ok(KeyResult.Done(result.value))
            is CloudResult.Failed -> refused?.let { CloudResult.Ok(KeyResult.Refused(it)) } ?: result
        }
    }

    private companion object {
        fun refusalOf(status: Int, code: String?): KeyRefusal? = when {
            // the password asked again, not the session: a 401 `unauthorized` is an ended session, renewed as always
            status == 401 && code == "invalid_credentials" -> KeyRefusal.WrongPassword
            status == 404 -> KeyRefusal.NotFound
            status == 409 && code == "too_many_keys" -> KeyRefusal.TooManyKeys
            status == 503 -> KeyRefusal.NotAvailable
            else -> null
        }
    }
}
