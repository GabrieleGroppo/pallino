package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.FakeNoteRepository
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.notes.heavyMath
import com.gabriele.pallino.logic.notes.previewSource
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
        val list = notes.add(Note(NoteId(""), sid(0), "Shopping", "- [x] bread\n- [ ] milk", type = NoteType.List))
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
