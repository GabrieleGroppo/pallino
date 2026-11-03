package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.spaces.remote.SyncRequestDto
import com.gabriele.pallino.data.spaces.remote.SyncResponseDto
import com.gabriele.pallino.data.spaces.remote.SyncSpaceDto
import com.gabriele.pallino.data.spaces.remote.TombstoneDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable internal data class ProjectInput(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, @SerialName("base_revision") val baseRevision: Long)
@Serializable internal data class ProjectDeleteInput(val id: String, @SerialName("deleted_at") val deletedAt: String,
    @SerialName("base_revision") val baseRevision: Long)
@Serializable internal data class SyncRequest(val since: Long, val projects: List<ProjectInput> = emptyList(),
    val deleted: List<ProjectDeleteInput> = emptyList(), val spaces: List<SyncSpaceDto> = emptyList(),
    @SerialName("deleted_spaces") val deletedSpaces: List<TombstoneDto> = emptyList())
@Serializable internal data class RemoteProject(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, val revision: Long)
@Serializable internal data class ProjectDeletion(val id: String, @SerialName("deleted_at") val deletedAt: String, val revision: Long)
@Serializable internal data class SyncOutcome(val id: String, val code: String, val project: RemoteProject? = null, val deleted: ProjectDeletion? = null)
@Serializable internal data class SyncDelta(val revision: Long, @SerialName("next_since") val nextSince: Long, val more: Boolean,
    val projects: List<RemoteProject>, val deleted: List<ProjectDeletion>, val outcomes: List<SyncOutcome>, val spaces: SyncResponseDto)
