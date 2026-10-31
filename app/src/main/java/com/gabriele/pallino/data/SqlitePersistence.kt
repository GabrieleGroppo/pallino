package com.gabriele.pallino.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.gabriele.pallino.logic.stripLinkMarkers
import java.time.LocalDate
import java.util.UUID

/**
 * Local SQLite database. Lists are small, so each save rewrites the table in one transaction, which also
 * keeps the on-screen order. Due days are stored as absolute dates (epoch days): a task due "today"
 * shows as overdue tomorrow instead of moving along with the calendar.
 */
class SqlitePersistence(context: Context) : SQLiteOpenHelper(context, "pallino.db", null, 14), Persistence {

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
     * its tasks have (AppStore.peopleOfTasks).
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

    override fun loadTrash(): List<Trashed> =
        readableDatabase.rawQuery("SELECT data FROM trash ORDER BY id DESC", null).use { c ->
            buildList { while (c.moveToNext()) TrashCodec.decode(c.getString(0))?.let(::add) }
        }

    override fun saveTrash(trash: List<Trashed>) = writableDatabase.transaction {
        delete("trash", null, null)
        trash.forEach { e -> insert("trash", null, ContentValues().apply { put("id", e.id); put("data", TrashCodec.encode(e)) }) }
    }

    private fun today() = LocalDate.now().toEpochDay()

    /** Tables start empty; this flag tells "never saved" apart from "the user deleted everything". */
    private fun saved(what: String) = getSetting("saved_$what") == "1"

