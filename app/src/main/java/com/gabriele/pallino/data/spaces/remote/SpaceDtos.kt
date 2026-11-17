package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.spaces.RemoteDeletion
import com.gabriele.pallino.data.spaces.RemoteSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces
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
) {
    fun toRemote() = RemoteSpace(id, name, palette, prompt, Instant.parse(updatedAt), owned = role != "member")
}

/** A space here, sent with the time of its last change. */
@Serializable
internal data class SyncSpaceDto(
    val id: String,
    val name: String,
    val palette: Int,
    val prompt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
internal data class TombstoneDto(val id: String, @SerialName("deleted_at") val deletedAt: String) {
    fun toRemote() = RemoteDeletion(id, Instant.parse(deletedAt))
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
