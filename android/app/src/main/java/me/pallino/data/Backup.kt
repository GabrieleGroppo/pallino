package me.pallino.data

import me.pallino.data.legacy.LegacyBackup
import me.pallino.data.legacy.LegacyMapper
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import me.pallino.logic.writePictures
import me.pallino.logic.notes.imageFiles

/**
 * A full backup as JSON: every space, task (with subtasks and note links), note, project, place and preference, with
 * their ids. Dates are absolute (epoch days), so a backup restored later keeps its real dates. The demo
 * (android/demo/pallino-demo.json) is a backup too, written with relativeDates and without settings.
 *
 * Version 5 has ids for spaces and tasks; files up to version 4 (tasks by number, spaces by position) are read by
 * [LegacyBackup] and given ids by [LegacyMapper]. Version 6 adds the words of its note a task was extracted from
 * (`source`, only when there are some); a task from version 5 has none. Version 7 adds when a note was made
 * (`createdAt`, ISO-8601, only when it is known); a note from an older file has no date. Version 8 added the
 * "bookmark" note type, its web link and page kept as Markdown in the body; bookmarks have gone since, and a
 * "bookmark" (or a "list", of earlier versions) reads as a note with its text as it is.
 */
object Backup {
    private const val FORMAT = "pallino-backup"
    const val VERSION = 8

    /**
     * [relativeDates]: days counted from the day the file is imported instead of real dates, so a demo's "today"
     * is always today. Without [withSettings] the preferences (and the user) are left out, and importing the
     * file keeps the phone's.
     */
    fun write(store: DataEditor, relativeDates: Boolean = false, withSettings: Boolean = true, today: LocalDate = store.today): String {
        val base = if (relativeDates) today.toEpochDay() else 0L
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", store.clock.instant().toString())
        if (relativeDates) root.put("relativeDates", true)
        if (withSettings) root.put("settings", JSONObject(store.settingsSnapshot()))
        root.put("spaces", JSONArray(store.spaces.map(::spaceJson)))
        root.put("projects", JSONArray(store.projects.map(::projectJson)))
        root.put("places", JSONArray(store.places.map { p -> JSONObject().put("id", p.id.value).put("name", p.name) }))
        root.put("tasks", JSONArray(store.tasks.map { taskJson(it, base) }))
        root.put("notes", JSONArray(store.notes.map(::noteJson)))
        return root.toString(2)
    }

    /** A task; its days as epoch days, or as days from [base] (an epoch day) for relative dates. */
    fun taskJson(t: Task, base: Long = 0): JSONObject = JSONObject()
        .put("id", t.id.value).put("space", t.space.value).put("title", t.title).put("desc", t.desc)
        .put("due", t.day?.let { it.toEpochDay() - base } ?: JSONObject.NULL).put("time", t.time)
        .put("deadline", t.deadline?.let { it.toEpochDay() - base } ?: JSONObject.NULL)
        .put("deadlineTime", t.deadlineTime)
        .put("prio", t.prio).apply { t.duration?.let { put("durationMinutes", it.toMinutes()) } }.put("tags", JSONArray(t.tags)).put("who", t.who).put("location", t.location)
        .put("done", t.done).apply { if (t.started) put("started", true) }.put("noteId", t.noteId?.value ?: JSONObject.NULL).put("parentId", t.parentId?.value ?: JSONObject.NULL)
        .put("projectId", t.projectId?.value ?: JSONObject.NULL)
        .put("reminders", JSONArray(t.reminders.map { it.encode() }))
        .put("recurrence", t.recurrence?.let(RecurrenceCodec::json) ?: JSONObject.NULL)
        .put("habit", HabitCodec.json(t.habit))
        .apply { if (t.source.isNotEmpty()) put("source", t.source) }

    fun spaceJson(s: Space): JSONObject = JSONObject()
        .put("id", s.id.value).put("name", s.name).put("palette", s.palette).put("prompt", s.prompt)
        .put("people", JSONArray(s.people.map { JSONObject().put("name", it.name).put("role", it.role) }))

