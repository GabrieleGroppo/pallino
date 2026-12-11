package com.gabriele.pallino.data

import com.gabriele.pallino.logic.extractTasks
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListNoteTest {
    @Test
    fun tickingAnItemOfAListMovesItToTheBottom() {
        val s = editor()
        val list = s.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk\n  - [ ] skimmed\n- [ ] bread\n- [ ] eggs", type = NoteType.List))
        s.toggleTodo(list.id, 0)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [x] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
        // unticked, it goes back among the open ones (last of them)
        s.toggleTodo(list.id, 2)
        assertEquals("- [ ] bread\n- [ ] eggs\n- [ ] milk\n  - [ ] skimmed", s.note(list.id)!!.body)
    }

    @Test
    fun toDosInATextNoteStayWhereTheyAre() {
        val s = editor()
        val note = s.addNote(Note(NoteId(""), sid(0), "Dinner", "- [ ] risotto\n- [ ] dessert"))
        s.toggleTodo(note.id, 0)
        assertEquals("- [x] risotto\n- [ ] dessert", s.note(note.id)!!.body)
    }

    @Test
    fun toDosInAListThatKeepsTheTickedAtTheBottomGoThere() {
        val s = editor()
        val note = s.addNote(Note(NoteId(""), sid(0), "Shop", "Shop\n<!-- pallino: done-last -->\n- [ ] milk\n- [ ] bread\n- [x] eggs"))
        s.toggleTodo(note.id, 2)
        assertEquals("Shop\n<!-- pallino: done-last -->\n- [ ] bread\n- [x] milk\n- [x] eggs", s.note(note.id)!!.body)
        // unticked, it goes back among the open ones (last of them)
        s.toggleTodo(note.id, 4)
        assertEquals("Shop\n<!-- pallino: done-last -->\n- [ ] bread\n- [ ] eggs\n- [x] milk", s.note(note.id)!!.body)
    }

    @Test
    fun extractingAListMakesSubtasksOfItsSubItems() {
        val s = editor()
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
    @Test
    fun aSubItemAddedUnderAnItemThatIsAlreadyATaskBecomesItsSubtask() {
        val s = editor()
        val list = s.addNote(Note(NoteId(""), sid(0), "Party", "- [ ] Cake\n  - [ ] Candles\n- [ ] Music", type = NoteType.List))
        s.addProposed(extractTasks(list, s.tasks), listOf(0, 1, 2), null)
        val cake = s.tasks.first { it.title == "Cake" }
        s.updateNote(list.copy(body = list.body.replace("Candles", "Candles\n  - [ ] Matches") + "\n  - [ ] Speakers"))
        val again = extractTasks(s.note(list.id)!!, s.tasks)
        assertEquals(listOf("Matches", "Speakers"), again.map { it.task.title })
        assertEquals(listOf(cake.id, s.tasks.first { it.title == "Music" }.id), again.map { it.under?.id })
        assertEquals(listOf(null, null), again.map { it.parent })
        // "Music" became a subtask in the meantime: nothing goes under a subtask, so "Speakers" is a task of its own
        s.setParent(s.tasks.first { it.title == "Music" }.id, cake.id)
        s.addProposed(again, listOf(0, 1), null)
        assertEquals(cake.id, s.tasks.first { it.title == "Matches" }.parentId)
        assertNull(s.tasks.first { it.title == "Speakers" }.parentId)
    }

    @Test
    fun aLineChangedSinceItsTaskWasMadeProposesTheChangeAndSavesItOnlyIfTheTaskIsAsItWas() {
        val s = editor()
        val note = s.addNote(Note(NoteId(""), sid(0), "Calls", "- [ ] Call Luca at 8am\n- [ ] Book the room !!"))
        s.addProposed(extractTasks(note, s.tasks), listOf(0, 1), null)
        assertEquals(setOf("- [ ] Call Luca at 8am", "- [ ] Book the room !!"), s.tasksForNote(note.id).map { it.source }.toSet())
        // nothing changed: nothing to propose
        assertTrue(extractTasks(s.note(note.id)!!, s.tasks).isEmpty())
        s.updateNote(s.note(note.id)!!.copy(body = "- [ ] Call Luca at 9am\n- [ ] Book the room !!"))
        val call = s.tasks.first { it.title == "Call Luca" }
        val change = extractTasks(s.note(note.id)!!, s.tasks).single()
        assertEquals(call, change.replaces)
        assertEquals(call.copy(time = "9:00 AM", source = "- [ ] Call Luca at 9am"), change.task)
        assertEquals(listOf(call.copy(time = "9:00 AM", source = "- [ ] Call Luca at 9am")), s.addProposed(listOf(change), listOf(0), null, s.note(note.id)))
        assertEquals("9:00 AM", s.task(call.id)!!.time)
        // a task changed meanwhile is left as it is
        s.updateNote(s.note(note.id)!!.copy(body = "- [ ] Call Luca at 10am\n- [ ] Book the room !!"))
        val again = extractTasks(s.note(note.id)!!, s.tasks)
        s.updateTask(s.task(call.id)!!.copy(desc = "About the report"))
        assertTrue(s.addProposed(again, listOf(0), null, s.note(note.id)).isEmpty())
        assertEquals("9:00 AM", s.task(call.id)!!.time)
        // a change can't go under a task, nor be another task
        assertTrue(s.addProposed(listOf(again[0].copy(parent = 0)), listOf(0), null).isEmpty())
        assertTrue(s.addProposed(listOf(again[0].copy(task = again[0].task.copy(id = TaskId.new()))), listOf(0), null).isEmpty())
    }

    @Test fun reviewedProposalsAreAtomicWhenSourceChangesAndKeepEditsAndHierarchy() {
        val s = editor()
        val source = s.addNote(Note(NoteId.new(), s.spaces.first().id, "Test", "- [ ] Parent\n  - [ ] Child"))
        val proposals = extractTasks(source, emptyList()).map { it.copy(task = it.task.copy(day = java.time.LocalDate.of(2026, 11, 3))) }
        s.updateNote(source.copy(body = "Changed"))
        assertEquals(emptyList<Task>(), s.addProposed(proposals, listOf(0, 1), null, source))
        assertEquals(0, s.tasks.size)
        s.updateNote(source)
        val edited = proposals.mapIndexed { index, p -> if (index == 0) p.copy(task = p.task.copy(title = "Edited parent")) else p }
        val made = s.addProposed(edited, listOf(0, 1, 1), null, source)
        assertEquals(2, made.size)
        assertEquals(made[0].id, made[1].parentId)
        assertEquals("Edited parent", made[0].title)
        assertEquals(java.time.LocalDate.of(2026, 11, 3), made[0].day)
        assertEquals(source, s.note(source.id))
        assertTrue(s.addProposed(edited, listOf(0, 1), null, source).isEmpty())
    }

    @Test fun invalidHierarchySavesNothing() {
        val s = editor()
        val source = s.addNote(Note(NoteId.new(), s.spaces.first().id, "Test", "- [ ] Parent\n  - [ ] Child"))
        val proposals = extractTasks(source, emptyList()).mapIndexed { index, p -> if (index == 0) p.copy(parent = 1) else p }
        assertTrue(s.addProposed(proposals, listOf(0, 1), null, source).isEmpty())
        assertTrue(s.tasks.isEmpty())
    }

}
