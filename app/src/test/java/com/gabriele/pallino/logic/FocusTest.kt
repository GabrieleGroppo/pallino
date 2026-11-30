package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FocusTest {
    private val noon = FocusContext(now = LocalDateTime.of(2026, 10, 28, 12, 0))

    @Test
    fun aDeadlineAloneBringsTheTaskForward() {
        // no day: the deadline is by when, not when
        val today = rank(Task(tid(1), sid(0), "Pay the bill", deadline = noon.now.toLocalDate().plusDays(0)), noon)
        assertEquals(Bucket.Now, today.bucket)
        assertEquals(listOf("Deadline today"), today.reasons)
        val tomorrow = rank(Task(tid(2), sid(0), "Hand in the form", deadline = noon.now.toLocalDate().plusDays(1), deadlineTime = "12:00 PM"), noon)
        assertEquals(Bucket.Next, tomorrow.bucket)
        assertEquals(listOf("Deadline tomorrow 12:00 PM"), tomorrow.reasons)
        assertTrue(tomorrow.score > rank(Task(tid(3), sid(0), "Water the plants", day = noon.now.toLocalDate().plusDays(0)), noon).score)
        // the same score: the nearest deadline first
        val ranked = rankAll(listOf(Task(tid(4), sid(0), "Later", deadline = noon.now.toLocalDate().plusDays(6)), Task(tid(5), sid(0), "Sooner", deadline = noon.now.toLocalDate().plusDays(5))), noon)
        assertEquals(listOf("Sooner", "Later"), ranked.map { it.task.title })
    }

    @Test
    fun beingYoursCountsOnlyWhereThereAreOthers() {
        val mine = Task(tid(1), sid(0), "Sketch the poster", who = ME)
        val alone = rank(mine, noon)
        assertEquals(emptyList<String>(), alone.reasons)
        assertEquals(rank(mine.copy(who = ""), noon).score, alone.score)
        val shared = noon.copy(withOthers = setOf(sid(0)))
        assertEquals(listOf("Assigned to you"), rank(mine, shared).reasons)
        assertTrue(rank(mine, shared).score > rank(mine.copy(who = ""), shared).score)
        assertTrue(rank(mine.copy(who = "Luca"), shared).score < rank(mine.copy(who = ""), shared).score)
        assertEquals(setOf(sid(1)), focusContextOf(listOf(Space("Me", 0, id = sid(0)), Space("Club", 1, people = listOf(Person("Luca")), id = sid(1))), emptyList()).withOthers)
    }

    @Test
    fun aTaskInProgressComesBeforeTheSameOneToDo() {
        val idea = Task(tid(1), sid(0), "Sketch the poster")
        val started = rank(idea.copy(started = true), noon)
        assertEquals(listOf("In progress"), started.reasons)
        assertTrue(started.score > rank(idea, noon).score)
        // started on its own: its day and time have come
        val meeting = rank(Task(tid(2), sid(0), "Meeting notes", day = noon.now.toLocalDate(), time = "9:00 AM"), noon)
        assertEquals(listOf("Today 9:00 AM", "In progress"), meeting.reasons)
        assertEquals(listOf("Today 5:00 PM"), rank(Task(tid(3), sid(0), "Call", day = noon.now.toLocalDate(), time = "5:00 PM"), noon).reasons)
    }

    @Test
    fun aDeadlineWhoseTimeHasGoneHasPassed() {
        assertEquals(listOf("Deadline passed"), rank(Task(tid(1), sid(0), "Send the slides", deadline = noon.now.toLocalDate().plusDays(0), deadlineTime = "9:00 AM"), noon).reasons)
        assertEquals(listOf("Deadline today 6:00 PM"), rank(Task(tid(1), sid(0), "Send the slides", deadline = noon.now.toLocalDate().plusDays(0), deadlineTime = "6:00 PM"), noon).reasons)
        assertEquals(listOf("Deadline passed"), rank(Task(tid(1), sid(0), "Send the slides", deadline = noon.now.toLocalDate().plusDays(-1)), noon).reasons)
        assertEquals(Bucket.Now, rank(Task(tid(1), sid(0), "Send the slides", deadline = noon.now.toLocalDate().plusDays(-1)), noon).bucket)
    }

    @Test
    fun aListShowsEachReasonAsItsValueBesideAnIconAndSaysItWhole() {
        val day = noon.now.toLocalDate()
        val slides = Task(tid(1), sid(0), "Send the slides", prio = 2, day = day, deadline = day.plusDays(1), deadlineTime = "12:00 PM", who = ME)
        val shared = noon.copy(withOthers = setOf(sid(0)))
        assertEquals(
            listOf(
                Mark(Mark.About.Priority, "!!", "!! High"),
                Mark(Mark.About.Day, "Today", "Due today"),
                Mark(Mark.About.Deadline, "Tomorrow 12:00 PM", "Deadline tomorrow 12:00 PM"),
                Mark(Mark.About.Assigned, "You", "Assigned to you"),
            ),
            rank(slides, shared).marks,
        )
        // late, of either kind
        val late = rank(Task(tid(2), sid(0), "Pay the bill", day = day.minusDays(2), deadline = day.minusDays(1)), noon)
        assertEquals(listOf(Mark(Mark.About.Late, "Overdue", "Overdue"), Mark(Mark.About.DeadlinePassed, "Passed", "Deadline passed")), late.marks)
        assertEquals(listOf(Mark(Mark.About.Deadline, "In 3 days", "Deadline in 3 days")), rank(Task(tid(3), sid(0), "Renew", deadline = day.plusDays(3)), noon).marks)
        // in progress has no mark: the ring says it
        assertEquals(emptyList<Mark>(), rank(Task(tid(4), sid(0), "Sketch", started = true), noon).marks)
        // a step of something: the task it is part of
        val parent = Task(tid(5), sid(0), "Charity dinner")
        val step = rankAll(listOf(parent, Task(tid(6), sid(0), "Choose the main", parentId = parent.id)), noon).single()
        assertEquals(Mark(Mark.About.Part, "Charity dinner", "Part of “Charity dinner”"), step.marks.first())
        // the marks say what the reasons say
        assertEquals(rank(slides, shared).reasons, rank(slides, shared).marks.map { it.said })
    }
}
