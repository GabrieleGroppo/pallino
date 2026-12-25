package me.pallino.data.local

import androidx.test.core.app.ApplicationProvider
import me.pallino.data.Note
import me.pallino.data.NoteId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a change to the notes leaves for the sync, by every way a note is written. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteSyncMarksTest {
    private val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val data = RoomStore(db, io = Dispatchers.Unconfined).also { it.prepare() }
    @After fun close() = db.close()

    private suspend fun row(id: NoteId) = data.editWithSync { _, dao -> dao.noteSync(listOf(id.value)).singleOrNull() }
    private suspend fun settled(id: NoteId, base: Long = 0) = data.editWithSync { _, dao ->
        dao.upsertNoteSync(listOf(dao.noteSync(listOf(id.value)).single().copy(pending = false, textPending = false, baseRevision = base, textBaseRevision = base)))
    }
    private suspend fun made(): NoteId = data.edit { addNote(Note(NoteId.new(), spaces.first().id, "Plan", "first")).id }

    @Test fun aNewNoteGoesWhole() = runBlocking {
        val id = made()
        val r = row(id)!!
        assertTrue(r.pending && r.textPending)
    }

    @Test fun pinningIsTheHeaderOnlyAndWritingTheTextToo() = runBlocking {
        val id = made()
        settled(id, base = 3)
        data.edit { updateNote(note(id)!!.copy(pinned = true)) }
        row(id)!!.let { assertTrue(it.pending && !it.textPending) }
        settled(id, base = 4)
        // the way the editor saves one note
        data.updateNote(data.edit { note(id)!! }.copy(body = "second"))
        row(id)!!.let { assertTrue(!it.pending && it.textPending) }
    }

    @Test fun theTextItWasChangedFromIsKeptUntilItGoes() = runBlocking {
        val id = made()
        // the account never had it: there is nothing to go on from
        assertEquals(null, row(id)!!.textBase)
        settled(id, base = 3)
        data.edit { updateNote(note(id)!!.copy(pinned = true)) }
        assertEquals(null, row(id)!!.textBase)
        data.updateNote(data.edit { note(id)!! }.copy(body = "second"))
        data.edit { updateNote(note(id)!!.copy(body = "third")) }
        assertEquals("Plan\nfirst", row(id)!!.textBase)
        // one the account refused isn't its own
        data.editWithSync { _, dao -> dao.upsertNoteSync(listOf(dao.noteSync(listOf(id.value)).single().copy(pending = false, textPending = false, error = "body"))) }
        data.edit { updateNote(note(id)!!.copy(body = "fourth")) }
        assertEquals("Plan\nfirst", row(id)!!.textBase)
        data.edit { deleteNotes(listOf(id)) }
        assertEquals(null, row(id)!!.textBase)
    }

    @Test fun aChangeToAnotherNoteLeavesThisOneAsItWas() = runBlocking {
        val id = made()
        settled(id, base = 3)
        // a new note at the top moves this one down the list: that isn't a change of it
        val other = data.edit { addNote(Note(NoteId.new(), spaces.first().id, "Other", "x")).id }
        data.edit { updateNote(note(other)!!.copy(pinned = true)) }
        row(id)!!.let { assertTrue(!it.pending && !it.textPending) }
    }

    @Test fun aDeletionIsToldOnlyForANoteTheAccountHad() = runBlocking {
        val kept = made()
        val local = made()
        settled(kept, base = 3)
        data.edit { deleteNotes(listOf(kept, local)) }
        row(kept)!!.let { assertTrue(it.pending && it.deletedAt != null) }
        assertEquals(null, row(local))
        // back from the trash: it goes again, from the revision of its deletion
        data.edit { restoreAll(trash.map { it.id }) }
        row(kept)!!.let { assertTrue(it.pending && it.textPending && it.deletedAt == null && it.baseRevision == 3L) }
    }
}
