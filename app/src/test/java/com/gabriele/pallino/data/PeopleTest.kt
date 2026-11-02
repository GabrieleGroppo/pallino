package com.gabriele.pallino.data

import com.gabriele.pallino.logic.TaskParse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private fun store() = editor().apply {
        firstName = "Gabriele"
        addPerson(sid(0), "Luca")
        addPerson(sid(0), "Anna Maria")
    }

    private fun add(s: DataEditor, text: String) = s.addTask(TaskParse(text).toTask(sid(0)))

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
        assertEquals(listOf("Luca", "Anna Maria", "Paolo"), s.peopleIn(sid(0)))
        // not twice, whatever the case
        add(s, "Pick up the cake @PAOLO")
        assertEquals(3, s.peopleIn(sid(0)).size)
        assertFalse(s.addPerson(sid(0), "luca"))
        assertFalse(s.addPerson(sid(0), "  "))
        // each space has its own
        assertTrue(s.peopleIn(sid(1)).isEmpty())
    }

    @Test
    fun renamingAPersonRenamesTheirTasks() {
        val s = store()
        val t = add(s, "Call the caterer @luca")
        assertTrue(s.renamePerson(sid(0), "Luca", "Luca Rossi"))
        assertEquals("Luca Rossi", s.task(t.id)!!.who)
        assertEquals(listOf("Luca Rossi", "Anna Maria"), s.peopleIn(sid(0)))
        // a name already there is refused
        assertFalse(s.renamePerson(sid(0), "Luca Rossi", "anna maria"))
    }

    @Test
    fun removingAPersonLeavesTheirTasksToNobodyUntilUndo() {
        val s = store()
        val t = add(s, "Call the caterer @luca")
        s.editPerson(sid(0), "Luca", "Luca", "Prefetto")
        val removed = s.removePerson(sid(0), "Luca")!!
        assertEquals("", s.task(t.id)!!.who)
        assertEquals(listOf("Anna Maria"), s.peopleIn(sid(0)))
        s.restorePerson(removed)
        assertEquals("Luca", s.task(t.id)!!.who)
        assertEquals(listOf("Luca", "Anna Maria"), s.peopleIn(sid(0)))
        // back with their role
        assertEquals("Prefetto", s.personIn(sid(0), "Luca")!!.role)
    }

    @Test
    fun aPersonHasARoleInTheirSpace() {
        val s = store()
        assertTrue(s.editPerson(sid(0), "Luca", "Luca", " Prefetto "))
        assertEquals(Person("Luca", "Prefetto"), s.personIn(sid(0), "Luca"))
        // the role belongs to the space: the same name elsewhere has its own
        val club = s.addSpace("Club", 1)
        s.addPerson(club, "Luca", "Treasurer")
        assertEquals("Treasurer", s.personIn(club, "Luca")!!.role)
        assertEquals("Prefetto", s.personIn(sid(0), "Luca")!!.role)
        // renaming keeps the role, and the tasks follow
        val t = add(s, "Call the caterer @luca")
        assertTrue(s.renamePerson(sid(0), "Luca", "Luca Rossi"))
        assertEquals(Person("Luca Rossi", "Prefetto"), s.personIn(sid(0), "Luca Rossi"))
        assertEquals("Luca Rossi", s.task(t.id)!!.who)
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
