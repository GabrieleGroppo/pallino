package me.pallino.data.notes

import me.pallino.data.FakeNoteRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.TestData
import me.pallino.data.sid
import me.pallino.logic.notes.heavyMath
import me.pallino.logic.notes.previewSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What every [NoteRepository] does with the reads of a list (no text) and of one note. */
abstract class NoteRepositoryContract {
    protected abstract fun repository(): NoteRepository

    @Test fun aListReadsTheNotesWithoutTheirTextButWithWhatItGives() = runBlocking {
        val notes = repository()
        val heavy = notes.add(Note(NoteId(""), sid(0), "Analisi", heavyMath(150) + "\n#maths #exam #week #more"))
        val list = notes.add(Note(NoteId(""), sid(0), "Shopping", "- [x] bread\n- [ ] milk"))
        val headers = notes.observeNoteHeaders().first()
        assertEquals(listOf(list.id, heavy.id), headers.map { it.id })
        val h = headers.last()
        assertEquals(previewSource(heavy.body), h.preview)
        assertTrue(h.preview.length < 4000)
        // all the tags written, not only the three a note keeps
        assertEquals(listOf("maths", "exam", "week", "more"), h.filterTags)
        assertEquals(2 to 1, headers.first().let { it.todoTotal to it.todoDone })
    }

    @Test fun whatIsReadRightAfterAWriteHasIt() = runBlocking {
        val notes = repository()
        val note = notes.add(Note(NoteId(""), sid(0), "Draft", "First"))
        notes.update(note.copy(body = "Second #idea"))
        assertEquals("Second #idea", notes.getNote(note.id)!!.body)
        assertEquals("Second #idea", notes.observeNote(note.id).first()!!.body)
        assertEquals(listOf("idea"), notes.observeNoteHeaders().first().single().filterTags)
    }

    @Test fun aNoteThatIsntThereIsNull() = runBlocking {
        val notes = repository()
        assertNull(notes.getNote(NoteId("none")))
        assertNull(notes.observeNote(NoteId("none")).first())
        val note = notes.add(Note(NoteId(""), sid(0), "Gone", "Soon"))
        notes.delete(note.id)
        assertNull(notes.observeNote(note.id).first())
    }

    @Test fun theTemplatesComeWhole() = runBlocking {
        val notes = repository()
        notes.add(Note(NoteId(""), sid(0), "Plain", "Not one"))
        val template = notes.add(Note(NoteId(""), sid(0), "Weekly", "## Done\n\n## Next", type = NoteType.Template))
        assertEquals(listOf(template.id to "## Done\n\n## Next"), notes.observeTemplates().first().map { it.id to it.body })
    }

    @Test fun aChangeToANoteChangedElsewhereKeepsBoth() = runBlocking {
        val notes = repository()
        val was = notes.add(Note(NoteId(""), sid(0), "Trip", "First\n\nSecond\n\nThird"))
        notes.update(was.copy(body = "First, changed here\n\nSecond\n\nThird", pinned = true), was)
        // written from the note as it was, by another page or the sync
        val saved = notes.update(was.copy(title = "Trip to Rome", body = "First\n\nSecond\n\nThird, changed there"), was)
        assertEquals("First, changed here\n\nSecond\n\nThird, changed there", saved?.body)
        assertEquals("Trip to Rome" to true, saved?.let { it.title to it.pinned })
        assertEquals(saved, notes.getNote(was.id))
        // without what it was made to, it is the note
        assertEquals("Mine alone", notes.update(was.copy(body = "Mine alone"))?.body)
        assertEquals(null, notes.update(was.copy(id = NoteId("gone")), was))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomNoteRepositoryTest : NoteRepositoryContract() {
    override fun repository() = TestData().container.notes
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FakeNoteRepositoryTest : NoteRepositoryContract() {
    override fun repository() = FakeNoteRepository()
}
