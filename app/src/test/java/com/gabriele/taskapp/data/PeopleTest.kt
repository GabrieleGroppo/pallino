package com.gabriele.taskapp.data

import com.gabriele.taskapp.logic.TaskParse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private fun store() = AppStore().apply {
        firstName = "Gabriele"
        addPerson(0, "Luca")
        addPerson(0, "Anna Maria")
    }

    private fun add(s: AppStore, text: String) = s.addTask(TaskParse(text).toTask(0))

    @Test
    fun atNameFindsThePersonOfTheSpace() {
        val s = store()
        assertEquals("Luca", add(s, "Call the caterer @luca").who)
        // a first name alone finds the only person who has it
        assertEquals("Anna Maria", add(s, "Book the room @anna").who)
        // you: @me, @io, or your first name
        assertEquals(ME, add(s, "Pay the deposit @me").who)
        assertEquals(ME, add(s, "Pagare la caparra @io").who)
        assertEquals(ME, add(s, "Print the menu @gabriele").who)
        assertEquals("", add(s, "Nobody's").who)
    }

    @Test
    fun aNewNameBecomesAPersonOfTheSpace() {
        val s = store()
        assertEquals("Paolo", add(s, "Bring the speakers @paolo").who)
        assertEquals(listOf("Luca", "Anna Maria", "Paolo"), s.peopleIn(0))
        // not twice, whatever the case
        add(s, "Pick up the cake @PAOLO")
        assertEquals(3, s.peopleIn(0).size)
        assertFalse(s.addPerson(0, "luca"))
        assertFalse(s.addPerson(0, "  "))
        // each space has its own
        assertTrue(s.peopleIn(1).isEmpty())
    }

    @Test
    fun renamingAPersonRenamesTheirTasks() {
        val s = store()
        val t = add(s, "Call the caterer @luca")
        assertTrue(s.renamePerson(0, "Luca", "Luca Rossi"))
        assertEquals("Luca Rossi", s.task(t.id)!!.who)
        assertEquals(listOf("Luca Rossi", "Anna Maria"), s.peopleIn(0))
        // a name already there is refused
        assertFalse(s.renamePerson(0, "Luca Rossi", "anna maria"))
    }

    @Test
    fun removingAPersonLeavesTheirTasksToNobodyUntilUndo() {
        val s = store()
        val t = add(s, "Call the caterer @luca")
        val removed = s.removePerson(0, "Luca")!!
        assertEquals("", s.task(t.id)!!.who)
        assertEquals(listOf("Anna Maria"), s.peopleIn(0))
        s.restorePerson(removed)
        assertEquals("Luca", s.task(t.id)!!.who)
        assertEquals(listOf("Luca", "Anna Maria"), s.peopleIn(0))
    }

    @Test
    fun theOldCodesReadAsYouAndNames() {
        assertEquals(ME, legacyWho("G"))
        assertEquals("Luca", legacyWho("L"))
        assertEquals("Marta", legacyWho("M"))
        assertEquals("Paolo", legacyWho("Paolo"))
        assertEquals("AM", personInitials("Anna Maria"))
        assertEquals("you", whoLabel(ME))
    }
}
