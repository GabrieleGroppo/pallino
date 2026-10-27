package com.gabriele.taskapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** How long a deleted thing stays in the trash. */
const val TRASH_DAYS = 30L

/** Which link a deletion changed on a task or note that stayed. */
enum class LinkField { Parent, Note, Project }

/**
 * A link that a deletion changed on something that stayed: [field] of task [taskId] (or note [noteId]) went from
 * [before] to [after]. Putting the deleted thing back sets it to [before] again, if it is still [after].
 */
data class Relink(val field: LinkField, val before: String, val after: String?, val taskId: Int? = null, val noteId: String? = null)

/**
 * Something deleted, in the trash for [TRASH_DAYS] days: the [tasks], [notes], [projects] and [space] that went, where
 * they were in their lists, and the [relinks] of what stayed. Days of the tasks count from [base]; spaces are by index,
 * and [spaceNames] (the spaces then) finds them again after spaces have moved. [id], [at], [base] and [spaceNames]
 * are filled in as it goes to the trash.
 */
data class Trashed(
    val label: String,
    val tasks: List<Task> = emptyList(),
    val taskIndex: Int = 0,
    val notes: List<Note> = emptyList(),
    val noteIndex: Int = 0,
    val projects: List<Project> = emptyList(),
    val projectIndex: Int = 0,
    val space: Space? = null,
    val relinks: List<Relink> = emptyList(),
    val id: Long = 0,
    val at: LocalDateTime = LocalDateTime.MIN,
    val base: LocalDate = LocalDate.MIN,
    val spaceNames: List<String> = emptyList(),
)

/** A trash entry as JSON, for the database; tasks as in a backup. */
object TrashCodec {
    fun encode(e: Trashed): String {
        val base = e.base.toEpochDay()
        return JSONObject()
            .put("id", e.id).put("at", e.at.toString()).put("label", e.label).put("base", base)
            .put("spaceNames", JSONArray(e.spaceNames))
            .put("tasks", JSONArray(e.tasks.map { Backup.taskJson(it, base) })).put("taskIndex", e.taskIndex)
            .put("notes", JSONArray(e.notes.map(Backup::noteJson))).put("noteIndex", e.noteIndex)
            .put("projects", JSONArray(e.projects.map { JSONObject().put("id", it.id).put("space", it.space).put("name", it.name) }))
            .put("projectIndex", e.projectIndex)
            .put("space", e.space?.let { JSONObject().put("name", it.name).put("palette", it.palette).put("prompt", it.prompt) } ?: JSONObject.NULL)
            .put("relinks", JSONArray(e.relinks.map { r ->
                JSONObject().put("field", r.field.name).put("before", r.before).put("after", r.after ?: JSONObject.NULL)
                    .put("task", r.taskId ?: JSONObject.NULL).put("note", r.noteId ?: JSONObject.NULL)
            }))
            .toString()
    }

    /** null for an entry that can't be read (it is then left out). */
    fun decode(text: String): Trashed? = runCatching {
        val o = JSONObject(text)
        val base = o.getLong("base")
        fun objects(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
        Trashed(
            id = o.getLong("id"),
            at = LocalDateTime.parse(o.getString("at")),
            label = o.getString("label"),
            base = LocalDate.ofEpochDay(base),
            spaceNames = o.optJSONArray("spaceNames")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
            tasks = objects("tasks").map { Backup.taskFrom(it, base) },
            taskIndex = o.optInt("taskIndex"),
            notes = objects("notes").map(Backup::noteFrom),
            noteIndex = o.optInt("noteIndex"),
            projects = objects("projects").map { Project(it.getString("id"), it.getInt("space"), it.getString("name")) },
            projectIndex = o.optInt("projectIndex"),
            space = o.optJSONObject("space")?.let { Space(it.getString("name"), it.optInt("palette"), it.optString("prompt")) },
            relinks = objects("relinks").map { r ->
                Relink(
                    LinkField.valueOf(r.getString("field")), r.getString("before"), if (r.isNull("after")) null else r.getString("after"),
                    if (r.isNull("task")) null else r.getInt("task"), if (r.isNull("note")) null else r.getString("note"),
                )
            },
        )
    }.getOrNull()
}
