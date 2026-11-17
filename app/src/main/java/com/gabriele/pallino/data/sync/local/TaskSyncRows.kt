package com.gabriele.pallino.data.sync.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.local.TaskRowsWriter
import com.gabriele.pallino.data.local.TaskSyncEntity
import com.gabriele.pallino.data.sync.PendingTask
import com.gabriele.pallino.data.sync.RemoteTask
import com.gabriele.pallino.data.sync.SyncDelta
import com.gabriele.pallino.data.sync.TaskDataCodec
import com.gabriele.pallino.data.sync.TaskDeletion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.Instant

/**
 * The tasks' part of [RoomContentSyncStore], inside its transactions: what goes ([prepare]) and what comes ([apply]),
 * with task_sync as the bookkeeping. A task is one unit on the account (the latest change of it wins whole), so there is
 * one base and one mark per task, as note_sync has for a note's header.
 */
internal object TaskSyncRows {
    private val CANONICAL_UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    private fun parse(raw: String?): JsonObject? = raw?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }

    /** Whether the note of [row] isn't on the account yet, and goes once it can (not refused, not deleted). */
    private fun coming(pending: Boolean, onAccount: Boolean, deleted: Boolean, error: String?) = pending && !onAccount && !deleted && error == null

    /** See [com.gabriele.pallino.data.sync.ContentSyncStore.prepareTasks]. */
    fun prepare(editor: DataEditor, dao: DataDao): List<PendingTask> {
        // an id the account can't take (not a UUID: the demo's, an old import's) gets one, once, with its subtasks
        val odd = (dao.tasksNeverSynced() + dao.pendingTaskSync().filter { it.deletedAt == null }.map { it.taskId })
            .filter { !CANONICAL_UUID.matches(it) }.distinct()
        odd.forEach { id -> if (editor.changeTaskId(TaskId(id), TaskId.new())) dao.deleteTaskSync(listOf(id)) }
        // tasks from before the sync, or made where it didn't run: their bookkeeping, of unknown age when it isn't known
        val never = dao.tasksNeverSynced()
        if (never.isNotEmpty()) {
            val at = never.chunked(500).flatMap { dao.tasks(it) }.associate { it.id to it.updatedAt }
            dao.upsertTaskSync(never.map { TaskSyncEntity(it, updatedAt = at[it] ?: Instant.EPOCH.toString()) })
        }
        val rows = dao.pendingTaskSync()
        val tasks = TaskRowsWriter.read(dao, rows.filter { it.deletedAt == null }.map { it.taskId }).mapValues { TaskRowsWriter.model(it.value) }
        val spaces = dao.spaceSync().filter { it.deletedAt == null && it.remoteId != null }.associateBy { it.spaceId }
        val projectRemote = dao.projectSync().filter { it.remoteId != null && it.deletedAt == null }.associate { it.projectId to it.remoteId!! }
        val notes = tasks.values.mapNotNull { it.noteId?.value }.distinct().chunked(500).flatMap { dao.noteSync(it) }.associateBy { it.noteId }
        val parents = tasks.values.mapNotNull { it.parentId?.value }.distinct().chunked(500).flatMap { dao.taskSync(it) }.associateBy { it.taskId }
        val pending = rows.mapNotNull { row ->
            if (row.deletedAt != null) {
                // what the account never had needs no word
                if (!row.onAccount) { dao.deleteTaskSync(listOf(row.taskId)); return@mapNotNull null }
                return@mapNotNull PendingTask(row.taskId, null, null, null, null, null, row.updatedAt, row.baseRevision, row.deletedAt)
            }
            val task = tasks[row.taskId] ?: return@mapNotNull null
            // its space isn't on the account yet: it goes after it
            val space = spaces[task.space.value] ?: return@mapNotNull null
            val raw = parse(row.raw)
            // `who` as it came while nobody here changed it; "me" waits for this account's membership in the space
            val who = raw?.takeIf { row.who != null && row.who == task.who }?.let(TaskDataCodec::who) ?: SpaceWho.of(space).wire(task.who) ?: return@mapNotNull null
            val note = task.noteId?.value?.let(notes::get)
            val parent = task.parentId?.value?.let(parents::get)
            PendingTask(
                task.id.value, space.remoteId, task.projectId?.let { projectRemote[it.value] }, task.noteId?.value, task.parentId?.value,
                TaskDataCodec.write(task, who, raw), row.updatedAt, row.baseRevision, null,
                waitsForNote = note?.takeIf { coming(it.pending || it.textPending, it.onAccount, it.deletedAt != null, it.error) }?.noteId,
                waitsForParent = parent?.takeIf { coming(it.pending, it.onAccount, it.deletedAt != null, it.error) }?.taskId,
            )
        }
        // tasks without a parent first, then subtasks: the account saves a link to what it hasn't got empty
        return pending.sortedBy { it.parentId != null }
    }

    /**
     * The tasks of [delta] and the outcomes of [sent], in the open transaction, after the spaces, projects and notes they
     * point to: what the account has goes here in one write per page (a row at a time, or through the editor when it has
     * read the tasks already), without being marked to send; what changed here since it was sent stays to send. Deleted
     * on the account: to the trash here. Returns the revision before which a task had to wait for its space, or null.
     */
    fun apply(editor: DataEditor, dao: DataDao, delta: SyncDelta, sent: List<PendingTask>, spaceIds: Map<String?, SpaceId>): Long? {
        val outcomes = delta.outcomes.filter { it.kind == "task" }
        if (delta.tasks.isEmpty() && delta.deletedTasks.isEmpty() && outcomes.isEmpty()) return null
        val ids = (delta.tasks.map { it.id } + delta.deletedTasks.map { it.id } + outcomes.map { it.id }).distinct()
        val rows = ids.chunked(500).flatMap { dao.taskSync(it) }.associateBy { it.taskId }
        val sentById = sent.associateBy { it.id }
        val projectIds = dao.projectSync().filter { it.remoteId != null && it.deletedAt == null }.associate { it.remoteId to ProjectId(it.projectId) }
        val who = dao.spaceSync().filter { it.deletedAt == null }.associate { SpaceId(it.spaceId) to SpaceWho.of(it) }
        val incoming = delta.tasks + outcomes.mapNotNull { it.task }
        // a row at a time, at the cost of the page (and of the parents it names); through the editor when it has read the tasks
        val byRows = !editor.tasksLoaded
        val parentIds = incoming.mapNotNull { it.parentId }
        val before = if (byRows) TaskRowsWriter.read(dao, (ids + parentIds).distinct()) else emptyMap()
        val here: Map<String, Task> = if (byRows) before.mapValues { TaskRowsWriter.model(it.value) } else editor.tasks.associateBy { it.id.value }
        // the notes they point to: here (applied before them in this transaction), and on the account
        val noteIds = (incoming.mapNotNull { it.noteId } + here.values.mapNotNull { it.noteId?.value }).distinct()
        val notesHere = noteIds.chunked(500).flatMap { dao.notes(it) }.mapTo(HashSet()) { it.id }
        val notesOnAccount = noteIds.chunked(500).flatMap { dao.noteSync(it) }.filter { it.onAccount && it.deletedAt == null }.mapTo(HashSet()) { it.noteId }
        val parentsOnAccount = here.values.mapNotNull { it.parentId?.value }.distinct().chunked(500).flatMap { dao.taskSync(it) }
            .filter { it.onAccount && it.deletedAt == null }.mapTo(HashSet()) { it.taskId }
        val taken = linkedMapOf<String, Task>()
        val stamps = mutableMapOf<String, String>()
        val written = linkedMapOf<String, TaskSyncEntity>()
        val toTrash = mutableListOf<TaskId>()
        val renew = mutableListOf<String>()
        var blocked: Long? = null
        fun unchanged(row: TaskSyncEntity?) = row != null && sentById[row.taskId]?.let { it.updatedAt == row.updatedAt && it.deletedAt == row.deletedAt } == true

        fun take(r: RemoteTask, outcome: Boolean) {
            val row = written[r.id] ?: rows[r.id]
            // applying is idempotent: what isn't past what is here is old
            if (!outcome && row != null && r.revision <= row.baseRevision) return
            val space = spaceIds[r.spaceId]
            if (space == null || editor.spaceOf(space) == null) {
                // its space comes later in the round, or is gone for this account
                if (r.revision <= delta.until && dao.spaceSync().none { it.remoteId == r.spaceId && it.deletedAt != null }) blocked = minOf(blocked ?: r.revision, r.revision)
                return
            }
            val acknowledged = outcome && unchanged(row)
            // changed (or deleted) here since: what this phone sends decides, from the base it was changed from
            if (row != null && row.pending && !acknowledged) return
            val parentId = r.parentId
            val parentHere = parentId != null && (taken[parentId] ?: here[parentId]) != null
            val noteHere = r.noteId != null && r.noteId in notesHere
            // what it points to comes in the next round, before it (pallino-cloud's API.md, «Il giro di pull»)
            if (!outcome && r.revision > delta.until && ((parentId != null && !parentHere) || (r.noteId != null && !noteHere))) return
            val whoHere = who[space]?.here(TaskDataCodec.who(r.data)) ?: ""
            val envelope = Task(
                TaskId(r.id), space, "", projectId = r.projectId?.let { projectIds[it] },
                noteId = r.noteId?.takeIf { noteHere }?.let(::NoteId),
                // two levels: a subtask has no subtasks
                parentId = parentId?.takeIf { parentHere && (taken[it] ?: here[it])?.parentId == null }?.let(::TaskId),
            )
            var task = TaskDataCodec.read(r.data, envelope).copy(who = whoHere)
            // the account empties a link to what it hasn't got: one this phone has and the account doesn't yet stays here
            val old = taken[r.id] ?: here[r.id]
            if (acknowledged && old != null) {
                if (task.noteId == null && old.noteId != null && old.noteId.value !in notesOnAccount && old.noteId.value in notesHere) task = task.copy(noteId = old.noteId)
                if (task.parentId == null && old.parentId != null && old.parentId.value !in parentsOnAccount) task = task.copy(parentId = old.parentId)
            }
            taken[r.id] = task
            stamps[r.id] = r.updatedAt
            written[r.id] = (row ?: TaskSyncEntity(r.id, updatedAt = r.updatedAt)).copy(
                baseRevision = maxOf(row?.baseRevision ?: 0, r.revision), updatedAt = r.updatedAt, deletedAt = null, pending = false,
                raw = r.data.toString(), who = whoHere, error = null,
            )
        }

        fun remove(d: TaskDeletion, outcome: Boolean) {
            val row = written[d.id] ?: rows[d.id]
            if (!outcome && row != null && d.revision <= row.baseRevision && row.deletedAt != null) return
            val acknowledged = outcome && unchanged(row)
            // changed here since: what this phone sends decides
            if (row != null && row.pending && !acknowledged && row.deletedAt == null) return
            if (here[d.id] != null || taken[d.id] != null) toTrash += TaskId(d.id)
            taken.remove(d.id)
            written[d.id] = (row ?: TaskSyncEntity(d.id, updatedAt = d.deletedAt)).copy(
                deletedAt = d.deletedAt, baseRevision = maxOf(row?.baseRevision ?: 0, d.revision), pending = false, error = null,
            )
        }

        outcomes.forEach { o ->
            val row = rows[o.id]
            when {
                o.task != null -> take(o.task, outcome = true)
                o.taskDeleted != null -> remove(o.taskDeleted, outcome = true)
                // a deletion of what the account doesn't have: nothing more to say
                o.code == "settled" -> if (row != null && row.deletedAt != null && unchanged(row)) written[o.id] = row.copy(pending = false)
                o.code == "id_taken" -> if (row != null && unchanged(row)) renew += o.id
                // refused as it is, or its space isn't this account's any more: kept here, not sent until it changes
                o.code == "invalid" || o.code == "invalid_space" ->
                    if (row != null && unchanged(row)) written[o.id] = row.copy(pending = false, error = o.reason ?: o.code)
            }
        }
        delta.tasks.forEach { take(it, outcome = false) }
        delta.deletedTasks.forEach { remove(it, outcome = false) }

        // the app's rules, then the bookkeeping over what their save marked
        if (byRows) {
            TaskRowsWriter.write(dao, taken.values, before, editor.today) { stamps[it] }
            editor.knowPeopleOf(taken.values)
        } else editor.takeTasks(taken.values.toList())
        if (toTrash.isNotEmpty()) editor.trashTasks(toTrash)
        renew.forEach { id -> if (editor.changeTaskId(TaskId(id), TaskId.new())) { written.remove(id); dao.deleteTaskSync(listOf(id)) } }
        if (written.isNotEmpty()) dao.upsertTaskSync(written.values.toList())
        return blocked
    }
}
