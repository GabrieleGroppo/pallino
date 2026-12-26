package me.pallino.data.notes

import me.pallino.data.FakeNoteRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TaskId
import me.pallino.data.Task
import me.pallino.data.SpaceId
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

    /** A link holds within one space, on Pallino Cloud too: the tasks of a note go where it goes. */
    @Test fun aNoteGoesToAnotherSpaceWithItsTasks() = runBlocking {
        val data = TestData()
        val here = data.store.spaces.first().id
        val there = data.store.addSpace("Shop", 2)
        val project = data.store.addProject(here, "Trip")
        val notes = data.container.notes
        val note = notes.add(Note(NoteId(""), here, "Bags", "For the trip", projectId = project.id))
        fun task(title: String, space: SpaceId = here, of: NoteId? = null, parent: TaskId? = null) = data.store.addTask(Task(TaskId.new(), space, title, projectId = project.id.takeIf { space == here }, noteId = of, parentId = parent))
        val pack = task("Pack", of = note.id)
        val socks = task("Socks", parent = pack.id)
        val other = task("Tickets")
        val seat = task("Choose the seats", of = note.id, parent = other.id)
        val elsewhere = task("Ask Anna", there, note.id)

        val moved = notes.moveToSpace(note.id, there)!!
        assertEquals(setOf(pack.id, socks.id, seat.id), moved.map { it.id }.toSet())
        assertEquals(there to null, notes.getNote(note.id)!!.let { it.space to it.projectId })
        val now = data.container.tasks.getTasks().associateBy { it.id }
        fun at(id: TaskId) = now.getValue(id).let { listOf(it.space, it.projectId, it.noteId, it.parentId) }
        assertEquals(listOf(there, null, note.id, null), at(pack.id))
        assertEquals(listOf(there, null, null, pack.id), at(socks.id))
        assertEquals(listOf(there, null, note.id, null), at(seat.id))
        assertEquals(listOf(here, project.id, null, null), at(other.id))
        assertEquals(listOf(there, null, note.id, null), at(elsewhere.id))
        assertNull(notes.moveToSpace(note.id, there))
        assertNull(notes.moveToSpace(note.id, SpaceId("none")))
        // as they were
        data.container.tasks.restore(moved)
        assertEquals(moved.toSet(), data.container.tasks.getTasks().filter { it.id in moved.map { m -> m.id } }.toSet())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FakeNoteRepositoryTest : NoteRepositoryContract() {
    override fun repository() = FakeNoteRepository()
}
