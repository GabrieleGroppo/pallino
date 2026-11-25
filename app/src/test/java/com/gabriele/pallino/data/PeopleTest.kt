package com.gabriele.pallino.data

import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.logic.TaskParse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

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
        // and you when it says nobody
        assertEquals(ME, add(s, "Buy the candles").who)
    }

    @Test
    fun aTaskIsYoursUnlessItSaysWhoItIsForHoweverItIsMade() {
        val s = store()
        val parent = add(s, "Organise the party @luca")
        assertEquals(ME, s.addSubtask(parent.id, Task(tid(0), sid(0), "Book the hall"))!!.who)
        assertEquals("Anna Maria", s.addSubtask(parent.id, Task(tid(0), sid(0), "Print the menu", who = "anna"))!!.who)
        // extracted from a note, and listed in the front matter of one imported
        val note = s.addNote(Note(NoteId(""), sid(0), "Meeting", "Call the caterer. Luca pays the deposit."))
        val made = s.addProposed(
            listOf(Proposed(Task(tid(1), sid(0), "Call the caterer", noteId = note.id)), Proposed(Task(tid(2), sid(0), "Pay the deposit", who = "Luca", noteId = note.id))),
            listOf(0, 1), null,
        )
        assertEquals(listOf(ME, "Luca"), made.map { it.who })
        s.importNotes(listOf(ImportedNote("Menu", emptyList(), listOf("Buy the rice"), "Risotto")), sid(0))
        assertEquals(ME, s.tasks.first { it.title == "Buy the rice" }.who)
    }

    @Test
    fun nobodyIsStillAChoiceAndNothingMadeBeforeChanges() {
        val s = store()
        val t = add(s, "Buy the candles")
        s.updateTask(t.copy(who = ""))
        assertEquals("", s.task(t.id)!!.who)
        // ticked, deleted and put back, it stays nobody's
        s.setDone(t.id)
        assertTrue(s.restore(s.deleteTree(t.id)))
        assertEquals("", s.tasks.first { it.title == "Buy the candles" }.who)
    }

    @Test
    fun theRemindersOfSomeoneElsesTaskAreTheirsToTakeOff() {
        val s = store()
        val nine = LocalDateTime.of(2026, 11, 25, 9, 0)
        fun task(text: String) = s.addTask(TaskParse(text).toTask(sid(0)).copy(reminders = listOf(Reminder.At(nine), Reminder.Before(10))))
        val mine = task("Call the bank")
        val lucas = task("Call the caterer @luca")
        val nobodys = task("Water the plants").also { s.updateTask(it.copy(who = "")) }
        s.dropPastReminders(nine.plusMinutes(1))
        assertEquals(listOf(Reminder.Before(10)), s.task(mine.id)!!.reminders)
        assertEquals(listOf(Reminder.Before(10)), s.task(nobodys.id)!!.reminders)
        // Luca's phone may not have shown it yet
        assertEquals(listOf(Reminder.At(nine), Reminder.Before(10)), s.task(lucas.id)!!.reminders)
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

    /** A second space, with as many people as it can hold. */
    private fun DataEditor.spaceFullOfPeople(): SpaceId {
        val space = addSpace("Club", 2)
        repeat(com.gabriele.pallino.data.spaces.MAX_PEOPLE) { assertTrue(addPerson(space, "Person $it")) }
        return space
    }

    @Test
    fun aSpaceHoldsUpToThirtyPeople() {
        val s = store()
        val club = s.spaceFullOfPeople()
        assertEquals(30, s.peopleIn(club).size)
        assertFalse(s.addPerson(club, "One more"))
        assertEquals(30, s.peopleIn(club).size)
        // another space isn't full, and with one gone there is room again
        assertTrue(s.addPerson(sid(0), "Elsewhere"))
        s.removePerson(club, "Person 0")
        assertTrue(s.addPerson(club, "One more"))
    }

    @Test
    fun aTaskForSomeoneNewInAFullSpaceIsForNobodyAndSomeoneKnownStillWorks() {
        val s = store()
        val club = s.spaceFullOfPeople()
        assertEquals("", s.addTask(Task(tid(0), club, "Bring chairs", who = "Stranger")).who)
        assertEquals("Person 3", s.addTask(Task(tid(0), club, "Bring tables", who = "person 3")).who)
        assertEquals(30, s.peopleIn(club).size)
    }

    @Test
    fun undoingARemovalIsNotLimited() {
        val s = store()
        val club = s.spaceFullOfPeople()
        val removed = s.removePerson(club, "Person 0")!!
        assertTrue(s.addPerson(club, "Someone else"))
        s.restorePerson(removed)
        assertEquals(31, s.peopleIn(club).size)
        assertFalse(s.addPerson(club, "One more"))
    }
}
