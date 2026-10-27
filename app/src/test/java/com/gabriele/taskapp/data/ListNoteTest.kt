package com.gabriele.taskapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ListNoteTest {
    @Test
    fun tickingAnItemOfAListMovesItToTheBottom() {
        val s = AppStore()
        val list = s.addNote(Note("", 0, "Shopping", "- [ ] milk\n  - [ ] skimmed\n- [ ] bread\n- [ ] eggs", type = NoteType.List))
        s.toggleTodo(list.id, 0)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [x] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
        // unticked, it goes back among the open ones (last of them)
        s.toggleTodo(list.id, 2)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [ ] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
    }

    @Test
    fun toDosInATextNoteStayWhereTheyAre() {
        val s = AppStore()
        val note = s.addNote(Note("", 0, "Dinner", "- [ ] risotto\n- [ ] dessert"))
        s.toggleTodo(note.id, 0)
        assertEquals("- [x] risotto\n- [ ] dessert", s.note(note.id)!!.body)
    }
}
