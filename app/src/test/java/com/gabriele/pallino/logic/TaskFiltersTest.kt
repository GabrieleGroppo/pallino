package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import java.time.LocalDate
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFiltersTest {
    private val tasks = listOf(
        Task(tid(1), sid(0), "Thesis chapter", day = inDays(0), prio = 1, projectId = ProjectId("thesis"), who = ME),
        Task(tid(2), sid(0), "Late reading", day = inDays(-2), prio = 3),
        Task(tid(3), sid(0), "Inbox idea"),
        Task(tid(4), sid(0), "Exam", day = inDays(5), deadline = inDays(-1), prio = 2, projectId = ProjectId("exams"), who = "Luca"),
        Task(tid(5), sid(0), "Old one", day = inDays(-3), done = true, projectId = ProjectId("thesis")),
        Task(tid(6), sid(0), "Next month", day = inDays(30), deadline = inDays(31)),
    )

    private fun ids(f: TaskFilters) = tasks.filter { f.matches(it, LocalDate.now()) }.map { it.id }

    /** Everything, completed tasks too. */
    private val all = TaskFilters(hideDone = false)

    @Test
    fun completedTasksAreHiddenUntilAskedFor() {
        assertEquals(listOf(tid(1), tid(2), tid(3), tid(4), tid(6)), ids(TaskFilters()))
        assertFalse(TaskFilters().any)
        assertEquals(tasks.map { it.id }, ids(all))
        assertTrue(all.any) // the dot on the button
    }

    @Test
    fun byProject() {
        assertEquals(listOf(tid(2), tid(3), tid(6)), ids(all.copy(project = NO_PROJECT)))
        assertEquals(listOf(tid(1), tid(5)), ids(all.copy(project = "thesis")))
        assertTrue(TaskFilters(project = NO_PROJECT).any)
        assertEquals(listOf(tid(1)), ids(TaskFilters(project = "thesis"))) // the completed one hidden
    }

    @Test
    fun byPriority() {
        assertEquals(listOf(tid(3), tid(5), tid(6)), ids(all.copy(prio = NO_PRIORITY)))
        assertEquals(listOf(tid(4)), ids(all.copy(prio = 2)))
    }

    @Test
    fun byWho() {
        assertEquals(listOf(tid(1)), ids(all.copy(who = ME)))
        assertEquals(listOf(tid(2), tid(3), tid(5), tid(6)), ids(all.copy(who = "")))
        assertEquals(listOf(tid(4)), ids(all.copy(who = "Luca")))
    }

    @Test
    fun byDay() {
        // overdue: open, with the day or the deadline gone (a done task isn't)
        assertEquals(listOf(tid(2), tid(4)), ids(all.copy(day = DayFilter.Overdue)))
        assertEquals(listOf(tid(1)), ids(all.copy(day = DayFilter.Today)))
        assertEquals(listOf(tid(1), tid(4)), ids(all.copy(day = DayFilter.Week)))
        assertEquals(listOf(tid(4), tid(6)), ids(all.copy(day = DayFilter.Deadline)))
        assertEquals(listOf(tid(3)), ids(all.copy(day = DayFilter.NoDate)))
    }

    @Test
    fun aDeadlineIsForTodayAndTheWeekToo() {
        // a deadline doesn't give the task a day: it stays in the Inbox, and it's due today or in four days
        val bill = Task(tid(7), sid(0), "Pay the bill", deadline = inDays(0))
        val rent = Task(tid(8), sid(0), "Pay the rent", deadline = inDays(4))
        fun matching(d: DayFilter) = listOf(bill, rent).filter { all.copy(day = d).matches(it, LocalDate.now()) }.map { it.id }
        assertEquals(listOf(tid(7)), matching(DayFilter.Today))
        assertEquals(listOf(tid(7), tid(8)), matching(DayFilter.Week))
        assertEquals(listOf(tid(7), tid(8)), matching(DayFilter.NoDate))
        assertEquals(emptyList<Int>(), matching(DayFilter.Overdue))
    }

    @Test
    fun byStatus() {
        // a day and a time that have come: in progress on its own; started by hand: in progress with or without them
        val now = LocalDate.now().atTime(12, 0)
        val tasks = listOf(
            Task(tid(1), sid(0), "Meeting", day = inDays(0), time = "9:00 AM"),
            Task(tid(2), sid(0), "Call", day = inDays(0), time = "5:00 PM"),
            Task(tid(3), sid(0), "Report", started = true),
            Task(tid(4), sid(0), "Idea"),
            Task(tid(5), sid(0), "Old", done = true, started = true),
        )
        fun matching(f: TaskFilters) = tasks.filter { f.matches(it, now.toLocalDate(), now) }.map { it.id }
        assertEquals(listOf(tid(1), tid(3)), matching(all.copy(status = TaskStatus.InProgress)))
        assertEquals(listOf(tid(2), tid(4)), matching(all.copy(status = TaskStatus.Todo)))
        assertEquals(listOf(tid(1), tid(2), tid(3), tid(4)), matching(TaskFilters()))
        assertTrue(TaskFilters(status = TaskStatus.Todo).any)
        // not tied to a space
        assertEquals(TaskFilters(status = TaskStatus.InProgress), TaskFilters(status = TaskStatus.InProgress).forOtherSpace())
    }

    @Test
    fun filtersAddUp() {
        assertEquals(listOf(tid(2), tid(3), tid(6)), ids(TaskFilters(project = NO_PROJECT, who = "", hideDone = true)))
        assertEquals(listOf(tid(2)), ids(TaskFilters(project = NO_PROJECT, day = DayFilter.Overdue)))
        assertEquals(listOf(tid(1), tid(2), tid(3), tid(4), tid(6)), ids(TaskFilters(hideDone = true)))
    }

    @Test
    fun aProjectOrAPersonStayInTheirSpace() {
        val f = TaskFilters(project = "thesis", who = "Luca", prio = 1, day = DayFilter.Today, hideDone = true)
        assertEquals(TaskFilters(prio = 1, day = DayFilter.Today, hideDone = true), f.forOtherSpace())
        val g = TaskFilters(project = NO_PROJECT, who = "")
        assertEquals(g, g.forOtherSpace())
        assertEquals(TaskFilters(who = ME), TaskFilters(who = ME).forOtherSpace())
    }

    @Test
    fun noProjectGoesBackToAnyOnAllWhereNoProjectCanBePicked() {
        assertEquals(TaskFilters(who = ""), TaskFilters(project = NO_PROJECT, who = "").forOtherSpace(toAll = true))
    }

    @Test
    fun aProjectOrAPersonNoLongerThereCountsAsAny() {
        val f = TaskFilters(project = "thesis", who = "Luca", prio = 2)
        assertEquals(f, f.keeping(listOf("thesis", "exams"), listOf("Luca")))
        assertEquals(TaskFilters(prio = 2), f.keeping(listOf("exams"), listOf("Marta")))
        val g = TaskFilters(project = NO_PROJECT, who = "")
        assertEquals(g, g.keeping(emptyList(), emptyList()))
        assertEquals(TaskFilters(who = ME), TaskFilters(who = ME).keeping(emptyList(), emptyList()))
    }
}
