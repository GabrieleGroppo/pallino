package me.pallino.data.sync

import me.pallino.data.spaces.LocalDeletion
import me.pallino.data.spaces.LocalSpace
import me.pallino.data.spaces.RemoteSpaces

/*
 * One exchange of the content sync with the Pallino Cloud account, as the data layer sees it: what goes (SyncRequest)
 * and what comes back (SyncDelta). The engine, the store (data/sync/local) and the API (data/sync/remote) share
 * these; how they travel is the API's own (SyncDtos). Times are ISO-8601 text, as the account sends and compares them.
 */

/** A project here, created or changed since the account last saw it; [baseRevision] is the one it was changed from. */
internal data class ProjectWrite(val id: String, val spaceId: String, val name: String, val updatedAt: String, val baseRevision: Long,
    val icon: String? = null)

/** A project deleted here that the account may still have. */
internal data class ProjectRemoval(val id: String, val deletedAt: String, val baseRevision: Long)

/**
 * A picture a note's text shows, as the text declares it to the account (which doesn't read Markdown): its file's name
 * ("<sha256>.webp") and its size in pixels and bytes, 0 where it isn't known here.
 */
internal data class NoteBlob(val file: String, val width: Int = 0, val height: Int = 0, val bytes: Long = 0)

/**
 * A note's text as it goes: title and body, when they last changed here, the text revision they were changed from, and
 * the pictures it shows.
 */
internal data class NoteText(val title: String, val body: String, val updatedAt: String, val baseRevision: Long, val blobs: List<NoteBlob> = emptyList())

/**
 * A note here, created or changed since the account last had it: its envelope (ids on the account), its header
 * ([data], DATA.md) with when it changed and the revision it was changed from, and its [text] only when the text
 * changed here (or the account needs it).
 */
internal data class NoteWrite(
    val id: String, val spaceId: String, val projectId: String?, val updatedAt: String, val baseRevision: Long,
    val data: kotlinx.serialization.json.JsonObject, val text: NoteText?,
)

/** A note deleted here that the account has. */
internal data class NoteRemoval(val id: String, val deletedAt: String, val baseRevision: Long)

/** A note as the account has it; [text] only when it is newer than what was asked from, or in an outcome that needs it. */
internal data class RemoteNote(
    val id: String, val spaceId: String, val projectId: String?, val updatedAt: String, val revision: Long,
    val data: kotlinx.serialization.json.JsonObject, val textRevision: Long, val text: RemoteNoteText?,
)

internal data class RemoteNoteText(val title: String, val body: String, val updatedAt: String, val blobs: List<NoteBlob> = emptyList())

/** A note the account has as deleted; [spaceId] the space it was in (null for deletions from before protocol 2). */
internal data class NoteDeletion(val id: String, val spaceId: String?, val deletedAt: String, val revision: Long)

/**
 * A task here, created or changed since the account last had it: its envelope (ids on the account: space, project,
 * note, parent task) and its [data] (DATA.md, `who` as it travels), with when it changed and the revision it was
 * changed from. A task is one unit on the account: the latest change of it wins whole.
 */
internal data class TaskWrite(
    val id: String, val spaceId: String, val projectId: String?, val noteId: String?, val parentId: String?,
    val updatedAt: String, val baseRevision: Long, val data: kotlinx.serialization.json.JsonObject,
)

/** A task deleted here that the account has. */
internal data class TaskRemoval(val id: String, val deletedAt: String, val baseRevision: Long)

/** A task as the account has it. */
internal data class RemoteTask(
    val id: String, val spaceId: String, val projectId: String?, val noteId: String?, val parentId: String?,
    val updatedAt: String, val revision: Long, val data: kotlinx.serialization.json.JsonObject,
)

/** A task the account has as deleted; [spaceId] the space it was in (null for deletions from before protocol 2). */
internal data class TaskDeletion(val id: String, val spaceId: String?, val deletedAt: String, val revision: Long)

/**
 * What a sync sends: where this phone has reached ([since]), its changes to the projects, its spaces (those with an
 * id on the account) and the space deletions the account hasn't heard of. [page] goes on a round the account gave in
 * pages (protocol 2): the [SyncDelta.page] of the answer before, with the same [since].
 */
internal data class SyncRequest(
    val since: Long,
    val page: String? = null,
    /** The history [since] belongs to, as the account last named it; null until it has (or after a reset). */
    val epoch: String? = null,
    val projects: List<ProjectWrite> = emptyList(),
    val deleted: List<ProjectRemoval> = emptyList(),
    val notes: List<NoteWrite> = emptyList(),
    val deletedNotes: List<NoteRemoval> = emptyList(),
    val tasks: List<TaskWrite> = emptyList(),
    val deletedTasks: List<TaskRemoval> = emptyList(),
    val spaces: List<LocalSpace> = emptyList(),
    val deletedSpaces: List<LocalDeletion> = emptyList(),
)

/** A null or absent [icon] leaves the local choice in place. An empty key explicitly removes it. */
internal data class RemoteProject(val id: String, val spaceId: String, val name: String, val updatedAt: String, val revision: Long,
    val icon: String? = null)

/** A project the account has as deleted. */
internal data class ProjectDeletion(val id: String, val deletedAt: String, val revision: Long)

/**
 * What became of one write: [code] as the account names it, and the record as it is there after. [reason], with
 * `invalid`: the field the account refused (`name`, `icon`, `updated_at`, `base_revision`).
 */
internal data class SyncOutcome(val id: String, val code: String, val project: RemoteProject? = null, val deleted: ProjectDeletion? = null,
    val reason: String? = null, val kind: String = "project", val note: RemoteNote? = null, val noteDeleted: NoteDeletion? = null,
    val task: RemoteTask? = null, val taskDeleted: TaskDeletion? = null,
    /** Of a note: the pictures its text declares that its space on the account hasn't (their hashes); the note is saved. */
    val missingBlobs: List<String> = emptyList())

/**
 * What a sync brings back: the account's head ([revision]), the changes after [SyncRequest.since] up to [nextSince]
 * ([more] of them wait), an outcome for every write sent, and the account's spaces as they are. With [more], [page]
 * (protocol 2) is where the round goes on; null when the account doesn't give one.
 */
internal data class SyncDelta(
    val revision: Long,
    val nextSince: Long,
    val more: Boolean,
    val projects: List<RemoteProject>,
    val deleted: List<ProjectDeletion>,
    val outcomes: List<SyncOutcome>,
    val spaces: RemoteSpaces,
    val page: String? = null,
    /** The history the revisions belong to (protocol 1 since 14 November), kept with the cursor; null when not given. */
    val epoch: String? = null,
    val notes: List<RemoteNote> = emptyList(),
    val deletedNotes: List<NoteDeletion> = emptyList(),
    /** The head the round was fixed at (protocol 2): a record past it may come before what it refers to. */
    val until: Long = revision,
    val tasks: List<RemoteTask> = emptyList(),
    val deletedTasks: List<TaskDeletion> = emptyList(),
)
