package com.gabriele.pallino.data.legacy

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.gabriele.pallino.data.HabitCodec
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.RecurrenceCodec
import com.gabriele.pallino.data.decodeReminders
import com.gabriele.pallino.data.encodeReminders
import com.gabriele.pallino.data.legacyWho
import com.gabriele.pallino.logic.stripLinkMarkers
import java.time.LocalDate
import java.util.UUID

/**
 * The SQLite database of Pallino up to 0.14 (version 14 of `pallino.db`), now only read once to move its data into
 * the Room database ([LegacyImporter]). It is opened on a copy: the upgrades below bring an older copy to version 14
 * without touching the original. Spaces were referred to by position and tasks by number; [LegacyMapper] gives them
 * ids. [write] makes such a database, as the old app did, for tests.
 */
class LegacyDatabase(context: Context, name: String = FILE) : SQLiteOpenHelper(context, name, null, 14) {

    override fun onCreate(db: SQLiteDatabase) {
        createTasks(db, "tasks")
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminders TEXT NOT NULL DEFAULT ''")
        addDeadlineTime(db)
        addHabits(db)
        createNotes(db, "notes")
        db.execSQL("ALTER TABLE notes ADD COLUMN project_id TEXT")
        addNoteType(db)
        addNoteArchived(db)
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        createSpacesAndProjects(db)
        addColumn(db, "spaces", "people", "TEXT NOT NULL DEFAULT ''")
        createPlaces(db)
        createTrash(db)
    }

    /** The trash: one row per deletion, as JSON ([TrashCodec]); [id] is when, so newest is highest. */
    private fun createTrash(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE trash (id INTEGER PRIMARY KEY, data TEXT NOT NULL)")
    }

    /** Tasks; [due] is null for a task with no date. */
    private fun createTasks(db: SQLiteDatabase, name: String) {
        db.execSQL(
            """CREATE TABLE $name (
                id INTEGER PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                descr TEXT NOT NULL, due INTEGER, time TEXT NOT NULL, deadline INTEGER,
                prio INTEGER NOT NULL, tags TEXT NOT NULL, who TEXT NOT NULL, location TEXT NOT NULL, done INTEGER NOT NULL,
                note_id TEXT, parent_id INTEGER, project_id TEXT)""",
        )
    }

    private fun createPlaces(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE places (id TEXT PRIMARY KEY, pos INTEGER NOT NULL, name TEXT NOT NULL)")
    }

    private fun createSpacesAndProjects(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE spaces (pos INTEGER PRIMARY KEY, name TEXT NOT NULL, palette INTEGER NOT NULL, prompt TEXT NOT NULL)")
        db.execSQL("CREATE TABLE projects (id TEXT PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, name TEXT NOT NULL)")
    }

