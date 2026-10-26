package com.gabriele.taskapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * A full backup as JSON: every task (with subtasks and note links), every note and every preference.
 * Dates are absolute (epoch days), like in the database, so a backup restored later keeps its real dates.
 */
object Backup {
    private const val FORMAT = "pallino-backup"

    fun write(store: AppStore): String {
        val today = LocalDate.now().toEpochDay()
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", 1)
        root.put("exportedAt", Instant.now().toString())
        root.put("settings", JSONObject(store.settingsSnapshot()))
        root.put("tasks", JSONArray(store.tasks.map { t ->
            JSONObject()
                .put("id", t.id).put("space", t.space).put("title", t.title).put("desc", t.desc)
                .put("due", today + t.day).put("time", t.time).put("deadline", t.deadline?.let { today + it } ?: JSONObject.NULL)
                .put("prio", t.prio).put("tags", JSONArray(t.tags)).put("who", t.who).put("location", t.location)
                .put("done", t.done).put("noteId", t.noteId ?: JSONObject.NULL).put("parentId", t.parentId ?: JSONObject.NULL)
        }))
        root.put("notes", JSONArray(store.notes.map { n ->
            JSONObject()
                .put("id", n.id).put("space", n.space).put("title", n.title).put("body", n.body)
                .put("pinned", n.pinned).put("tags", JSONArray(n.tags))
        }))
        return root.toString(2)
    }

    fun isBackup(text: String): Boolean =
        text.trimStart().startsWith("{") && runCatching { JSONObject(text).optString("format") == FORMAT }.getOrDefault(false)

    class Contents(val tasks: List<Task>, val notes: List<Note>, val settings: Map<String, String>, val exportedAt: String)

    fun read(text: String): Contents {
        val today = LocalDate.now().toEpochDay()
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a Pallino backup" }
        fun strings(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }
        val tasks = root.getJSONArray("tasks").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Task(
                    id = o.getInt("id"),
                    space = o.getInt("space"),
                    title = o.getString("title"),
                    desc = o.optString("desc"),
                    day = (o.getLong("due") - today).toInt(),
                    time = o.optString("time"),
                    deadline = if (o.isNull("deadline")) null else (o.getLong("deadline") - today).toInt(),
                    prio = o.optInt("prio", 4),
                    tags = strings(o.optJSONArray("tags")),
                    who = o.optString("who"),
                    location = o.optString("location"),
                    done = o.optBoolean("done"),
                    noteId = if (o.isNull("noteId")) null else o.getString("noteId"),
                    parentId = if (o.isNull("parentId")) null else o.getInt("parentId"),
                )
            }
        }
        val notes = root.getJSONArray("notes").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Note(o.getString("id"), o.getInt("space"), o.getString("title"), o.getString("body"), o.optBoolean("pinned"), strings(o.optJSONArray("tags")))
            }
        }
        val settings = root.optJSONObject("settings")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } } ?: emptyMap()
        return Contents(tasks, notes, settings, root.optString("exportedAt"))
    }
}
