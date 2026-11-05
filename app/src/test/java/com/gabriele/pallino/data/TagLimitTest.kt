package com.gabriele.pallino.data

import com.gabriele.pallino.logic.TaskParse
import org.junit.Assert.assertEquals
import org.junit.Test

class TagLimitTest {
    @Test
    fun aTaskKeepsItsFirstThreeTags() {
        val p = TaskParse("Revise chapter two #thesis #exam #draft #late #Thesis")
        assertEquals(listOf("thesis", "exam", "draft"), p.tags)
        assertEquals("#thesis +2", p.tagVal)
        // the others leave the title all the same
        val s = editor()
        val t = s.addTask(p.toTask(sid(0)))
        assertEquals("Revise chapter two", t.title)
        s.updateTask(t.copy(tags = t.tags + "late"))
        assertEquals(listOf("thesis", "exam", "draft"), s.task(t.id)!!.tags)
    }

    @Test
    fun aNoteOrAListTakesTheTagsWrittenWhileThereIsRoom() {
        val s = editor()
        val note = s.addNote(Note(NoteId(""), sid(0), "Thesis #thesis", "Ideas #research #reading #later"))
        assertEquals(listOf("thesis", "research", "reading"), note.tags)
        // the tags stay written where they are, in the title and in the text
        assertEquals("Thesis #thesis", note.title)
        assertEquals("Ideas #research #reading #later", note.body)
        // full: a tag written later doesn't get in
        s.updateNote(note.copy(body = "Ideas #research #reading #new"))
        s.commitNote(note.id)
        assertEquals(listOf("thesis", "research", "reading"), s.note(note.id)!!.tags)
        assertEquals("Ideas #research #reading #new", s.note(note.id)!!.body)
        val list = s.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk #a #b\n- [ ] bread #c #d", type = NoteType.List))
        assertEquals(listOf("a", "b", "c"), list.tags)
        assertEquals("- [ ] milk #a #b\n- [ ] bread #c #d", list.body)
    }

    @Test
    fun tagsKeptApartFromTheTextGoBackIntoIt() {
        val s = editor()
        // from a file or a backup: tags apart from the text, as older versions kept them
        val note = s.addNote(Note(NoteId(""), sid(0), "Thesis ideas", "- [ ] Ask Rossi", tags = listOf("thesis", "research")))
        assertEquals("- [ ] Ask Rossi\n\n#thesis #research", note.body)
        assertEquals(listOf("thesis", "research"), note.tags)
        // a note saved by an older version, then settled
        s.updateNote(note.copy(body = "- [ ] Ask Rossi"))
        s.commitNote(note.id)
        assertEquals(note, s.note(note.id))
        // settling again changes nothing
        s.commitNote(note.id)
        assertEquals(note, s.note(note.id))
        // a line of a list would be an item: in the title
        val list = s.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk", tags = listOf("groceries"), type = NoteType.List))
        assertEquals("Shopping #groceries", list.title)
        assertEquals("- [ ] milk", list.body)
        assertEquals(listOf("groceries"), list.tags)
        // a tag that can't be written as a #tag stays as it was
        val odd = s.addNote(Note(NoteId(""), sid(0), "Odd", "Text", tags = listOf("two words")))
        assertEquals("Text", odd.body)
        assertEquals(listOf("two words"), odd.tags)
    }

    @Test
    fun aSubtaskTakesTheParentsTagsFirst() {
        val s = editor()
        val parent = s.addTask(Task(tid(0), sid(0), "Charity dinner", tags = listOf("dinner", "rotaract")))
        val sub = s.addSubtask(parent.id, Task(tid(0), sid(0), "Print the menus", tags = listOf("print", "shop")))!!
        assertEquals(listOf("dinner", "rotaract", "print"), sub.tags)
        val other = s.addTask(Task(tid(0), sid(0), "Book the band", tags = listOf("music", "call")))
        s.setParent(other.id, parent.id)
        assertEquals(listOf("dinner", "rotaract", "music"), s.task(other.id)!!.tags)
    }
}
