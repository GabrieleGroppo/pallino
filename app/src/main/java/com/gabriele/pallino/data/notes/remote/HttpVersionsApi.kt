package com.gabriele.pallino.data.notes.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.notes.NoteVersion
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** [VersionsApi] over HTTP, as JSON. A 404 is an answer (not there), not a failure. */
internal class HttpVersionsApi(private val http: CloudHttp) : VersionsApi {
    override suspend fun list(server: String, token: String, note: String) =
        missingIsNull { e -> http.call(server, "GET", "/v1/notes/$note/versions", token, errorFor = e) { CloudJson.decodeFromString<List<VersionDto>>(it).map { v -> v.toModel() } } }

    override suspend fun read(server: String, token: String, note: String, version: String) =
        missingIsNull { e -> http.call(server, "GET", "/v1/notes/$note/versions/$version", token, errorFor = e) { CloudJson.decodeFromString<VersionDto>(it).toModel() } }

    override suspend fun restore(server: String, token: String, note: String, version: String): CloudResult<Boolean> =
        when (val r = missingIsNull { e -> http.call(server, "POST", "/v1/notes/$note/versions/$version/restore", token, errorFor = e) { true } }) {
            is CloudResult.Ok -> CloudResult.Ok(r.value == true)
            is CloudResult.Failed -> r
        }

    private suspend fun <T> missingIsNull(call: suspend (errorFor: (Int, String?) -> CloudError?) -> CloudResult<T>): CloudResult<T?> {
        var missing = false
        val result = call { status, _ -> if (status == 404) { missing = true; CloudError.Rejected("not found") } else null }
        return when (result) {
            is CloudResult.Ok -> result
            is CloudResult.Failed -> if (missing) CloudResult.Ok(null) else result
        }
    }

    @Serializable private data class AuthorDto(@SerialName("member_id") val memberId: String? = null, val name: String = "")
    @Serializable private data class VersionDto(
        val id: String,
        val title: String = "",
        val body: String? = null,
        val bytes: Long = 0,
        @SerialName("text_updated_at") val textUpdatedAt: String,
        @SerialName("saved_at") val savedAt: String,
        val reason: String = "overwritten",
        val author: AuthorDto? = null,
    ) {
        fun toModel() = NoteVersion(id, title, body, bytes, Instant.parse(textUpdatedAt), Instant.parse(savedAt), reason == "lost",
            author?.name?.ifBlank { null })
    }
}
