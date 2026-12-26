package me.pallino.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import me.pallino.data.Backup
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.demoStore
import me.pallino.data.editor
import me.pallino.data.sid
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Collections

/** What a change writes: the rows it changes, not those that only come after it in the list. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RowsWrittenTest {
    private val queries: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), PallinoDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }
        .setQueryCallback({ sql, _ -> queries += sql }, { it.run() })
        .build()

    init {
        demoStore(RoomPersistence(db))
    }

    /** How many rows of [table] the statements since the last call wrote. */
    private fun written(table: String): Int = synchronized(queries) {
        queries.count { Regex("(?i)^\\s*(insert|update)[^`]*`$table`").containsMatchIn(it) }.also { queries.clear() }
    }

    @Test
    fun aNewNoteOrTaskIsOneRow() {
        written("notes")
        editor(RoomPersistence(db)).addNote(Note(NoteId(""), sid(0), "New", "text"))
        assertEquals(1, written("notes"))
        editor(RoomPersistence(db)).addTask(Task(TaskId(""), sid(0), "New"))
        assertEquals(1, written("tasks"))
    }

    @Test
    fun theOrderShownAndThatOfABackupStayTheSame() {
        val s = editor(RoomPersistence(db))
        val note = s.addNote(Note(NoteId(""), sid(0), "New", "text"))
        val order = editor(RoomPersistence(db)).notes.map { it.id }
        assertEquals(note.id, order.first())
        // a backup made now and restored on another phone has the same order
        val other = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), PallinoDatabase::class.java)
            .allowMainThreadQueries().build()
        val backup = Backup.read(Backup.write(editor(RoomPersistence(db)), withSettings = false))
        editor(RoomPersistence(other)).replaceAll(backup.tasks, backup.notes, null, backup.spaces, backup.projects, backup.places)
        assertEquals(order, editor(RoomPersistence(other)).notes.map { it.id })
        assertEquals(editor(RoomPersistence(db)).tasks.map { it.id }, editor(RoomPersistence(other)).tasks.map { it.id })
        other.close()
    }
}
