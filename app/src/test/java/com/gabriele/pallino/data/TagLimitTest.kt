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
        val s = AppStore()
        val t = s.addTask(p.toTask(sid(0)))
        assertEquals("Revise chapter two", t.title)
        s.updateTask(t.copy(tags = t.tags + "late"))
        assertEquals(listOf("thesis", "exam", "draft"), s.task(t.id)!!.tags)
    }

    @Test
    fun aNoteOrAListTakesTagsWhileThereIsRoom() {
        val s = AppStore()
        val note = s.addNote(Note(NoteId(""), sid(0), "Thesis #thesis", "Ideas #research #reading #later"))
        assertEquals(listOf("thesis", "research", "reading"), note.tags)
        assertEquals("Ideas", note.body)
        // full: a tag written later doesn't get in
        s.updateNote(note.copy(body = "Ideas #new"))
        s.commitNote(note.id)
        assertEquals(listOf("thesis", "research", "reading"), s.note(note.id)!!.tags)
        val list = s.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk #a #b\n- [ ] bread #c #d", type = NoteType.List))
        assertEquals(listOf("a", "b", "c"), list.tags)
        assertEquals("- [ ] milk\n- [ ] bread", list.body)
    }

    @Test
    fun aSubtaskTakesTheParentsTagsFirst() {
        val s = AppStore()
        val parent = s.addTask(Task(tid(0), sid(0), "Charity dinner", tags = listOf("dinner", "rotaract")))
        val sub = s.addSubtask(parent.id, Task(tid(0), sid(0), "Print the menus", tags = listOf("print", "shop")))!!
        assertEquals(listOf("dinner", "rotaract", "print"), sub.tags)
        val other = s.addTask(Task(tid(0), sid(0), "Book the band", tags = listOf("music", "call")))
        s.setParent(other.id, parent.id)
        assertEquals(listOf("dinner", "rotaract", "music"), s.task(other.id)!!.tags)
    }
}
