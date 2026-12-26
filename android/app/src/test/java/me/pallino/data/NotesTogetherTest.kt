package me.pallino.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Several notes deleted one after the other and put back in one change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotesTogetherTest {
    private val data = TestData()
    private val c = data.container

    private suspend fun space() = c.spaces.observeSpaces().first().first().id
    private suspend fun ids() = c.notes.observeNotes().first().map { it.id }
    private suspend fun titles() = c.notes.observeNotes().first().map { it.title }
    private suspend fun fourNotes(): List<NoteId> {
        val space = space()
        listOf("A", "B", "C", "D").forEach { c.notes.add(Note(NoteId.new(), space, it, "Text")) }
        return ids()
    }

    @Test fun notesDeletedTogetherComeBackWhereTheyWereWithTheirTasks() = runBlocking {
        val notes = fourNotes()
        val order = titles()
        val task = c.tasks.add(Task(TaskId.new(), space(), "Linked", noteId = notes[1]))
        // whichever order they were selected in
        for (picked in listOf(listOf(notes[3], notes[1]), listOf(notes[1], notes[3]))) {
            val entries = picked.mapNotNull { c.notes.delete(it) }
            assertEquals(listOf(order[0], order[2]), titles())
            assertNull(c.tasks.observeTasks().first().single { it.id == task.id }.noteId)
            assertEquals(2, c.trash.restore(entries))
            assertEquals(order, titles())
            assertEquals(notes[1], c.tasks.observeTasks().first().single { it.id == task.id }.noteId)
            assertTrue(c.trash.observeTrash().first().isEmpty())
        }
    }

    @Test fun eachNoteDeletedTogetherHasAnEntryAndCanComeBackAlone() = runBlocking {
        val notes = fourNotes()
        val entries = notes.take(2).mapNotNull { c.notes.delete(it) }
        assertEquals(2, entries.toSet().size)
        assertEquals(2, c.trash.observeTrash().first().size)
        assertTrue(c.trash.restore(entries.first()))
        assertEquals(3, ids().size)
        assertEquals(listOf(entries.last()), c.trash.observeTrash().first().map { it.id })
    }

    @Test fun whatIsGoneAlreadyIsSkipped() = runBlocking {
        val notes = fourNotes()
        val entries = listOfNotNull(c.notes.delete(notes[0]))
        assertEquals(1, c.trash.restore(entries + 42L))
        assertNull(c.notes.delete(NoteId("gone")))
        assertEquals(0, c.trash.restore(emptyList()))
    }

    @Test fun archivingLeavesTemplatesOut() = runBlocking {
        val notes = fourNotes()
        val template = c.notes.add(Note(NoteId.new(), space(), "Template", "Text", type = NoteType.Template))
        (notes.take(2) + template.id).forEach { c.notes.archive(it) }
        val all = c.notes.observeNotes().first().associateBy { it.id }
        assertTrue(all.getValue(notes[0]).archived && all.getValue(notes[1]).archived)
        assertFalse(all.getValue(notes[2]).archived)
        assertFalse(all.getValue(template.id).archived)
        notes.take(2).forEach { c.notes.archive(it, archived = false) }
        assertTrue(c.notes.observeNotes().first().none { it.archived })
    }
}
