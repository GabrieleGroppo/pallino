package com.gabriele.pallino.logic

import java.time.LocalDate
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFiltersTest {
    private val tasks = listOf(
        Task(1, 0, "Thesis chapter", day = inDays(0), prio = 1, projectId = "thesis", who = ME),
        Task(2, 0, "Late reading", day = inDays(-2), prio = 3),
        Task(3, 0, "Inbox idea"),
        Task(4, 0, "Exam", day = inDays(5), deadline = inDays(-1), prio = 2, projectId = "exams", who = "Luca"),
        Task(5, 0, "Old one", day = inDays(-3), done = true, projectId = "thesis"),
        Task(6, 0, "Next month", day = inDays(30), deadline = inDays(31)),
    )

    private fun ids(f: TaskFilters) = tasks.filter { f.matches(it, LocalDate.now()) }.map { it.id }

    /** Everything, completed tasks too. */
    private val all = TaskFilters(hideDone = false)

    @Test
    fun completedTasksAreHiddenUntilAskedFor() {
        assertEquals(listOf(1, 2, 3, 4, 6), ids(TaskFilters()))
        assertFalse(TaskFilters().any)
        assertEquals(tasks.map { it.id }, ids(all))
        assertTrue(all.any) // the dot on the button
    }

    @Test
    fun byProject() {
        assertEquals(listOf(2, 3, 6), ids(all.copy(project = NO_PROJECT)))
        assertEquals(listOf(1, 5), ids(all.copy(project = "thesis")))
        assertTrue(TaskFilters(project = NO_PROJECT).any)
        assertEquals(listOf(1), ids(TaskFilters(project = "thesis"))) // the completed one hidden
    }

    @Test
    fun byPriority() {
        assertEquals(listOf(3, 5, 6), ids(all.copy(prio = NO_PRIORITY)))
        assertEquals(listOf(4), ids(all.copy(prio = 2)))
    }

    @Test
    fun byWho() {
        assertEquals(listOf(1), ids(all.copy(who = ME)))
        assertEquals(listOf(2, 3, 5, 6), ids(all.copy(who = "")))
        assertEquals(listOf(4), ids(all.copy(who = "Luca")))
    }

    @Test
    fun byDay() {
        // overdue: open, with the day or the deadline gone (a done task isn't)
        assertEquals(listOf(2, 4), ids(all.copy(day = DayFilter.Overdue)))
        assertEquals(listOf(1), ids(all.copy(day = DayFilter.Today)))
        assertEquals(listOf(1, 4), ids(all.copy(day = DayFilter.Week)))
        assertEquals(listOf(4, 6), ids(all.copy(day = DayFilter.Deadline)))
        assertEquals(listOf(3), ids(all.copy(day = DayFilter.NoDate)))
    }

    @Test
    fun aDeadlineIsForTodayAndTheWeekToo() {
        // a deadline doesn't give the task a day: it stays in the Inbox, and it's due today or in four days
        val bill = Task(7, 0, "Pay the bill", deadline = inDays(0))
        val rent = Task(8, 0, "Pay the rent", deadline = inDays(4))
        fun matching(d: DayFilter) = listOf(bill, rent).filter { all.copy(day = d).matches(it, LocalDate.now()) }.map { it.id }
        assertEquals(listOf(7), matching(DayFilter.Today))
        assertEquals(listOf(7, 8), matching(DayFilter.Week))
        assertEquals(listOf(7, 8), matching(DayFilter.NoDate))
        assertEquals(emptyList<Int>(), matching(DayFilter.Overdue))
    }

    @Test
    fun filtersAddUp() {
        assertEquals(listOf(2, 3, 6), ids(TaskFilters(project = NO_PROJECT, who = "", hideDone = true)))
        assertEquals(listOf(2), ids(TaskFilters(project = NO_PROJECT, day = DayFilter.Overdue)))
        assertEquals(listOf(1, 2, 3, 4, 6), ids(TaskFilters(hideDone = true)))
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
    fun aProjectOrAPersonNoLongerThereCountsAsAny() {
        val f = TaskFilters(project = "thesis", who = "Luca", prio = 2)
        assertEquals(f, f.keeping(listOf("thesis", "exams"), listOf("Luca")))
        assertEquals(TaskFilters(prio = 2), f.keeping(listOf("exams"), listOf("Marta")))
        val g = TaskFilters(project = NO_PROJECT, who = "")
        assertEquals(g, g.keeping(emptyList(), emptyList()))
        assertEquals(TaskFilters(who = ME), TaskFilters(who = ME).keeping(emptyList(), emptyList()))
    }
}
