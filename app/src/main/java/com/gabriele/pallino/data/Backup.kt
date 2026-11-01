package com.gabriele.pallino.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * A full backup as JSON: every task (with subtasks and note links), every note and every preference.
 * Dates are absolute (epoch days), like in the database, so a backup restored later keeps its real dates.
 * The demo (demo/pallino-demo.json) is a backup too, written with [write]'s relativeDates and without settings.
 */
object Backup {
    private const val FORMAT = "pallino-backup"

    /**
     * [relativeDates]: days counted from the day the file is imported instead of real dates, so a demo's "today"
     * is always today. Without [withSettings] the preferences (and the user) are left out, and importing the
     * file keeps the phone's.
     */
    fun write(store: AppStore, relativeDates: Boolean = false, withSettings: Boolean = true, today: LocalDate = store.today): String {
        val base = if (relativeDates) today.toEpochDay() else 0L
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", 4)
        root.put("exportedAt", Instant.now().toString())
        if (relativeDates) root.put("relativeDates", true)
        if (withSettings) root.put("settings", JSONObject(store.settingsSnapshot()))
        root.put("spaces", JSONArray(Spaces.map(::spaceJson)))
        root.put("projects", JSONArray(store.projects.map { p -> JSONObject().put("id", p.id).put("space", p.space).put("name", p.name) }))
        root.put("places", JSONArray(store.places.map { p -> JSONObject().put("id", p.id).put("name", p.name) }))
        root.put("tasks", JSONArray(store.tasks.map { taskJson(it, base) }))
        root.put("notes", JSONArray(store.notes.map(::noteJson)))
        return root.toString(2)
    }

    /** A task; its days as epoch days, or as days from [base] (an epoch day) for relative dates. */
    fun taskJson(t: Task, base: Long = 0): JSONObject = JSONObject()
        .put("id", t.id).put("space", t.space).put("title", t.title).put("desc", t.desc)
        .put("due", t.day?.let { it.toEpochDay() - base } ?: JSONObject.NULL).put("time", t.time).put("deadline", t.deadline?.let { it.toEpochDay() - base } ?: JSONObject.NULL)
        .put("deadlineTime", t.deadlineTime)
        .put("prio", t.prio).put("tags", JSONArray(t.tags)).put("who", t.who).put("location", t.location)
        .put("done", t.done).put("noteId", t.noteId ?: JSONObject.NULL).put("parentId", t.parentId ?: JSONObject.NULL)
        .put("projectId", t.projectId ?: JSONObject.NULL)
        .put("reminders", JSONArray(t.reminders.map { it.encode() }))
        .put("recurrence", t.recurrence?.let(RecurrenceCodec::json) ?: JSONObject.NULL)
        .put("habit", HabitCodec.json(t.habit))

    fun spaceJson(s: Space): JSONObject = JSONObject()
        .put("name", s.name).put("palette", s.palette).put("prompt", s.prompt)
        .put("people", JSONArray(s.people.map { JSONObject().put("name", it.name).put("role", it.role) }))

    /** A space from [spaceJson]; people may be plain names, as build 39 wrote them. */
    fun spaceFrom(o: JSONObject) = Space(
        o.getString("name"), o.optInt("palette"), o.optString("prompt"),
        o.optJSONArray("people")?.let { a ->
            (0 until a.length()).map { i -> a.optJSONObject(i)?.let { Person(it.getString("name"), it.optString("role")) } ?: Person(a.getString(i)) }
        }.orEmpty(),
    )

    fun noteJson(n: Note): JSONObject = JSONObject()
        .put("id", n.id).put("space", n.space).put("title", n.title).put("body", n.body)
        .put("pinned", n.pinned).put("tags", JSONArray(n.tags)).put("projectId", n.projectId ?: JSONObject.NULL)
        .put("type", n.type.key).put("archived", n.archived)

    private fun strings(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }
    private fun JSONObject.stringOrNull(key: String) = if (isNull(key)) null else getString(key)

    /** A task from [taskJson]; [base] is added to its days (today's epoch day for relative dates). */
    fun taskFrom(o: JSONObject, base: Long = 0) = Task(
        id = o.getInt("id"),
        space = o.getInt("space"),
        title = o.getString("title"),
        desc = o.optString("desc"),
        day = if (o.isNull("due")) null else LocalDate.ofEpochDay(base + o.getLong("due")),
        time = o.optString("time"),
        deadline = if (o.isNull("deadline")) null else LocalDate.ofEpochDay(base + o.getLong("deadline")),
        // older backups have deadlines without a time
        deadlineTime = o.optString("deadlineTime"),
        prio = o.optInt("prio", 4),
        tags = strings(o.optJSONArray("tags")),
        // older backups have codes ("G" for you)
        who = legacyWho(o.optString("who")),
        location = o.optString("location"),
        done = o.optBoolean("done"),
        noteId = o.stringOrNull("noteId"),
        parentId = if (o.isNull("parentId")) null else o.getInt("parentId"),
        projectId = o.stringOrNull("projectId"),
        reminders = strings(o.optJSONArray("reminders")).mapNotNull(::decodeReminder),
        recurrence = RecurrenceCodec.read(o.optJSONObject("recurrence")),
        habit = HabitCodec.read(o.optJSONObject("habit")),
    )

    fun noteFrom(o: JSONObject) = Note(
        o.getString("id"), o.getInt("space"), o.getString("title"), o.getString("body"), o.optBoolean("pinned"),
        strings(o.optJSONArray("tags")), o.stringOrNull("projectId"),
        // older backups have no type: their notes are text
        NoteType.of(o.optString("type")),
        o.optBoolean("archived"),
    )

    fun isBackup(text: String): Boolean =
        text.trimStart().startsWith("{") && runCatching { JSONObject(text).optString("format") == FORMAT }.getOrDefault(false)

    /**
     * [spaces] is null for backups made before spaces could be created (version 1); [settings] for a file without
     * preferences (the demo), whose import keeps the phone's.
     */
    class Contents(
        val tasks: List<Task>,
        val notes: List<Note>,
        val settings: Map<String, String>?,
        val exportedAt: String,
        val spaces: List<Space>? = null,
        val projects: List<Project> = emptyList(),
        val places: List<Place> = emptyList(),
    )

    fun read(text: String, today: LocalDate = LocalDate.now()): Contents {
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a Pallino backup" }
        // relative dates count from today, as they're read
        val base = if (root.optBoolean("relativeDates")) today.toEpochDay() else 0L
        val tasks = root.getJSONArray("tasks").let { a -> (0 until a.length()).map { taskFrom(a.getJSONObject(it), base) } }
        val notes = root.getJSONArray("notes").let { a -> (0 until a.length()).map { noteFrom(a.getJSONObject(it)) } }
        val settings = root.optJSONObject("settings")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } }
        // an older backup has no people: the store gives each space the ones its tasks are assigned to
        val spaces = root.optJSONArray("spaces")?.let { a -> (0 until a.length()).map { i -> spaceFrom(a.getJSONObject(i)) } }
        val projects = root.optJSONArray("projects")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Project(it.getString("id"), it.getInt("space"), it.getString("name")) } }
        }.orEmpty()
        val places = root.optJSONArray("places")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Place(it.getString("id"), it.getString("name")) } }
        }.orEmpty()
        return Contents(tasks, notes, settings, root.optString("exportedAt"), spaces, projects, places)
    }
}
