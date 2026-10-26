package com.gabriele.taskapp.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/**
 * Local SQLite database. Lists are small, so each save rewrites the table in one transaction, which also
 * keeps the on-screen order. Due days are stored as absolute dates (epoch days): a task due "today"
 * shows as overdue tomorrow instead of moving along with the calendar.
 */
class SqlitePersistence(context: Context) : SQLiteOpenHelper(context, "pallino.db", null, 2), Persistence {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tasks (
                id INTEGER PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                descr TEXT NOT NULL, due INTEGER NOT NULL, time TEXT NOT NULL, deadline INTEGER,
                prio INTEGER NOT NULL, tags TEXT NOT NULL, who TEXT NOT NULL, location TEXT NOT NULL, done INTEGER NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE notes (
                id INTEGER PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                body TEXT NOT NULL, pinned INTEGER NOT NULL, tags TEXT NOT NULL DEFAULT '', tasks TEXT NOT NULL DEFAULT '')""",
        )
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // notes gained their own tags and linked tasks
            db.execSQL("ALTER TABLE notes ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE notes ADD COLUMN tasks TEXT NOT NULL DEFAULT ''")
        }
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
                    add(
                        Task(
                            id = c.getInt(c.getColumnIndexOrThrow("id")),
                            space = c.getInt(c.getColumnIndexOrThrow("space")),
                            title = c.getString(c.getColumnIndexOrThrow("title")),
                            desc = c.getString(c.getColumnIndexOrThrow("descr")),
                            day = (c.getLong(c.getColumnIndexOrThrow("due")) - today).toInt(),
                            time = c.getString(c.getColumnIndexOrThrow("time")),
                            deadline = if (c.isNull(deadlineCol)) null else (c.getLong(deadlineCol) - today).toInt(),
                            prio = c.getInt(c.getColumnIndexOrThrow("prio")),
                            tags = c.getString(c.getColumnIndexOrThrow("tags")).split(',').filter { it.isNotBlank() },
                            who = c.getString(c.getColumnIndexOrThrow("who")),
                            location = c.getString(c.getColumnIndexOrThrow("location")),
                            done = c.getInt(c.getColumnIndexOrThrow("done")) == 1,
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
                while (c.moveToNext()) {
                    add(
                        Note(
                            id = c.getInt(c.getColumnIndexOrThrow("id")),
                            space = c.getInt(c.getColumnIndexOrThrow("space")),
                            title = c.getString(c.getColumnIndexOrThrow("title")),
                            body = c.getString(c.getColumnIndexOrThrow("body")),
                            pinned = c.getInt(c.getColumnIndexOrThrow("pinned")) == 1,
                            tags = c.getString(c.getColumnIndexOrThrow("tags")).split(',').filter { it.isNotBlank() },
                            taskIds = c.getString(c.getColumnIndexOrThrow("tasks")).split(',').mapNotNull { it.trim().toIntOrNull() },
                        ),
                    )
                }
            }
        }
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
                put("due", today + t.day)
                put("time", t.time)
                if (t.deadline != null) put("deadline", today + t.deadline) else putNull("deadline")
                put("prio", t.prio)
                put("tags", t.tags.joinToString(","))
                put("who", t.who)
                put("location", t.location)
                put("done", if (t.done) 1 else 0)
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
                put("tasks", n.taskIds.joinToString(","))
            }
        })
    }

    private fun rewrite(table: String, flag: String, rows: List<ContentValues>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(table, null, null)
            rows.forEach { db.insertOrThrow(table, null, it) }
            putSetting(db, "saved_$flag", "1")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun getSetting(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    override fun setSetting(key: String, value: String) = putSetting(writableDatabase, key, value)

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