    private fun createNotes(db: SQLiteDatabase, name: String) {
        db.execSQL(
            """CREATE TABLE $name (
                id TEXT PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                body TEXT NOT NULL, pinned INTEGER NOT NULL, tags TEXT NOT NULL DEFAULT '')""",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // notes gained their own tags and linked tasks
            db.execSQL("ALTER TABLE notes ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE notes ADD COLUMN tasks TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 3) {
            // Notes get UUIDs and the link moves onto the task (note_id), one way. The "^12" markers
            // version 2 wrote at the end of to-dos are taken out of the text and become task → note links.
            db.execSQL("ALTER TABLE tasks ADD COLUMN note_id TEXT")
            createNotes(db, "notes_v3")
            db.rawQuery("SELECT id, pos, space, title, body, pinned, tags, tasks FROM notes", null).use { c ->
                while (c.moveToNext()) {
                    val uuid = UUID.randomUUID().toString()
                    val body = c.getString(4)
                    db.insertOrThrow("notes_v3", null, ContentValues().apply {
                        put("id", uuid)
                        put("pos", c.getInt(1))
                        put("space", c.getInt(2))
                        put("title", c.getString(3))
                        put("body", stripLinkMarkers(body))
                        put("pinned", c.getInt(5))
                        put("tags", c.getString(6))
                    })
                    val linked = c.getString(7).split(',').mapNotNull { it.trim().toIntOrNull() } +
                        Regex("\\^(\\d+)\\s*$", RegexOption.MULTILINE).findAll(body).map { it.groupValues[1].toInt() }
                    linked.distinct().forEach { taskId ->
                        db.execSQL("UPDATE tasks SET note_id = ? WHERE id = ?", arrayOf<Any>(uuid, taskId))
                    }
                }
            }
            db.execSQL("DROP TABLE notes")
            db.execSQL("ALTER TABLE notes_v3 RENAME TO notes")
        }
        if (oldVersion < 4) {
            // subtasks
            db.execSQL("ALTER TABLE tasks ADD COLUMN parent_id INTEGER")
        }
        if (oldVersion < 5) {
            // spaces you can create, each with its prompt; projects for tasks and notes
            db.execSQL("ALTER TABLE tasks ADD COLUMN project_id TEXT")
            db.execSQL("ALTER TABLE notes ADD COLUMN project_id TEXT")
            createSpacesAndProjects(db)
        }
        if (oldVersion < 6) {
            // known locations
            createPlaces(db)
        }
        if (oldVersion < 7) {
            // a task may have no date: "due" can be null (SQLite can't relax a column, so the table is rebuilt)
            createTasks(db, "tasks_v7")
            val cols = "id, pos, space, title, descr, due, time, deadline, prio, tags, who, location, done, note_id, parent_id, project_id"
            db.execSQL("INSERT INTO tasks_v7 ($cols) SELECT $cols FROM tasks")
            db.execSQL("DROP TABLE tasks")
            db.execSQL("ALTER TABLE tasks_v7 RENAME TO tasks")
        }
        if (oldVersion < 8) {
            // reminders ("at 2026-10-27T09:00", "before 30", comma separated)
            db.execSQL("ALTER TABLE tasks ADD COLUMN reminders TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 9) createTrash(db)
        if (oldVersion < 10) addNoteType(db)
        if (oldVersion < 11) peopleByName(db)
        // v12 was two changes on two branches, the deadline's time and the archive of notes: a phone that had one of them
        // is at v12 without the other. v13 has both, whichever v12 it was.
        if (oldVersion < 13) {
            addDeadlineTime(db)
            addNoteArchived(db)
        }
        if (oldVersion < 14) addHabits(db)
    }

    private fun addHabits(db: SQLiteDatabase) {
        addColumn(db, "tasks", "recurrence", "TEXT NOT NULL DEFAULT ''")
        addColumn(db, "tasks", "habit", "TEXT NOT NULL DEFAULT ''")
    }

    /**
     * v11: each space has its people, and a task says who it is for by name. The old codes ("G" for you, "L" and
     * "M" for the people the app had built in) become "me" and names; the store then gives each space the people
     * its tasks have (DataEditor.peopleOfTasks).
     */
    private fun peopleByName(db: SQLiteDatabase) {
        addColumn(db, "spaces", "people", "TEXT NOT NULL DEFAULT ''")
        listOf("G", "L", "M").forEach { code -> db.execSQL("UPDATE tasks SET who = ? WHERE who = ?", arrayOf(legacyWho(code), code)) }
    }

    /**
     * A database from a newer build (a test build from a branch, then a release over it) opens as it is: its
     * changes only add columns, which this build doesn't read and [rewrite] keeps. Migrations stay safe to run twice
     * ([addColumn]).
     */
    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** v12 (on its branch, v13 for all): a deadline can have a time ("5:00 PM", like a task's); empty, as for every deadline before, is any time that day. */
    private fun addDeadlineTime(db: SQLiteDatabase) = addColumn(db, "tasks", "deadline_time", "TEXT NOT NULL DEFAULT ''")

    /** Notes know whether they are text or a list ("note", "list"). */
    private fun addNoteType(db: SQLiteDatabase) = addColumn(db, "notes", "type", "TEXT NOT NULL DEFAULT 'note'")

    /** v12 (on its branch, v13 for all): notes can be in the archive. */
    private fun addNoteArchived(db: SQLiteDatabase) = addColumn(db, "notes", "archived", "INTEGER NOT NULL DEFAULT 0")

    /** ALTER TABLE … ADD COLUMN, unless the column is there already (a database that went down and up again). */
    private fun addColumn(db: SQLiteDatabase, table: String, column: String, definition: String) {
        if (column !in columns(db, table)) db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
    }

    private fun columns(db: SQLiteDatabase, table: String): List<String> = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
        generateSequence { if (c.moveToNext()) c.getString(c.getColumnIndexOrThrow("name")) else null }.toList()
    }

    /** Whether the old app saved [what] ("tasks", "notes"…) at least once: tables start empty. */
    private fun saved(db: SQLiteDatabase, what: String) = setting(db, "saved_$what") == "1"

    private fun setting(db: SQLiteDatabase, key: String): String? =
        db.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    /** Everything the database holds, as the old app had it. */
    fun read(): LegacyContents {
        val db = readableDatabase
        val tasks = if (!saved(db, "tasks")) null else db.rawQuery("SELECT * FROM tasks ORDER BY pos", null).use { c ->
            buildList<LegacyTask> {
                while (c.moveToNext()) {
                    fun col(name: String) = c.getColumnIndexOrThrow(name)
                    fun text(name: String): String? = if (c.isNull(col(name))) null else c.getString(col(name))
                    fun long(name: String): Long? = if (c.isNull(col(name))) null else c.getLong(col(name))
                    add(
                        LegacyTask(
                            id = c.getInt(col("id")),
                            space = c.getInt(col("space")),
                            title = c.getString(col("title")),
                            desc = c.getString(col("descr")),
                            day = long("due")?.let(LocalDate::ofEpochDay),
                            time = c.getString(col("time")),
                            deadline = long("deadline")?.let(LocalDate::ofEpochDay),
                            deadlineTime = text("deadline_time").orEmpty(),
                            prio = c.getInt(col("prio")),
                            tags = c.getString(col("tags")).split(',').filter { it.isNotBlank() },
                            who = legacyWho(c.getString(col("who"))),
                            location = c.getString(col("location")),
                            done = c.getInt(col("done")) == 1,
                            noteId = text("note_id"),
                            parentId = long("parent_id")?.toInt(),
                            projectId = text("project_id"),
                            reminders = decodeReminders(text("reminders").orEmpty()),
                            recurrence = RecurrenceCodec.decode(text("recurrence").orEmpty()),
                            habit = HabitCodec.decode(text("habit").orEmpty()),
                        ),
                    )
                }
            }
        }
        val notes = if (!saved(db, "notes")) null else db.rawQuery("SELECT * FROM notes ORDER BY pos", null).use { c ->
            buildList<LegacyNote> {
                while (c.moveToNext()) {
                    fun col(name: String) = c.getColumnIndexOrThrow(name)
                    add(
                        LegacyNote(
                            id = c.getString(col("id")),
                            space = c.getInt(col("space")),
                            title = c.getString(col("title")),
                            body = c.getString(col("body")),
                            pinned = c.getInt(col("pinned")) == 1,
                            tags = c.getString(col("tags")).split(',').filter { it.isNotBlank() },
                            projectId = if (c.isNull(col("project_id"))) null else c.getString(col("project_id")),
                            type = NoteType.of(c.getString(col("type"))),
                            archived = c.getInt(col("archived")) == 1,
                        ),
                    )
                }
            }
        }
        val spaces = if (!saved(db, "spaces")) null else db.rawQuery("SELECT name, palette, prompt, people FROM spaces ORDER BY pos", null).use { c ->
            buildList<LegacySpace> { while (c.moveToNext()) add(LegacySpace(c.getString(0), c.getInt(1), c.getString(2), decodePeople(c.getString(3)))) }
        }
        val projects = if (!saved(db, "projects")) emptyList() else db.rawQuery("SELECT id, space, name FROM projects ORDER BY pos", null).use { c ->
            buildList<LegacyProject> { while (c.moveToNext()) add(LegacyProject(c.getString(0), c.getInt(1), c.getString(2))) }
        }
        val places = if (!saved(db, "places")) emptyList() else db.rawQuery("SELECT id, name FROM places ORDER BY pos", null).use { c ->
            buildList<Place> { while (c.moveToNext()) add(Place(PlaceId(c.getString(0)), c.getString(1))) }
        }
        val trash = db.rawQuery("SELECT data FROM trash ORDER BY id DESC", null).use { c ->
            buildList<String> { while (c.moveToNext()) add(c.getString(0)) }
        }
        // "saved_*" are bookkeeping flags, not preferences
        val settings = db.rawQuery("SELECT key, value FROM settings WHERE key NOT LIKE 'saved_%'", null).use { c ->
            buildMap<String, String> { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }
        return LegacyContents(tasks, notes, spaces, projects, places, settings, trash)
    }

    /** A space's people in its column: one per line, "name<TAB>role" (a line without a tab has no role). */
    private fun encodePeople(people: List<Person>) =
        people.joinToString("\n") { p -> p.name.replace(Regex("[\t\n]"), " ") + if (p.role.isBlank()) "" else "\t" + p.role.replace(Regex("[\t\n]"), " ") }

    private fun decodePeople(text: String) =
        text.split('\n').filter { it.isNotBlank() }.map { Person(it.substringBefore('\t'), it.substringAfter('\t', "")) }

    /** Writes [contents] as the old app did (each table rewritten, with its "saved" flag): for tests of the import. */
    fun write(contents: LegacyContents) = writableDatabase.transaction {
        fun rewrite(table: String, rows: List<ContentValues>?) {
            if (rows == null) return
            delete(table, null, null)
            rows.forEach { insertOrThrow(table, null, it) }
            insertWithOnConflict("settings", null, ContentValues().apply { put("key", "saved_$table"); put("value", "1") }, SQLiteDatabase.CONFLICT_REPLACE)
        }
        rewrite("tasks", contents.tasks?.mapIndexed { i, t ->
            ContentValues().apply {
                put("id", t.id); put("pos", i); put("space", t.space); put("title", t.title); put("descr", t.desc)
                put("due", t.day?.toEpochDay()); put("time", t.time); put("deadline", t.deadline?.toEpochDay())
                put("deadline_time", t.deadlineTime); put("prio", t.prio); put("tags", t.tags.joinToString(","))
                put("who", t.who); put("location", t.location); put("done", if (t.done) 1 else 0)
                put("note_id", t.noteId); put("parent_id", t.parentId); put("project_id", t.projectId)
                put("reminders", encodeReminders(t.reminders)); put("recurrence", RecurrenceCodec.encode(t.recurrence))
                put("habit", HabitCodec.encode(t.habit))
            }
        })
        rewrite("notes", contents.notes?.mapIndexed { i, n ->
            ContentValues().apply {
                put("id", n.id); put("pos", i); put("space", n.space); put("title", n.title); put("body", n.body)
                put("pinned", if (n.pinned) 1 else 0); put("tags", n.tags.joinToString(",")); put("project_id", n.projectId)
                put("type", n.type.key); put("archived", if (n.archived) 1 else 0)
            }
        })
        rewrite("spaces", contents.spaces?.mapIndexed { i, s ->
            ContentValues().apply { put("pos", i); put("name", s.name); put("palette", s.palette); put("prompt", s.prompt); put("people", encodePeople(s.people)) }
        })
        rewrite("projects", contents.projects.mapIndexed { i, p ->
            ContentValues().apply { put("id", p.id); put("pos", i); put("space", p.space); put("name", p.name) }
        })
        rewrite("places", contents.places.mapIndexed { i, p ->
            ContentValues().apply { put("id", p.id.value); put("pos", i); put("name", p.name) }
        })
        delete("trash", null, null)
        contents.trash.forEachIndexed { i, json -> insert("trash", null, ContentValues().apply { put("id", contents.trash.size - i); put("data", json) }) }
        contents.settings?.forEach { (k, v) ->
            insertWithOnConflict("settings", null, ContentValues().apply { put("key", k); put("value", v) }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    companion object {
        /** The old app's database file. */
        const val FILE = "pallino.db"
    }
}
