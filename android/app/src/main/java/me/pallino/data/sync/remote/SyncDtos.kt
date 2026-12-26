package me.pallino.data.sync.remote

import me.pallino.data.spaces.remote.SyncResponseDto
import me.pallino.data.spaces.remote.SyncSpaceDto
import me.pallino.data.spaces.remote.TombstoneDto
import me.pallino.data.sync.ProjectDeletion
import me.pallino.data.sync.ProjectRemoval
import me.pallino.data.sync.ProjectWrite
import me.pallino.data.sync.RemoteProject
import me.pallino.data.sync.SyncDelta
import me.pallino.data.sync.SyncOutcome
import me.pallino.data.sync.SyncRequest
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import me.pallino.data.sync.NoteDeletion
import me.pallino.data.sync.RemoteNote
import me.pallino.data.sync.RemoteNoteText
import me.pallino.data.sync.NoteBlob
import me.pallino.data.sync.RemoteTask
import me.pallino.data.sync.TaskDeletion

/*
 * POST /v1/sync of Pallino Cloud's API v1 as it travels. Only HttpSyncApi uses these; the rest of the data layer sees
 * the models of data/sync (SyncExchange).
 */

/** Servers without sync.project_icons reject the field even when null. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class ProjectInputDto(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, @SerialName("base_revision") val baseRevision: Long,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val icon: String? = null)
/** [kind] is left out for a project, as a server of protocol 1 wants. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class ProjectDeleteInputDto(val id: String, @SerialName("deleted_at") val deletedAt: String,
    @SerialName("base_revision") val baseRevision: Long, @EncodeDefault(EncodeDefault.Mode.NEVER) val kind: String = "project")
/** A picture a note's text shows: `<sha256>.<ext>`, pixels and bytes. */
@Serializable internal data class BlobRefDto(val file: String, val w: Int = 0, val h: Int = 0, val bytes: Long = 0) {
    fun toModel() = NoteBlob(file, w.coerceAtLeast(0), h.coerceAtLeast(0), bytes.coerceAtLeast(0))
}
@Serializable internal data class NoteTextInputDto(val title: String, val body: String, @SerialName("updated_at") val updatedAt: String,
    @SerialName("base_revision") val baseRevision: Long, val blobs: List<BlobRefDto> = emptyList())
/** A link that isn't there is null, never left out; [text] is left out when it didn't change. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class NoteInputDto(val id: String, @SerialName("space_id") val spaceId: String,
    @SerialName("project_id") val projectId: String?, @SerialName("updated_at") val updatedAt: String,
    @SerialName("base_revision") val baseRevision: Long, val data: JsonObject,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val text: NoteTextInputDto? = null)
/** A link that isn't there is null, never left out. */
@Serializable internal data class TaskInputDto(val id: String, @SerialName("space_id") val spaceId: String,
    @SerialName("project_id") val projectId: String?, @SerialName("note_id") val noteId: String?, @SerialName("parent_id") val parentId: String?,
    @SerialName("updated_at") val updatedAt: String, @SerialName("base_revision") val baseRevision: Long, val data: JsonObject)
/**
 * [page] is left out when there is none: a server of protocol 1 refuses fields it doesn't know, and never gives one.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class ContentSyncRequestDto(val since: Long, val projects: List<ProjectInputDto> = emptyList(),
    val deleted: List<ProjectDeleteInputDto> = emptyList(), val spaces: List<SyncSpaceDto> = emptyList(),
    @SerialName("deleted_spaces") val deletedSpaces: List<TombstoneDto> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER) val page: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val epoch: String? = null,
    // only to a server that keeps notes: one of protocol 1 refuses fields it doesn't know
    @EncodeDefault(EncodeDefault.Mode.NEVER) val notes: List<NoteInputDto> = emptyList(),
    // only to a server that keeps tasks: one without them refuses the list (400 invalid_input)
    @EncodeDefault(EncodeDefault.Mode.NEVER) val tasks: List<TaskInputDto> = emptyList()) {
    companion object {
        /** Spaces without an id on the account aren't sent: they get one, and go, at the next sync. */
        fun of(r: SyncRequest) = ContentSyncRequestDto(r.since,
            r.projects.map { ProjectInputDto(it.id, it.spaceId, it.name, it.updatedAt, it.baseRevision, it.icon) },
            r.deleted.map { ProjectDeleteInputDto(it.id, it.deletedAt, it.baseRevision) } +
                r.deletedNotes.map { ProjectDeleteInputDto(it.id, it.deletedAt, it.baseRevision, kind = "note") } +
                r.deletedTasks.map { ProjectDeleteInputDto(it.id, it.deletedAt, it.baseRevision, kind = "task") },
            r.spaces.mapNotNull { s -> s.remoteId?.let { SyncSpaceDto(it, s.name, s.palette, s.prompt, s.updatedAt.toString()) } },
            r.deletedSpaces.map { TombstoneDto(it.remoteId, it.deletedAt.toString()) },
            r.page?.takeIf { it.isNotEmpty() }, r.epoch?.takeIf { it.isNotEmpty() },
            r.notes.map { n ->
                NoteInputDto(n.id, n.spaceId, n.projectId, n.updatedAt, n.baseRevision, n.data,
                    n.text?.let { t -> NoteTextInputDto(t.title, t.body, t.updatedAt, t.baseRevision, t.blobs.map { BlobRefDto(it.file, it.width, it.height, it.bytes) }) })
            },
            r.tasks.map { TaskInputDto(it.id, it.spaceId, it.projectId, it.noteId, it.parentId, it.updatedAt, it.baseRevision, it.data) })
    }
}

