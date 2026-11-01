package com.gabriele.pallino.data

import com.gabriele.pallino.logic.extractTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListNoteTest {
    @Test
    fun tickingAnItemOfAListMovesItToTheBottom() {
        val s = AppStore()
        val list = s.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk\n  - [ ] skimmed\n- [ ] bread\n- [ ] eggs", type = NoteType.List))
        s.toggleTodo(list.id, 0)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [x] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
        // unticked, it goes back among the open ones (last of them)
        s.toggleTodo(list.id, 2)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [ ] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
    }

    @Test
    fun toDosInATextNoteStayWhereTheyAre() {
        val s = AppStore()
        val note = s.addNote(Note(NoteId(""), sid(0), "Dinner", "- [ ] risotto\n- [ ] dessert"))
        s.toggleTodo(note.id, 0)
        assertEquals("- [x] risotto\n- [ ] dessert", s.note(note.id)!!.body)
    }

    @Test
    fun extractingAListMakesSubtasksOfItsSubItems() {
        val s = AppStore()
        val list = s.addNote(
            Note(NoteId(""), sid(0), "Trip", "- [ ] Book the hotel\n  - [ ] Ask for a late check-in\n- [x] Passport\n  - [ ] Photos\n- [ ] Pack", type = NoteType.List),
        )
        val proposed = extractTasks(list, s.tasks)
        assertEquals(listOf("Book the hotel", "Ask for a late check-in", "Photos", "Pack"), proposed.map { it.task.title })
        // under a proposed item: its subtask; under a ticked one (not proposed): a task of its own
        assertEquals(listOf(null, 0, null, null), proposed.map { it.parent })
        val made = s.addProposed(proposed, proposed.indices.toList(), null)
        val hotel = made.first { it.title == "Book the hotel" }
        assertEquals(hotel.id, s.tasks.first { it.title == "Ask for a late check-in" }.parentId)
        assertNull(s.tasks.first { it.title == "Photos" }.parentId)
        assertEquals(4, s.tasksForNote(list.id).size)
        // the parent left out: the sub-item becomes a task of its own
        val other = s.addNote(Note(NoteId(""), sid(0), "Party", "- Cake\n  - Candles", type = NoteType.List))
        val p = extractTasks(other, s.tasks)
        assertEquals(listOf("Cake", "Candles"), p.map { it.task.title })
        s.addProposed(p, listOf(1), null)
        assertNull(s.tasks.first { it.title == "Candles" }.parentId)
    }
}
