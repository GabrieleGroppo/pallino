package com.gabriele.pallino.data.legacy

import com.gabriele.pallino.data.HabitCodec
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.RecurrenceCodec
import com.gabriele.pallino.data.decodeReminder
import com.gabriele.pallino.data.legacyWho
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Backups written up to version 4, and the old app's trash entries: tasks by number, spaces by position. Every field
 * a version didn't have takes the meaning it had then.
 */
object LegacyBackup {
    private fun strings(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }
    private fun JSONObject.stringOrNull(key: String) = if (!has(key) || isNull(key)) null else getString(key)
    private fun JSONObject.objects(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()

    /** A task; [base] is added to its days (today's epoch day for relative dates). */
    fun task(o: JSONObject, base: Long = 0) = LegacyTask(
        id = o.getInt("id"),
        space = o.getInt("space"),
        title = o.getString("title"),
        desc = o.optString("desc"),
        day = if (o.isNull("due")) null else LocalDate.ofEpochDay(base + o.getLong("due")),
        time = o.optString("time"),
        deadline = if (!o.has("deadline") || o.isNull("deadline")) null else LocalDate.ofEpochDay(base + o.getLong("deadline")),
        // older backups have deadlines without a time
        deadlineTime = o.optString("deadlineTime"),
        prio = o.optInt("prio", 4),
        tags = strings(o.optJSONArray("tags")),
        // older backups have codes ("G" for you)
        who = legacyWho(o.optString("who")),
        location = o.optString("location"),
        done = o.optBoolean("done"),
        noteId = o.stringOrNull("noteId"),
        parentId = if (!o.has("parentId") || o.isNull("parentId")) null else o.getInt("parentId"),
        projectId = o.stringOrNull("projectId"),
        reminders = strings(o.optJSONArray("reminders")).mapNotNull(::decodeReminder),
        recurrence = RecurrenceCodec.read(o.optJSONObject("recurrence")),
        habit = HabitCodec.read(o.optJSONObject("habit")),
    )

    fun note(o: JSONObject) = LegacyNote(
        o.getString("id"), o.getInt("space"), o.getString("title"), o.getString("body"), o.optBoolean("pinned"),
        strings(o.optJSONArray("tags")), o.stringOrNull("projectId"),
        // older backups have no type: their notes are text
        NoteType.of(o.optString("type")),
        o.optBoolean("archived"),
    )

    /** A space; people may be plain names, as build 39 wrote them. */
    fun space(o: JSONObject) = LegacySpace(
        o.getString("name"), o.optInt("palette"), o.optString("prompt"),
        o.optJSONArray("people")?.let { a ->
            (0 until a.length()).map { i -> a.optJSONObject(i)?.let { Person(it.getString("name"), it.optString("role")) } ?: Person(a.getString(i)) }
        }.orEmpty(),
    )

    fun project(o: JSONObject) = LegacyProject(o.getString("id"), o.getInt("space"), o.getString("name"))

    /** A backup of version 1 to 4 ([today] is the day relative dates count from). */
    fun read(root: JSONObject, today: LocalDate): LegacyContents {
        // relative dates count from today, as they're read
        val base = if (root.optBoolean("relativeDates")) today.toEpochDay() else 0L
        return LegacyContents(
            tasks = root.objects("tasks").map { task(it, base) },
            notes = root.objects("notes").map(::note),
            // a backup from before spaces could be made has none: the three fixed ones of then
            spaces = root.optJSONArray("spaces")?.let { a -> (0 until a.length()).map { space(a.getJSONObject(it)) } },
            projects = root.objects("projects").map(::project),
            places = root.objects("places").map { Place(PlaceId(it.getString("id")), it.getString("name")) },
            settings = root.optJSONObject("settings")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } },
            exportedAt = root.optString("exportedAt"),
        )
    }

    /** A trash entry as the old app kept it; null for one that can't be read (the old app left those out too). */
    fun trashed(text: String): LegacyTrashed? = runCatching {
        val o = JSONObject(text)
        LegacyTrashed(
            id = o.getLong("id"),
            at = LocalDateTime.parse(o.getString("at")),
            label = o.getString("label"),
            spaceNames = strings(o.optJSONArray("spaceNames")),
            // its epoch days were absolute already ("base" + days from it)
            tasks = o.objects("tasks").map { task(it) },
            taskIndex = o.optInt("taskIndex"),
            notes = o.objects("notes").map(::note),
            noteIndex = o.optInt("noteIndex"),
            projects = o.objects("projects").map(::project),
            projectIndex = o.optInt("projectIndex"),
            space = o.optJSONObject("space")?.let(::space),
            relinks = o.objects("relinks").map { r ->
                LegacyRelink(
                    r.getString("field"), r.getString("before"), r.stringOrNull("after"),
                    if (!r.has("task") || r.isNull("task")) null else r.getInt("task"), r.stringOrNull("note"),
                )
            },
        )
    }.getOrNull()
}
