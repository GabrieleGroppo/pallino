package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ai.TaskReading
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PrettifiedTest {
    private val tomorrow = LocalDate.of(2026, 12, 11)
    private val monday = LocalDate.of(2026, 12, 14)
    private val written = "devo ritirare il pane domani alle 7"
    private val rules = Task(TaskId("t"), SpaceId("home"), "Devo ritirare il pane", day = tomorrow, time = "7:00 AM", tags = listOf("spesa"), who = "Anna")
    private val read = Prettified.readingOf(rules)

    @Test fun whatTheRulesReadIsWhatTheAiChecks() {
        assertEquals(TaskReading("Devo ritirare il pane", day = tomorrow, time = LocalTime.of(7, 0)), read)
        val all = rules.copy(deadline = monday, deadlineTime = "5:30 PM", prio = 1, location = "Forno")
        assertEquals(TaskReading("Devo ritirare il pane", tomorrow, LocalTime.of(7, 0), monday, LocalTime.of(17, 30), 1, "Forno"), Prettified.readingOf(all))
        // no priority, no place
        assertNull(Prettified.readingOf(rules.copy(prio = 4, location = " ")).let { it.priority ?: it.location })
    }

    @Test fun whereTheyAgreeOnlyTheTitleChangesAndWhatWasWrittenIsKept() {
        val p = Prettified(written, read, read.copy(title = "Ritira il pane"))
        assertTrue(p.disagreements.isEmpty())
        // whoever wins: there is nothing to win
        for (aiWins in listOf(false, true)) {
            assertEquals(rules.copy(title = "Ritira il pane", source = written), p.applyTo(rules, aiWins))
        }
    }

    @Test fun whereTheyDisagreeTheRulesLeaveTheTaskAsWritten() {
        // "per lunedì": by Monday, which the rules read as its day
        val gift = Task(TaskId("g"), SpaceId("home"), "Comprare il regalo per", day = monday)
        val p = Prettified("comprare il regalo per lunedì", Prettified.readingOf(gift), TaskReading("Compra il regalo", deadline = monday))
        assertEquals(listOf(TaskField.Day, TaskField.Deadline), p.disagreements)
        assertFalse(p.changes(aiWins = false))
        // no title without its date on a task that still has it as its day: nothing of the AI's
        assertSame(gift, p.applyTo(gift, aiWins = false))
        assertEquals(gift.copy(title = "Compra il regalo", day = null, deadline = monday, source = "comprare il regalo per lunedì"), p.applyTo(gift, aiWins = true))
    }

    @Test fun theAiWinsOnlyWhereItDisagrees() {
        val p = Prettified(written, read, read.copy(title = "Ritira il pane", time = LocalTime.of(19, 0), priority = 2, location = "forno"))
        assertEquals(listOf(TaskField.Time, TaskField.Priority, TaskField.Location), p.disagreements)
        val tidied = p.applyTo(rules, aiWins = true)
        assertEquals("7:00 PM", tidied.time)
        assertEquals(2, tidied.prio)
        assertEquals("forno", tidied.location)
        // what the AI isn't asked about stays as the rules read it
        assertEquals(tomorrow, tidied.day)
        assertEquals(listOf("spesa"), tidied.tags)
        assertEquals("Anna", tidied.who)
        assertEquals(written, tidied.source)
    }

    @Test fun aPlaceBothReadKeepsTheNameTheRulesGaveIt() {
        val atTheLibrary = rules.copy(location = "Main library")
        val p = Prettified(written, Prettified.readingOf(atTheLibrary), Prettified.readingOf(atTheLibrary).copy(title = "Ritira il pane", location = "main library "))
        assertTrue(p.disagreements.isEmpty())
        assertEquals("Main library", p.applyTo(atTheLibrary, aiWins = true).location)
    }

    @Test fun aDeadlineTakenAwayTakesItsTimeAlong() {
        val due = rules.copy(deadline = monday, deadlineTime = "5:00 PM")
        val reading = Prettified.readingOf(due)
        // a model that drops the deadline and keeps its time
        val p = Prettified(written, reading, reading.copy(title = "Ritira il pane", deadline = null))
        assertEquals(listOf(TaskField.Deadline), p.disagreements)
        val tidied = p.applyTo(due, aiWins = true)
        assertNull(tidied.deadline)
        assertEquals("", tidied.deadlineTime)
    }

    @Test fun theSameTitleAndReadingChangeNothing() {
        val p = Prettified(written, read, read)
        assertFalse(p.retitled)
        assertFalse(p.changes(aiWins = true))
        assertSame(rules, p.applyTo(rules, aiWins = true))
    }
}