/** Only where this phone has reached: the account merges nothing and answers with its head (see [SyncHeadDto]). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable internal data class SyncProbeDto(val since: Long, @EncodeDefault(EncodeDefault.Mode.NEVER) val epoch: String? = null)

/** The one field read of the answer to a [SyncProbeDto]: the account's head. */
@Serializable internal data class SyncHeadDto(val revision: Long)

@Serializable internal data class RemoteProjectDto(val id: String, @SerialName("space_id") val spaceId: String, val name: String,
    @SerialName("updated_at") val updatedAt: String, val revision: Long, val icon: String? = null) {
    fun toModel() = RemoteProject(id, spaceId, name, updatedAt, revision, icon)
}
/** [kind] (protocol 2): what was deleted; absent, a project. [spaceId]: where it was (protocol 2). */
@Serializable internal data class ProjectDeletionDto(val id: String, @SerialName("deleted_at") val deletedAt: String, val revision: Long,
    val kind: String = "project", @SerialName("space_id") val spaceId: String? = null) {
    fun toModel() = ProjectDeletion(id, deletedAt, revision)
    fun toNote() = NoteDeletion(id, spaceId, deletedAt, revision)
    fun toTask() = TaskDeletion(id, spaceId, deletedAt, revision)
}
@Serializable internal data class NoteTextDto(val title: String, val body: String, @SerialName("updated_at") val updatedAt: String,
    val blobs: List<BlobRefDto>? = null)
@Serializable internal data class NoteDto(val id: String, @SerialName("space_id") val spaceId: String, @SerialName("project_id") val projectId: String? = null,
    @SerialName("updated_at") val updatedAt: String, val revision: Long, val data: JsonObject = JsonObject(emptyMap()),
    @SerialName("text_revision") val textRevision: Long = 0, val text: NoteTextDto? = null) {
    fun toModel() = RemoteNote(id, spaceId, projectId, updatedAt, revision, data, textRevision,
        text?.let { t -> RemoteNoteText(t.title, t.body, t.updatedAt, t.blobs.orEmpty().map { it.toModel() }) })
}
@Serializable internal data class TaskDto(val id: String, @SerialName("space_id") val spaceId: String, @SerialName("project_id") val projectId: String? = null,
    @SerialName("note_id") val noteId: String? = null, @SerialName("parent_id") val parentId: String? = null,
    @SerialName("updated_at") val updatedAt: String, val revision: Long, val data: JsonObject = JsonObject(emptyMap())) {
    fun toModel() = RemoteTask(id, spaceId, projectId, noteId, parentId, updatedAt, revision, data)
}
@Serializable internal data class SyncOutcomeDto(val id: String, val code: String, val project: RemoteProjectDto? = null, val deleted: ProjectDeletionDto? = null,
    val reason: String? = null, val kind: String = "project", val note: NoteDto? = null, val task: TaskDto? = null,
    @SerialName("missing_blobs") val missingBlobs: List<String>? = null) {
    fun toModel() = SyncOutcome(id, code, project?.toModel(), deleted?.takeIf { kind == "project" }?.toModel(), reason, kind, note?.toModel(),
        deleted?.takeIf { kind == "note" }?.toNote(), task?.toModel(), deleted?.takeIf { kind == "task" }?.toTask(),
        missingBlobs.orEmpty().map { it.lowercase() })
}
/** The answer, protocol 1 or 2: deletions are told apart by their kind (absent: a project's). */
@Serializable internal data class SyncDeltaDto(val revision: Long, @SerialName("next_since") val nextSince: Long, val more: Boolean,
    val projects: List<RemoteProjectDto>, val deleted: List<ProjectDeletionDto>, val outcomes: List<SyncOutcomeDto>, val spaces: SyncResponseDto,
    val page: String = "", val epoch: String = "", val notes: List<NoteDto> = emptyList(), val until: Long? = null,
    val tasks: List<TaskDto> = emptyList()) {
    fun toModel() = SyncDelta(revision, nextSince, more, projects.map { it.toModel() }, deleted.filter { it.kind == "project" }.map { it.toModel() },
        outcomes.map { it.toModel() }, spaces.toRemote(), page.takeIf { more && it.isNotEmpty() }, epoch.ifEmpty { null },
        notes.map { it.toModel() }, deleted.filter { it.kind == "note" }.map { it.toNote() }, until ?: revision,
        tasks.map { it.toModel() }, deleted.filter { it.kind == "task" }.map { it.toTask() })
}