    override fun loadTasks(): List<Task>? {
        if (!saved("tasks")) return null
        val today = today()
        return readableDatabase.rawQuery("SELECT * FROM tasks ORDER BY pos", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val deadlineCol = c.getColumnIndexOrThrow("deadline")
                    val dueCol = c.getColumnIndexOrThrow("due")
                    val noteCol = c.getColumnIndexOrThrow("note_id")
                    val parentCol = c.getColumnIndexOrThrow("parent_id")
                    val projectCol = c.getColumnIndexOrThrow("project_id")
                    add(
                        Task(
                            id = c.getInt(c.getColumnIndexOrThrow("id")),
                            space = c.getInt(c.getColumnIndexOrThrow("space")),
                            title = c.getString(c.getColumnIndexOrThrow("title")),
                            desc = c.getString(c.getColumnIndexOrThrow("descr")),
                            day = if (c.isNull(dueCol)) null else (c.getLong(dueCol) - today).toInt(),
                            time = c.getString(c.getColumnIndexOrThrow("time")),
                            deadline = if (c.isNull(deadlineCol)) null else (c.getLong(deadlineCol) - today).toInt(),
                            deadlineTime = c.getString(c.getColumnIndexOrThrow("deadline_time")),
                            prio = c.getInt(c.getColumnIndexOrThrow("prio")),
                            tags = c.getString(c.getColumnIndexOrThrow("tags")).split(',').filter { it.isNotBlank() },
                            who = c.getString(c.getColumnIndexOrThrow("who")),
                            location = c.getString(c.getColumnIndexOrThrow("location")),
                            done = c.getInt(c.getColumnIndexOrThrow("done")) == 1,
                            noteId = if (c.isNull(noteCol)) null else c.getString(noteCol),
                            parentId = if (c.isNull(parentCol)) null else c.getInt(parentCol),
                            projectId = if (c.isNull(projectCol)) null else c.getString(projectCol),
                            recurrence = RecurrenceCodec.decode(c.getString(c.getColumnIndexOrThrow("recurrence"))),
                            habit = HabitCodec.decode(c.getString(c.getColumnIndexOrThrow("habit"))),
                            reminders = decodeReminders(c.getString(c.getColumnIndexOrThrow("reminders"))),
                        ),
                    )
                }
            }
        }
    }

    override fun loadNotes(): List<Note>? {
        if (!saved("notes")) return null
        return readableDatabase.rawQuery("SELECT * FROM notes ORDER BY pos", null).use { c ->
            buildList {
                val projectCol = c.getColumnIndexOrThrow("project_id")
                val typeCol = c.getColumnIndexOrThrow("type")
                while (c.moveToNext()) {
                    add(
                        Note(
                            id = c.getString(c.getColumnIndexOrThrow("id")),
                            space = c.getInt(c.getColumnIndexOrThrow("space")),
                            title = c.getString(c.getColumnIndexOrThrow("title")),
                            body = c.getString(c.getColumnIndexOrThrow("body")),
                            pinned = c.getInt(c.getColumnIndexOrThrow("pinned")) == 1,
                            tags = c.getString(c.getColumnIndexOrThrow("tags")).split(',').filter { it.isNotBlank() },
                            projectId = if (c.isNull(projectCol)) null else c.getString(projectCol),
                            type = NoteType.of(c.getString(typeCol)),
                            archived = c.getInt(c.getColumnIndexOrThrow("archived")) == 1,
                        ),
                    )
                }
            }
        }
    }

    override fun loadSpaces(): List<Space>? {
        if (!saved("spaces")) return null
        return readableDatabase.rawQuery("SELECT name, palette, prompt, people FROM spaces ORDER BY pos", null).use { c ->
            buildList { while (c.moveToNext()) add(Space(c.getString(0), c.getInt(1), c.getString(2), decodePeople(c.getString(3)))) }
        }
    }

    /** A space's people in its column: one per line, "name<TAB>role" (a line without a tab has no role). */
    private fun encodePeople(people: List<Person>) =
        people.joinToString("\n") { p -> p.name.replace(Regex("[\t\n]"), " ") + if (p.role.isBlank()) "" else "\t" + p.role.replace(Regex("[\t\n]"), " ") }

    private fun decodePeople(text: String) =
        text.split('\n').filter { it.isNotBlank() }.map { Person(it.substringBefore('\t'), it.substringAfter('\t', "")) }

    override fun saveSpaces(spaces: List<Space>) {
        rewrite("spaces", "spaces", spaces.mapIndexed { i, s ->
            ContentValues().apply {
                put("pos", i)
                put("name", s.name)
                put("palette", s.palette)
                put("prompt", s.prompt)
                put("people", encodePeople(s.people))
            }
        })
    }

    override fun loadProjects(): List<Project>? {
        if (!saved("projects")) return null
        return readableDatabase.rawQuery("SELECT id, space, name FROM projects ORDER BY pos", null).use { c ->
            buildList { while (c.moveToNext()) add(Project(c.getString(0), c.getInt(1), c.getString(2))) }
        }
    }

    override fun saveProjects(projects: List<Project>) {
        rewrite("projects", "projects", projects.mapIndexed { i, p ->
            ContentValues().apply {
                put("id", p.id)
                put("pos", i)
                put("space", p.space)
                put("name", p.name)
            }
        })
    }

    override fun loadPlaces(): List<Place>? {
        if (!saved("places")) return null
        return readableDatabase.rawQuery("SELECT id, name FROM places ORDER BY pos", null).use { c ->
            buildList { while (c.moveToNext()) add(Place(c.getString(0), c.getString(1))) }
        }
    }

    override fun savePlaces(places: List<Place>) {
        rewrite("places", "places", places.mapIndexed { i, p ->
            ContentValues().apply {
                put("id", p.id)
                put("pos", i)
                put("name", p.name)
            }
        })
    }

    override fun saveTasks(tasks: List<Task>) {
        val today = today()
        rewrite("tasks", "tasks", tasks.mapIndexed { i, t ->
            ContentValues().apply {
                put("id", t.id)
                put("pos", i)
                put("space", t.space)
                put("title", t.title)
                put("descr", t.desc)
                if (t.day != null) put("due", today + t.day) else putNull("due")
                put("time", t.time)
                if (t.deadline != null) put("deadline", today + t.deadline) else putNull("deadline")
                put("deadline_time", t.deadlineTime)
                put("prio", t.prio)
                put("tags", t.tags.joinToString(","))
                put("who", t.who)
                put("location", t.location)
                put("done", if (t.done) 1 else 0)
                if (t.noteId != null) put("note_id", t.noteId) else putNull("note_id")
                if (t.parentId != null) put("parent_id", t.parentId) else putNull("parent_id")
                if (t.projectId != null) put("project_id", t.projectId) else putNull("project_id")
                put("reminders", encodeReminders(t.reminders))
                put("recurrence", RecurrenceCodec.encode(t.recurrence))
                put("habit", HabitCodec.encode(t.habit))
            }
        })
    }

    override fun saveNotes(notes: List<Note>) {
        rewrite("notes", "notes", notes.mapIndexed { i, n ->
            ContentValues().apply {
                put("id", n.id)
                put("pos", i)
                put("space", n.space)
                put("title", n.title)
                put("body", n.body)
                put("pinned", if (n.pinned) 1 else 0)
                put("tags", n.tags.joinToString(","))
                if (n.projectId != null) put("project_id", n.projectId) else putNull("project_id")
                put("type", n.type.key)
                put("archived", if (n.archived) 1 else 0)
            }
        })
    }

    private fun rewrite(table: String, flag: String, rows: List<ContentValues>) {
        writableDatabase.transaction {
            val kept = othersColumns(this, table, rows)
            delete(table, null, null)
            rows.forEach { row ->
                kept[row.getAsString("id")]?.let(row::putAll)
                insertOrThrow(table, null, row)
            }
            putSetting(this, "saved_$flag", "1")
        }
    }

    /**
     * The columns of [table] that this build doesn't write (another build's, from a branch), by
     * row id, so that a rewrite keeps them and going from one build to another and back loses nothing.
     */
    private fun othersColumns(db: SQLiteDatabase, table: String, rows: List<ContentValues>): Map<String, ContentValues> {
        val written = rows.firstOrNull()?.keySet() ?: return emptyMap()
        val others = columns(db, table) - written
        if ("id" !in written || others.isEmpty()) return emptyMap()
        return db.rawQuery("SELECT id, ${others.joinToString()} FROM $table", null).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    put(c.getString(0), ContentValues().apply {
                        others.forEachIndexed { i, column ->
                            when (c.getType(i + 1)) {
                                Cursor.FIELD_TYPE_NULL -> putNull(column)
                                Cursor.FIELD_TYPE_INTEGER -> put(column, c.getLong(i + 1))
                                Cursor.FIELD_TYPE_FLOAT -> put(column, c.getDouble(i + 1))
                                Cursor.FIELD_TYPE_BLOB -> put(column, c.getBlob(i + 1))
                                else -> put(column, c.getString(i + 1))
                            }
                        }
                    })
                }
            }
        }
    }

    override fun getSetting(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    override fun setSetting(key: String, value: String) = putSetting(writableDatabase, key, value)

    // "saved_*" are bookkeeping flags (see [saved]), not preferences
    override fun allSettings(): Map<String, String> =
        readableDatabase.rawQuery("SELECT key, value FROM settings WHERE key NOT LIKE 'saved_%'", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    override fun clearSettings() {
        writableDatabase.delete("settings", "key NOT LIKE 'saved_%'", null)
    }

    private fun putSetting(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "settings", null,
            ContentValues().apply {
                put("key", key)
                put("value", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }
}
