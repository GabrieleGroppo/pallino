package com.gabriele.pallino.data.legacy

import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.LinkField
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.PALETTE_COUNT
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Relink
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.Trashed
import com.gabriele.pallino.data.defaultSpaces
import com.gabriele.pallino.data.legacySpaces
import com.gabriele.pallino.data.sameSpaceName
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gives the old app's data ids: each space a new one, in its order; each task a new one, its subtasks, the trash
 * and the preferences that named a space following. Notes, projects and places had ids already and keep them.
 * Nothing is dropped: a space someone points to that the data didn't have is added, as the old app did.
 */
object LegacyMapper {
    fun map(legacy: LegacyContents): Backup.Contents {
        val spaces = spacesOf(legacy)
        fun spaceAt(i: Int): SpaceId = spaces.getOrNull(i)?.id ?: spaces.first().id
        val taskIds = legacy.tasks.orEmpty().associate { it.id to TaskId.new() }
        return Backup.Contents(
            tasks = legacy.tasks.orEmpty().map { it.toTask(taskIds.getValue(it.id), taskIds, ::spaceAt) },
            notes = legacy.notes.orEmpty().map { it.toNote(::spaceAt) },
            settings = legacy.settings?.let { settings(it, spaces) },
            exportedAt = legacy.exportedAt,
            spaces = spaces,
            projects = legacy.projects.map { it.toProject(::spaceAt) },
            places = legacy.places,
            trash = legacy.trash.mapNotNull(LegacyBackup::trashed).map { trashed(it, spaces, taskIds) },
        )
    }

    /**
     * The spaces, in their order: the saved ones, or before spaces could be made the three fixed ones of then (a new
     * start: Personal alone); then enough for every position something refers to.
     */
    private fun spacesOf(legacy: LegacyContents): List<Space> {
        val saved = legacy.spaces?.map { Space(it.name, it.palette, it.prompt, it.people) }
            ?: if (legacy.tasks == null && legacy.notes == null) defaultSpaces() else legacySpaces()
        val needed = (legacy.tasks.orEmpty().map { it.space } + legacy.notes.orEmpty().map { it.space } + legacy.projects.map { it.space })
            .maxOrNull()?.plus(1) ?: 0
        val all = saved.toMutableList()
        while (all.size < maxOf(needed, 1)) all += Space("Space ${all.size + 1}", all.size % PALETTE_COUNT)
        return all
    }

    private fun LegacyTask.toTask(id: TaskId, taskIds: Map<Int, TaskId>, spaceAt: (Int) -> SpaceId) = Task(
        id = id, space = spaceAt(space), title = title, desc = desc, day = day, time = time, deadline = deadline,
        deadlineTime = deadlineTime, prio = prio, tags = tags, who = who, location = location, done = done,
        noteId = noteId?.let(::NoteId), parentId = parentId?.let(taskIds::get), projectId = projectId?.let(::ProjectId),
        reminders = reminders, recurrence = recurrence, habit = habit,
    )

    private fun LegacyNote.toNote(spaceAt: (Int) -> SpaceId) =
        Note(NoteId(id), spaceAt(space), title, body, pinned, tags, projectId?.let(::ProjectId), type, archived)

    private fun LegacyProject.toProject(spaceAt: (Int) -> SpaceId) = Project(ProjectId(id), spaceAt(space), name)

    /** The preferences that named a space by position name it by id; "all spaces" (-1) is empty. */
    fun settings(settings: Map<String, String>, spaces: List<Space>): Map<String, String> {
        fun idAt(value: String?) = value?.toIntOrNull()?.let { spaces.getOrNull(it)?.id?.value }
        return settings.toMutableMap().apply {
            this["space"]?.let { put("space", idAt(it) ?: spaces.first().id.value) }
            listOf("tasksSpace", "notesSpace").forEach { key -> this[key]?.let { put(key, idAt(it).orEmpty()) } }
            this["spaceOpening"]?.let { put("spaceOpening", spaceOpening(it, spaces)) }
        }
    }

    /** Space-opening rules and habits by space id; ones for a position that doesn't exist go. */
    private fun spaceOpening(text: String, spaces: List<Space>): String = runCatching {
        val o = JSONObject(text)
        listOf("rules", "habits").forEach { key ->
            val a = o.optJSONArray(key) ?: return@forEach
            val kept = JSONArray()
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.forEach { item ->
                val id = spaces.getOrNull(item.optInt("space", -1))?.id ?: return@forEach
                kept.put(item.put("space", id.value))
            }
            o.put(key, kept)
        }
        o.toString()
    }.getOrDefault(text)

    /**
     * A trash entry with ids. Its spaces were positions among the ones of then ([LegacyTrashed.spaceNames]): the space
     * that went with it, a space with that name, or the one now at that position.
     */
    private fun trashed(e: LegacyTrashed, spaces: List<Space>, liveTasks: Map<Int, TaskId>): Trashed {
        val own = e.space?.let { Space(it.name, it.palette, it.prompt, it.people) }
        fun spaceAt(i: Int): SpaceId {
            val name = e.spaceNames.getOrNull(i)
            if (own != null && name != null && name == own.name) return own.id
            spaces.firstOrNull { name != null && sameSpaceName(it.name, name) }?.let { return it.id }
            return spaces.getOrNull(i)?.id ?: spaces.first().id
        }
        val ownTasks = e.tasks.associate { it.id to TaskId.new() }
        val taskIds = liveTasks + ownTasks
        fun taskId(n: String?) = n?.toIntOrNull()?.let(taskIds::get)?.value
        return Trashed(
            label = e.label,
            tasks = e.tasks.map { it.toTask(ownTasks.getValue(it.id), taskIds, ::spaceAt) },
            taskIndex = e.taskIndex,
            notes = e.notes.map { it.toNote(::spaceAt) },
            noteIndex = e.noteIndex,
            projects = e.projects.map { it.toProject(::spaceAt) },
            projectIndex = e.projectIndex,
            space = own,
            relinks = e.relinks.mapNotNull { r ->
                val field = runCatching { LinkField.valueOf(r.field) }.getOrNull() ?: return@mapNotNull null
                val before = if (field == LinkField.Parent) taskId(r.before) ?: return@mapNotNull null else r.before
                val after = if (field == LinkField.Parent) taskId(r.after) else r.after
                Relink(field, before, after, r.taskId?.let(taskIds::get), r.noteId?.let(::NoteId))
            },
            id = e.id,
            at = e.at,
            spaceNames = e.spaceNames.indices.associate { spaceAt(it) to e.spaceNames[it] },
        )
    }
}
