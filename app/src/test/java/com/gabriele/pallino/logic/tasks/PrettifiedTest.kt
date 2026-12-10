package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.ProjectId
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

    @Test fun anotherSpaceTakesItsProjectAlongAndTheProjectWrittenStaysWithTheRules() {
        val university = SpaceId("university")
        val thesis = ProjectId("tesi")
        val task = Task(TaskId("t"), SpaceId("home"), "Rivedere il capitolo 2 della tesi", tags = listOf("studio"))
        val p = Prettified(
            "rivedere il capitolo 2 della tesi", TaskReading(task.title, space = "Personal"),
            TaskReading("Rivedi il capitolo 2 della tesi", space = "University", project = "Tesi"), university, thesis,
        )
        assertEquals(listOf(TaskField.Space, TaskField.Project), p.disagreements)
        val moved = p.applyTo(task, aiWins = true)
        assertEquals(university to thesis, moved.space to moved.projectId)
        assertEquals(listOf("studio"), moved.tags)
        // an "&project" written is not the one it goes in, unless the rules win
        assertTrue(p.movesProject(aiWins = true))
        assertFalse(p.movesProject(aiWins = false))
        assertSame(task, p.applyTo(task, aiWins = false))
    }

    @Test fun aProjectOfTheSameSpaceAloneIsAProjectOnly() {
        val chores = ProjectId("chores")
        val task = Task(TaskId("t"), SpaceId("home"), "Pulire il garage")
        val p = Prettified("pulire il garage", TaskReading(task.title, space = "Personal"), TaskReading("Pulisci il garage", space = "Personal", project = "Casa"), SpaceId("home"), chores)
        assertEquals(listOf(TaskField.Project), p.disagreements)
        assertEquals(SpaceId("home") to chores, p.applyTo(task, aiWins = true).let { it.space to it.projectId })
        assertTrue(p.movesProject(aiWins = true))
    }

    @Test fun namesAreTheSameAsAddReadsThemAndAnotherSpacesProjectIsAnotherEvenByName() {
        // case, spaces and punctuation aside
        val alike = Prettified("x", TaskReading("A", space = "Personal", project = "charity-dinner"), TaskReading("A", space = " personal", project = "Charity dinner"), SpaceId("home"))
        assertTrue(alike.disagreements.isEmpty())
        // "Admin" at Work is not "Admin" at Home
        val home = SpaceId("home")
        val homeAdmin = ProjectId("home-admin")
        val p = Prettified("x", TaskReading("A", space = "Work", project = "Admin"), TaskReading("A", space = "Home", project = "Admin"), home, homeAdmin)
        assertEquals(listOf(TaskField.Space, TaskField.Project), p.disagreements)
        val task = Task(TaskId("t"), SpaceId("work"), "A", projectId = ProjectId("work-admin"))
        assertEquals(home to homeAdmin, p.applyTo(task, aiWins = true).let { it.space to it.projectId })
        // no space to put it in: it stays where it is
        assertTrue(Prettified("x", TaskReading("A", space = "Work"), TaskReading("A", space = "Home")).disagreements.isEmpty())
    }
}
