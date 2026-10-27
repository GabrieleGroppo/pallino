package com.gabriele.taskapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ListNoteTest {
    @Test
    fun tickingAnItemOfAListMovesItToTheBottom() {
        val s = AppStore()
        val list = s.addNote(Note("", 0, "Shopping", "- [ ] milk\n- [ ] bread\n- [ ] eggs"))
        s.toggleTodo(list.id, 0)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [x] milk", s.note(list.id)!!.body)
        // unticked, it goes back among the open ones (last of them)
        s.toggleTodo(list.id, 2)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [ ] milk", s.note(list.id)!!.body)
    }

    @Test
    fun toDosInANoteThatIsNotAListStayWhereTheyAre() {
        val s = AppStore()
        val note = s.addNote(Note("", 0, "Dinner", "Menu\n- [ ] risotto\n- [ ] dessert"))
        s.toggleTodo(note.id, 1)
        assertEquals("Menu\n- [x] risotto\n- [ ] dessert", s.note(note.id)!!.body)
    }
}
