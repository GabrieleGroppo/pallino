package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LinkedTasksTest {
    private val note = Note(NoteId("note"), PERSONAL, "Plans", "Ogni giorno alle 9 prendere la medicina. Poi devo incartarlo.")
    private val pill = Task(TaskId.new(), PERSONAL, "Prendere la medicina", day = LocalDate.of(2026, 11, 2), time = "8:00 AM",
        noteId = note.id, recurrence = Recurrence(RepeatUnit.Day), tags = listOf("salute"), source = "Ogni giorno alle 8 prendere la medicina.")
    private val wrap = Task(TaskId.new(), PERSONAL, "Incartare il regalo", noteId = note.id, source = "Poi devo incartarlo.")
    private fun linked(vararg tasks: Task) = LinkedTasks(note, tasks.toList() + Task(TaskId.new(), PERSONAL, "Elsewhere", source = "Poi devo incartarlo.")) { it.lowercase() }

    @Test fun anActionIsTheNotesTaskWithTheSameWordsOrElseTheSameTitle() {
        val tasks = linked(pill, wrap)
        // words first: the AI called it otherwise this time
        assertEquals(wrap, tasks.match("Incartarlo", "Poi devo incartarlo."))
        assertEquals(pill, tasks.match("prendere la MEDICINA", "Ogni giorno alle 9 prendere la medicina."))
        assertNull(tasks.match("Comprare il regalo", "Sabato devo comprare il regalo"))
    }

    @Test fun aTaskWhoseWordsAreStillInTheNoteStaysAsItIsWhateverItsDatesReadAsNow() {
        val tasks = linked(pill, wrap)
        assertNull(tasks.refreshed(wrap, wrap.copy(day = LocalDate.of(2026, 11, 14)), LocalDate.of(2026, 11, 14), "Poi devo incartarlo."))
    }

    @Test fun aTaskWhoseWordsChangedGetsWhatTheNoteNowSaysAndNothingElse() {
        val fresh = Task(TaskId.new(), PERSONAL, "Prendere la medicina", day = LocalDate.of(2026, 11, 5), time = "9:00 AM", recurrence = Recurrence(RepeatUnit.Day))
        // no day in the words: the one a repeat implies isn't a change
        val changed = linked(pill).refreshed(pill, fresh, null, "Ogni giorno alle 9 prendere la medicina.")!!
        assertEquals(pill.copy(time = "9:00 AM", source = "Ogni giorno alle 9 prendere la medicina."), changed)
        // what the note doesn't say any more is not cleared
        val bare = linked(pill).refreshed(pill, Task(TaskId.new(), PERSONAL, "Prendere la medicina", prio = 2), null, "Prendere la medicina")!!
        assertEquals(pill.copy(prio = 2, source = "Prendere la medicina"), bare)
        // a duration the note now says is taken; one it doesn't say stays
        val timed = pill.copy(duration = java.time.Duration.ofMinutes(5))
        assertEquals(java.time.Duration.ofMinutes(10), linked(timed).refreshed(timed, fresh.copy(duration = java.time.Duration.ofMinutes(10)), null, "x")!!.duration)
        assertEquals(java.time.Duration.ofMinutes(5), linked(timed).refreshed(timed, fresh, null, "x")!!.duration)
        // a day said in the words is, for a task that doesn't repeat
        val once = pill.copy(recurrence = null)
        assertEquals(LocalDate.of(2026, 11, 5), linked(once).refreshed(once, fresh.copy(recurrence = null), LocalDate.of(2026, 11, 5), "x")!!.day)
    }

    @Test fun aRepeatMovesOnlyToAnotherDayOfItsWeekMonthOrYear() {
        fun weekly(day: LocalDate) = pill.copy(day = day, recurrence = Recurrence(RepeatUnit.Week))
        val monday = LocalDate.of(2026, 11, 2)
        // every day: the next one is just its next occurrence, as is another Monday for every Monday
        assertNull(linked(pill).refreshed(pill, pill.copy(id = TaskId.new()), monday.plusDays(1), "x"))
        assertNull(linked(weekly(monday)).refreshed(weekly(monday), weekly(monday), monday.plusWeeks(1), "x"))
        // "ogni lunedì" → "ogni martedì"
        assertEquals(monday.plusDays(1), linked(weekly(monday)).refreshed(weekly(monday), weekly(monday), monday.plusDays(1), "x")!!.day)
    }

    @Test fun nothingIsProposedForATaskDoneFoundTwiceWithNoWordsOrThatTheNoteSaysAsItIs() {
        val fresh = pill.copy(id = TaskId.new(), time = "9:00 AM")
        assertNull(linked(pill.copy(done = true)).refreshed(pill.copy(done = true), fresh, null, "x"))
        assertNull(linked(pill.copy(source = "")).refreshed(pill.copy(source = ""), fresh, null, "x"))
        assertNull(linked(pill).refreshed(pill, pill.copy(id = TaskId.new()), null, "x"))
        val tasks = linked(pill)
        assertNotNull(tasks.refreshed(pill, fresh, null, "x"))
        assertNull(tasks.refreshed(pill, fresh, null, "x"))
    }
}
