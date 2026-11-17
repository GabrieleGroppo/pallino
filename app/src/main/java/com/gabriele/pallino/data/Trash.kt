package com.gabriele.pallino.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/** How long a deleted thing stays in the trash. */
const val TRASH_DAYS = 30L

/** Which link a deletion changed on a task or note that stayed. */
enum class LinkField { Parent, Note, Project }

/**
 * A link that a deletion changed on something that stayed: [field] of task [taskId] (or note [noteId]) went from
 * [before] to [after] (a task, note or project id). Putting the deleted thing back sets it to [before] again, if it
 * is still [after].
 */
data class Relink(val field: LinkField, val before: String, val after: String?, val taskId: TaskId? = null, val noteId: NoteId? = null)

/**
 * Something deleted, in the trash for [TRASH_DAYS] days: the [tasks], [notes], [projects] and [space] that went, where
 * they were in their lists, and the [relinks] of what stayed. [spaceNames] are the names the spaces had then, so that
 * something whose space has gone since finds one with the same name. [id], [at] and [spaceNames] are filled in as it
 * goes to the trash.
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
    val spaceNames: Map<SpaceId, String> = emptyMap(),
)

/** A trash entry as JSON, for the database and backups; its tasks, notes, projects and space as in a backup. */
object TrashCodec {
    fun json(e: Trashed): JSONObject = JSONObject()
        .put("version", 2)
        .put("id", e.id).put("at", e.at.toString()).put("label", e.label)
        .put("spaceNames", JSONArray(e.spaceNames.map { (id, name) -> JSONObject().put("id", id.value).put("name", name) }))
        .put("tasks", JSONArray(e.tasks.map { Backup.taskJson(it) })).put("taskIndex", e.taskIndex)
        .put("notes", JSONArray(e.notes.map(Backup::noteJson))).put("noteIndex", e.noteIndex)
        .put("projects", JSONArray(e.projects.map(Backup::projectJson))).put("projectIndex", e.projectIndex)
        .put("space", e.space?.let(Backup::spaceJson) ?: JSONObject.NULL)
        .put("relinks", JSONArray(e.relinks.map { r ->
            JSONObject().put("field", r.field.name).put("before", r.before).put("after", r.after ?: JSONObject.NULL)
                .put("task", r.taskId?.value ?: JSONObject.NULL).put("note", r.noteId?.value ?: JSONObject.NULL)
        }))

    fun encode(e: Trashed): String = json(e).toString()

    /** null for an entry that can't be read (it is then left out). */
    fun read(o: JSONObject): Trashed? = runCatching {
        fun objects(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
        Trashed(
            id = o.getLong("id"),
            at = LocalDateTime.parse(o.getString("at")),
            label = o.getString("label"),
            spaceNames = objects("spaceNames").associate { SpaceId(it.getString("id")) to it.getString("name") },
            tasks = objects("tasks").map { Backup.taskFrom(it) },
            taskIndex = o.optInt("taskIndex"),
            notes = objects("notes").map(Backup::noteFrom),
            noteIndex = o.optInt("noteIndex"),
            projects = objects("projects").map(Backup::projectFrom),
            projectIndex = o.optInt("projectIndex"),
            space = o.optJSONObject("space")?.let(Backup::spaceFrom),
            relinks = objects("relinks").map { r ->
                Relink(
                    LinkField.valueOf(r.getString("field")), r.getString("before"), if (r.isNull("after")) null else r.getString("after"),
                    if (r.isNull("task")) null else TaskId(r.getString("task")), if (r.isNull("note")) null else NoteId(r.getString("note")),
                )
            },
        )
    }.orNullLogged("reading a trash entry")

    fun decode(text: String): Trashed? = runCatching { read(JSONObject(text)) }.orNullLogged("reading a trash entry")
}
