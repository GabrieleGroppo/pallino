package com.gabriele.pallino.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.demoStore
import com.gabriele.pallino.data.tid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Collections

/** Which screens and changes read the texts of the notes: only those that need them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteTextReadsTest {
    private val queries: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), PallinoDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }
        .setQueryCallback({ sql, _ -> queries += sql }, { it.run() })
        .build()

    private val c = AppContainer(RoomStore(db, io = Dispatchers.Unconfined).also { demoStore(RoomPersistence(db)); it.prepare() }, FakeAccountRepository())

    /** The queries since the last call that read the texts of the notes (note_bodies, since version 10). */
    private fun textReads(): List<String> = synchronized(queries) {
        queries.filter { Regex("(?i)\\bfrom\\s+`?note_bodies\\b|\\bbody\\b").containsMatchIn(it) }.also { queries.clear() }
    }

    @Test
    fun openingNotesReadsNoText() = runBlocking {
        textReads()
        // what NotesViewModel combines
        c.notes.observeNoteHeaders().first()
        c.spaces.observeSpaces().first()
        c.projects.observeProjects().first()
        c.settings.observeNotesPreferences().first()
        assertEquals(emptyList<String>(), textReads())
        // what needs them still reads them
        c.notes.observeNotes().first()
        assertTrue(textReads().isNotEmpty())
    }

    @Test
    fun changingASpaceOrAPreferenceReadsNoText() = runBlocking {
        val space = c.spaces.getSpaces().first()
        textReads()
        c.spaces.update(space.copy(name = "Renamed"))
        c.spaces.addPerson(space.id, "Bruno")
        c.settings.updateSettings { it.copy(firstName = "Ada") }
        c.settings.setCurrentSpace(space.id)
        c.tasks.getTask(tid(1))
        assertEquals(emptyList<String>(), textReads())
    }
}
