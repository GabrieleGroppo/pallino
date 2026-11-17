package com.gabriele.pallino.data.sharing.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import com.gabriele.pallino.data.sharing.Invitation
import com.gabriele.pallino.data.sharing.InvitationPreview
import com.gabriele.pallino.data.sharing.SharingRefusal
import com.gabriele.pallino.data.sharing.SharingResult
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** [SharingApi] over HTTP, as JSON. */
internal class HttpSharingApi(private val http: CloudHttp) : SharingApi {
    override suspend fun invite(server: String, token: String, space: String) =
        answer { errorFor -> http.call(server, "POST", "/v1/spaces/$space/invitations", token, errorFor = errorFor) {
            CloudJson.decodeFromString<InvitationDto>(it).let { i -> Invitation(i.link, Instant.parse(i.expiresAt)) }
        } }

    override suspend fun preview(server: String, token: String, secret: String) =
        answer { errorFor -> http.call(server, "POST", "/v1/invitations/preview", token, CloudJson.encodeToString(TokenDto(secret)), errorFor) {
            CloudJson.decodeFromString<PreviewDto>(it).let { p ->
                InvitationPreview(p.spaceName, p.owner.name.ifBlank { p.owner.username }, p.members, Instant.parse(p.expiresAt), p.server)
            }
        } }

    override suspend fun accept(server: String, token: String, secret: String, name: String) =
        answer { errorFor -> http.call(server, "POST", "/v1/invitations/accept", token,
            CloudJson.encodeToString(AcceptDto(secret, name.trim().ifEmpty { null })), errorFor) { } }

    override suspend fun removeMember(server: String, token: String, space: String, member: String) =
        answer { errorFor -> http.call(server, "DELETE", "/v1/spaces/$space/members/$member", token, errorFor = errorFor) { } }

    override suspend fun renameMember(server: String, token: String, space: String, member: String, name: String) =
        answer { errorFor -> http.call(server, "PATCH", "/v1/spaces/$space/members/$member", token, CloudJson.encodeToString(NameDto(name)), errorFor) { } }

    /** [call], with what the account refused (API.md, «Condivisione») read as an answer of its own. */
    private suspend fun <T> answer(call: suspend (errorFor: (Int, String?) -> CloudError?) -> CloudResult<T>): CloudResult<SharingResult<T>> {
        var refused: SharingRefusal? = null
        val result = call { status, code -> refusalOf(status, code)?.let { refused = it; CloudError.Rejected(it.name) } }
        return when (result) {
            is CloudResult.Ok -> CloudResult.Ok(SharingResult.Done(result.value))
            is CloudResult.Failed -> refused?.let { CloudResult.Ok(SharingResult.Refused(it)) } ?: result
        }
    }

    @Serializable private data class InvitationDto(val id: String, val link: String, @SerialName("expires_at") val expiresAt: String)
    @Serializable private data class TokenDto(val token: String)
    @Serializable private data class NameDto(val name: String)
    @OptIn(ExperimentalSerializationApi::class)
    @Serializable private data class AcceptDto(val token: String, @EncodeDefault(EncodeDefault.Mode.NEVER) val name: String? = null)
    @Serializable private data class OwnerDto(val username: String = "", val name: String = "")
    @Serializable private data class PreviewDto(
        @SerialName("space_name") val spaceName: String,
        val owner: OwnerDto = OwnerDto(),
        val members: Int = 0,
        @SerialName("expires_at") val expiresAt: String,
        val server: String = "",
    )

    private companion object {
        fun refusalOf(status: Int, code: String?): SharingRefusal? = when {
            status == 410 -> SharingRefusal.Gone
            status == 404 -> SharingRefusal.NotFound
            status == 403 -> SharingRefusal.NotOwner
            status == 409 && code == "already_member" -> SharingRefusal.AlreadyMember
            status == 409 && code == "space_full" -> SharingRefusal.Full
            status == 400 && code == "invalid_input" -> SharingRefusal.NotALink
            status == 503 -> SharingRefusal.NotAvailable
            else -> null
        }
    }
}
