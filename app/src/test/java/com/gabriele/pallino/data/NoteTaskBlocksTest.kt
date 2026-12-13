package com.gabriele.pallino.data

import com.gabriele.pallino.logic.buildNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tasks in notes, as blocks: ticked from there, renamed and deleted where they are, in several notes at once. */
class NoteTaskBlocksTest {
    private fun setUp(): Triple<DataEditor, Task, Note> {
        val s = editor()
        val t = s.addTask(Task(TaskId.new(), sid(0), "Call Marco"))
        val n = s.addNote(buildNote(sid(0), "Plan", "# Plan\n[[ts:${t.id.value}|Call Marco]]"))
        return Triple(s, s.task(t.id)!!, s.note(n.id)!!)
    }

    @Test fun tickingTheBlockTicksTheTask() {
        val (s, t, n) = setUp()
        s.toggleTodo(n.id, 1)
        assertTrue(s.task(t.id)!!.done)
        // the note's text says nothing of it
        assertEquals(n.body, s.note(n.id)!!.body)
        s.toggleTodo(n.id, 1)
        assertFalse(s.task(t.id)!!.done)
    }

    @Test fun aTaskRenamedRenamesItsBlocksInEveryNote() {
        val (s, t, n) = setUp()
        val other = s.addNote(buildNote(sid(0), "Meeting", "notes\n[[ts:${t.id.value}|Call Marco]]"))
        s.updateTask(t.copy(title = "Call Marco back"))
        assertEquals("# Plan\n[[ts:${t.id.value}|Call Marco back]]", s.note(n.id)!!.body)
        assertEquals("notes\n[[ts:${t.id.value}|Call Marco back]]", s.note(other.id)!!.body)
    }

    @Test fun theTitleKeptInTheNoteIsNeverReadBack() {
        val (s, t, n) = setUp()
        s.updateNote(n.copy(body = "# Plan\n[[ts:${t.id.value}|Something else]]"))
        assertEquals("Call Marco", s.task(t.id)!!.title)
    }

    @Test fun aTaskCanBeInSeveralNotesAndInOneTwice() {
        val (s, t, n) = setUp()
        val line = "[[ts:${t.id.value}|Call Marco]]"
        s.updateNote(n.copy(body = n.body + "\n" + line))
        assertEquals("# Plan\n$line\n$line", s.note(n.id)!!.body)
        val other = s.addNote(buildNote(sid(0), "Other", line))
        assertEquals(line, s.note(other.id)!!.body)
        // its note is still the one it was made in
        assertEquals(t.noteId, s.task(t.id)!!.noteId)
    }

    @Test fun aTaskDeletedLeavesATodoWhereverItWas() {
        val (s, t, n) = setUp()
        val other = s.addNote(buildNote(sid(0), "Other", "[[ts:${t.id.value}|Call Marco]]"))
        s.setDone(t.id)
        s.deleteTask(t.id)
        assertEquals("# Plan\n- [x] Call Marco", s.note(n.id)!!.body)
        assertEquals("- [x] Call Marco", s.note(other.id)!!.body)
    }

    @Test fun aBlockWhoseTaskIsGoneTicksAsATodo() {
        val s = editor()
        val n = s.addNote(buildNote(sid(0), "Plan", "[[ts:missing|Gone]]"))
        s.toggleTodo(n.id, 0)
        assertEquals("- [x] Gone", s.note(n.id)!!.body)
    }

    @Test fun aTaskMadeOnAddForANoteIsItsAndABlockWhereTheCursorWas() {
        val s = editor()
        val n = s.addNote(buildNote(sid(0), "Plan", "# Plan\nintro\n\nend").copy(tags = listOf("trip")))
        val t = s.addTask(Task(TaskId.new(), sid(0), "Book hotel", tags = listOf("money")))
        // the cursor on the empty line: the block takes it
        s.addTaskBlock(n.id, "# Plan\nintro\n".length, t.id)
        assertTrue(s.note(n.id)!!.body.startsWith("# Plan\nintro\n[[ts:${t.id.value}|Book hotel]]\nend"))
        assertEquals(n.id, s.task(t.id)!!.noteId)
        assertEquals(listOf("money", "trip"), s.task(t.id)!!.tags)
        // on a line with words: under it
        val u = s.addTask(Task(TaskId.new(), sid(0), "Pack"))
        s.addTaskBlock(n.id, 3, u.id)
        assertEquals("# Plan\n[[ts:${u.id.value}|Pack]]\nintro", s.note(n.id)!!.body.split('\n').take(3).joinToString("\n"))
    }
}
