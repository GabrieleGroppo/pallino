package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.spaces.RemoteDeletion
import com.gabriele.pallino.data.spaces.RemoteSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces
import com.gabriele.pallino.data.spaces.RemoteMember
import com.gabriele.pallino.data.spaces.RemoteSharing
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/*
 * The space routes of Pallino Cloud's API v1 as they travel. Only SpacesApi uses them; the rest of the app sees
 * RemoteSpace and its own models. Times are ISO-8601 text on the wire.
 */

/** A space as the account has it (GET /v1/spaces, and the answer of a sync). [role]: this account's; version isn't used yet. */
@Serializable
internal data class SpaceDto(
    val id: String,
    val name: String,
    val palette: Int,
    val prompt: String = "",
    val version: Long = 0,
    val role: String = "owner",
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("membership_id") val membershipId: String? = null,
    val owner: String? = null,
    val members: List<MemberDto>? = null,
) {
    fun toRemote() = RemoteSpace(id, name, palette, prompt, Instant.parse(updatedAt), owned = role != "member",
        sharing = members?.let { m -> RemoteSharing(membershipId?.ifEmpty { null }, owner?.ifEmpty { null }, m.map { RemoteMember(it.id, it.name, it.role) }) })
}

/** Someone in a shared space, as the account lists them in the space. */
@Serializable
internal data class MemberDto(val id: String, val name: String = "", val role: String = "member")

/** A space here, sent with the time of its last change. */
@Serializable
internal data class SyncSpaceDto(
    val id: String,
    val name: String,
    val palette: Int,
    val prompt: String,
    @SerialName("updated_at") val updatedAt: String,
)

/** [reason] comes only from the account (shared spaces): absent, and when this phone sends one, it isn't written. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
internal data class TombstoneDto(val id: String, @SerialName("deleted_at") val deletedAt: String,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER) val reason: String? = null) {
    fun toRemote() = RemoteDeletion(id, Instant.parse(deletedAt), reason ?: "deleted")
}

/** POST /v1/spaces/sync: the spaces here and the deletions the account hasn't heard of. */
@Serializable
internal data class SyncRequestDto(val spaces: List<SyncSpaceDto>, val deleted: List<TombstoneDto>)

@Serializable
internal data class SyncResponseDto(
    val spaces: List<SpaceDto>,
    val deleted: List<TombstoneDto> = emptyList(),
    val rejected: List<String> = emptyList(),
) {
    fun toRemote() = RemoteSpaces(spaces.map { it.toRemote() }, deleted.map { it.toRemote() }, rejected.map { it.lowercase() }.toSet())
}