    fun spaceFrom(o: JSONObject) = Space(
        o.getString("name"), o.optInt("palette"), o.optString("prompt"),
        o.optJSONArray("people")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Person(it.getString("name"), it.optString("role")) } }
        }.orEmpty(),
        o.optString("id").takeIf { it.isNotEmpty() }?.let(::SpaceId) ?: SpaceId.new(),
    )

    fun noteJson(n: Note): JSONObject = JSONObject()
        .put("id", n.id.value).put("space", n.space.value).put("title", n.title).put("body", n.body)
        .put("pinned", n.pinned).put("tags", JSONArray(n.tags)).put("projectId", n.projectId?.value ?: JSONObject.NULL)
        .put("type", n.type.key).put("archived", n.archived)
        .apply { n.createdAt?.let { put("createdAt", it.toString()) } }

    /** The icon only when there is one: an earlier version reads the rest as before. */
    fun projectJson(p: Project): JSONObject = JSONObject().put("id", p.id.value).put("space", p.space.value).put("name", p.name)
        .apply { if (p.icon.isNotEmpty()) put("icon", p.icon) }

    fun projectFrom(o: JSONObject) = Project(ProjectId(o.getString("id")), SpaceId(o.getString("space")), o.getString("name"), o.optString("icon"))

    private fun strings(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }
    private fun JSONObject.stringOrNull(key: String) = if (!has(key) || isNull(key)) null else getString(key)

    /** A task from [taskJson]; [base] is added to its days (today's epoch day for relative dates). */
    fun taskFrom(o: JSONObject, base: Long = 0) = Task(
        id = TaskId(o.getString("id")),
        space = SpaceId(o.getString("space")),
        title = o.getString("title"),
        desc = o.optString("desc"),
        day = if (o.isNull("due")) null else LocalDate.ofEpochDay(base + o.getLong("due")),
        time = o.optString("time"),
        deadline = if (o.isNull("deadline")) null else LocalDate.ofEpochDay(base + o.getLong("deadline")),
        deadlineTime = o.optString("deadlineTime"),
        prio = o.optInt("prio", 4),
        // from a minute to a day, as the app writes them; anything else is no duration
        duration = o.optLong("durationMinutes").takeIf { it in 1..MAX_DURATION_MINUTES }?.let(Duration::ofMinutes),
        tags = strings(o.optJSONArray("tags")),
        who = o.optString("who"),
        location = o.optString("location"),
        done = o.optBoolean("done"),
        started = o.optBoolean("started"),
        noteId = o.stringOrNull("noteId")?.let(::NoteId),
        parentId = o.stringOrNull("parentId")?.let(::TaskId),
        projectId = o.stringOrNull("projectId")?.let(::ProjectId),
        reminders = strings(o.optJSONArray("reminders")).mapNotNull(::decodeReminder),
        recurrence = RecurrenceCodec.read(o.optJSONObject("recurrence")),
        habit = HabitCodec.read(o.optJSONObject("habit")),
        source = o.optString("source"),
    )

    fun noteFrom(o: JSONObject) = Note(
        NoteId(o.getString("id")), SpaceId(o.getString("space")), o.getString("title"), o.getString("body"), o.optBoolean("pinned"),
        strings(o.optJSONArray("tags")), o.stringOrNull("projectId")?.let(::ProjectId),
        NoteType.of(o.optString("type")),
        o.optBoolean("archived"),
        o.stringOrNull("createdAt")?.let { runCatching { Instant.parse(it) }.getOrNull() },
    )

    /** The name of a backup's JSON in a zip that carries the pictures of its notes too. */
    const val ZIP_ENTRY = "backup.json"

    /**
     * A backup to save as a file: the JSON alone when its notes show no picture (as backups always were), otherwise a
     * zip of it ([ZIP_ENTRY]) and the pictures in img/, which [picture] gives. Never the pictures as text in the JSON.
     */
    fun file(json: String, picture: (String) -> ByteArray?): ByteArray? {
        val files = imageFiles(json)
        if (files.isEmpty()) return null
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(ZIP_ENTRY))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            writePictures(zip, files, picture)
        }
        return out.toByteArray()
    }

    /** The JSON of a backup zip ([file]), or null for a zip that isn't one. */
    fun fromZip(bytes: ByteArray): String? = java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
        generateSequence { zip.nextEntry }.firstOrNull { it.name == ZIP_ENTRY }?.let { zip.readBytes().toString(Charsets.UTF_8) }
    }?.takeIf(::isBackup)

    fun isBackup(text: String): Boolean =
        text.trimStart().startsWith("{") && runCatching { JSONObject(text).optString("format") == FORMAT }.getOrDefault(false)

    /**
     * What a backup holds. [settings] is null for a file without preferences (the demo), whose import keeps the
     * phone's; [trash] comes only from the old app's database ([me.pallino.data.legacy.LegacyImporter]).
     */
    class Contents(
        val tasks: List<Task>,
        val notes: List<Note>,
        val settings: Map<String, String>?,
        val exportedAt: String,
        val spaces: List<Space>,
        val projects: List<Project> = emptyList(),
        val places: List<Place> = emptyList(),
        val trash: List<Trashed> = emptyList(),
    )

    fun read(text: String, today: LocalDate = LocalDate.now()): Contents {
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a Pallino backup" }
        if (root.optInt("version", 1) < 5) return LegacyMapper.map(LegacyBackup.read(root, today))
        // relative dates count from today, as they're read
        val base = if (root.optBoolean("relativeDates")) today.toEpochDay() else 0L
        fun objects(key: String) = root.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
        return Contents(
            tasks = objects("tasks").map { taskFrom(it, base) },
            notes = objects("notes").map(::noteFrom),
            settings = root.optJSONObject("settings")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } },
            exportedAt = root.optString("exportedAt"),
            spaces = objects("spaces").map(::spaceFrom),
            projects = objects("projects").map(::projectFrom),
            places = objects("places").map { Place(PlaceId(it.getString("id")), it.getString("name")) },
            trash = objects("trash").mapNotNull(TrashCodec::read),
        )
    }
}
