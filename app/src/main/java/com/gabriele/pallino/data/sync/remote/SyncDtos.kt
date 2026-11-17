package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.spaces.remote.SyncResponseDto
import com.gabriele.pallino.data.spaces.remote.SyncSpaceDto
import com.gabriele.pallino.data.spaces.remote.TombstoneDto
import com.gabriele.pallino.data.sync.ProjectDeletion
import com.gabriele.pallino.data.sync.ProjectRemoval
import com.gabriele.pallino.data.sync.ProjectWrite
import com.gabriele.pallino.data.sync.RemoteProject
import com.gabriele.pallino.data.sync.SyncDelta
import com.gabriele.pallino.data.sync.SyncOutcome
import com.gabriele.pallino.data.sync.SyncRequest
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * POST /v1/sync of Pallino Cloud's API v1 as it travels. Only HttpSyncApi uses these; the rest of the data layer sees
 * the models of data/sync (SyncExchange).
 */

@Serializable internal data class ProjectInputDto(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, @SerialName("base_revision") val baseRevision: Long)
@Serializable internal data class ProjectDeleteInputDto(val id: String, @SerialName("deleted_at") val deletedAt: String,
    @SerialName("base_revision") val baseRevision: Long)
/**
 * [page] is left out when there is none: a server of protocol 1 refuses fields it doesn't know, and never gives one.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class ContentSyncRequestDto(val since: Long, val projects: List<ProjectInputDto> = emptyList(),
    val deleted: List<ProjectDeleteInputDto> = emptyList(), val spaces: List<SyncSpaceDto> = emptyList(),
    @SerialName("deleted_spaces") val deletedSpaces: List<TombstoneDto> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER) val page: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val epoch: String? = null) {
    companion object {
        /** Spaces without an id on the account aren't sent: they get one, and go, at the next sync. */
        fun of(r: SyncRequest) = ContentSyncRequestDto(r.since,
            r.projects.map { ProjectInputDto(it.id, it.spaceId, it.name, it.updatedAt, it.baseRevision) },
            r.deleted.map { ProjectDeleteInputDto(it.id, it.deletedAt, it.baseRevision) },
            r.spaces.mapNotNull { s -> s.remoteId?.let { SyncSpaceDto(it, s.name, s.palette, s.prompt, s.updatedAt.toString()) } },
            r.deletedSpaces.map { TombstoneDto(it.remoteId, it.deletedAt.toString()) },
            r.page?.takeIf { it.isNotEmpty() }, r.epoch?.takeIf { it.isNotEmpty() })
    }
}

/** Only where this phone has reached: the account merges nothing and answers with its head (see [SyncHeadDto]). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class SyncProbeDto(val since: Long, @EncodeDefault(EncodeDefault.Mode.NEVER) val epoch: String? = null)

/** The one field read of the answer to a [SyncProbeDto]: the account's head. */
@Serializable internal data class SyncHeadDto(val revision: Long)

@Serializable internal data class RemoteProjectDto(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, val revision: Long) {
    fun toModel() = RemoteProject(id, spaceId, name, updatedAt, revision)
}
/** [kind] (protocol 2): what was deleted; absent, a project. */
@Serializable internal data class ProjectDeletionDto(val id: String, @SerialName("deleted_at") val deletedAt: String, val revision: Long,
    val kind: String = "project") {
    fun toModel() = ProjectDeletion(id, deletedAt, revision)
}
@Serializable internal data class SyncOutcomeDto(val id: String, val code: String, val project: RemoteProjectDto? = null, val deleted: ProjectDeletionDto? = null,
    val reason: String? = null) {
    fun toModel() = SyncOutcome(id, code, project?.toModel(), deleted?.toModel(), reason)
}
/**
 * The answer, protocol 1 or 2. Of protocol 2 only [page] is read: notes and tasks aren't kept in step yet, and their
 * deletions aren't the projects'.
 */
@Serializable internal data class SyncDeltaDto(val revision: Long, @SerialName("next_since") val nextSince: Long, val more: Boolean,
    val projects: List<RemoteProjectDto>, val deleted: List<ProjectDeletionDto>, val outcomes: List<SyncOutcomeDto>, val spaces: SyncResponseDto,
    val page: String = "", val epoch: String = "") {
    fun toModel() = SyncDelta(revision, nextSince, more, projects.map { it.toModel() }, deleted.filter { it.kind == "project" }.map { it.toModel() },
        outcomes.map { it.toModel() }, spaces.toRemote(), page.takeIf { more && it.isNotEmpty() }, epoch.ifEmpty { null })
}
