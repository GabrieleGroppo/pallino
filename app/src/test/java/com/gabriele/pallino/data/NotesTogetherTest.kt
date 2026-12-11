package com.gabriele.pallino.data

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

/** Several notes archived, deleted and put back in one change. */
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
            val entries = c.notes.delete(picked)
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
        val entries = c.notes.delete(notes.take(2))
        assertEquals(2, entries.toSet().size)
        assertEquals(2, c.trash.observeTrash().first().size)
        assertTrue(c.trash.restore(entries.first()))
        assertEquals(3, ids().size)
        assertEquals(listOf(entries.last()), c.trash.observeTrash().first().map { it.id })
    }

    @Test fun whatIsGoneAlreadyIsSkipped() = runBlocking {
        val notes = fourNotes()
        val entries = c.notes.delete(listOf(notes[0], NoteId("gone")))
        assertEquals(1, entries.size)
        assertEquals(1, c.trash.restore(entries + 42L))
        assertTrue(c.notes.delete(listOf(NoteId("gone"))).isEmpty())
        assertEquals(0, c.trash.restore(emptyList()))
    }

    @Test fun archivingTogetherLeavesTemplatesOut() = runBlocking {
        val notes = fourNotes()
        val template = c.notes.add(Note(NoteId.new(), space(), "Template", "Text", type = NoteType.Template))
        c.notes.archive(notes.take(2) + template.id)
        val all = c.notes.observeNotes().first().associateBy { it.id }
        assertTrue(all.getValue(notes[0]).archived && all.getValue(notes[1]).archived)
        assertFalse(all.getValue(notes[2]).archived)
        assertFalse(all.getValue(template.id).archived)
        c.notes.archive(notes.take(2), archived = false)
        assertTrue(c.notes.observeNotes().first().none { it.archived })
    }

    @Test fun pinningTogetherLeavesTemplatesOut() = runBlocking {
        val notes = fourNotes()
        val template = c.notes.add(Note(NoteId.new(), space(), "Template", "Text", type = NoteType.Template))
        c.notes.pin(notes.take(2) + template.id)
        val all = c.notes.observeNotes().first().associateBy { it.id }
        assertTrue(all.getValue(notes[0]).pinned && all.getValue(notes[1]).pinned)
        assertFalse(all.getValue(notes[2]).pinned)
        assertFalse(all.getValue(template.id).pinned)
        c.notes.pin(notes.take(2), pinned = false)
        assertTrue(c.notes.observeNotes().first().none { it.pinned })
    }
}
