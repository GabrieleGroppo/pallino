package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.ME
import com.gabriele.taskapp.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFiltersTest {
    private val tasks = listOf(
        Task(1, 0, "Thesis chapter", day = 0, prio = 1, projectId = "thesis", who = ME),
        Task(2, 0, "Late reading", day = -2, prio = 3),
        Task(3, 0, "Inbox idea"),
        Task(4, 0, "Exam", day = 5, deadline = -1, prio = 2, projectId = "exams", who = "Luca"),
        Task(5, 0, "Old one", day = -3, done = true, projectId = "thesis"),
        Task(6, 0, "Next month", day = 30, deadline = 31),
    )

    private fun ids(f: TaskFilters) = tasks.filter(f::matches).map { it.id }

    @Test
    fun withoutFiltersEverythingShows() {
        assertEquals(tasks.map { it.id }, ids(TaskFilters()))
        assertFalse(TaskFilters().any)
    }

    @Test
    fun byProject() {
        assertEquals(listOf(2, 3, 6), ids(TaskFilters(project = NO_PROJECT)))
        assertEquals(listOf(1, 5), ids(TaskFilters(project = "thesis")))
        assertTrue(TaskFilters(project = NO_PROJECT).any)
    }

    @Test
    fun byPriority() {
        assertEquals(listOf(3, 5, 6), ids(TaskFilters(prio = NO_PRIORITY)))
        assertEquals(listOf(4), ids(TaskFilters(prio = 2)))
    }

    @Test
    fun byWho() {
        assertEquals(listOf(1), ids(TaskFilters(who = ME)))
        assertEquals(listOf(2, 3, 5, 6), ids(TaskFilters(who = "")))
        assertEquals(listOf(4), ids(TaskFilters(who = "Luca")))
    }

    @Test
    fun byDay() {
        // overdue: open, with the day or the deadline gone (a done task isn't)
        assertEquals(listOf(2, 4), ids(TaskFilters(day = DayFilter.Overdue)))
        assertEquals(listOf(1), ids(TaskFilters(day = DayFilter.Today)))
        assertEquals(listOf(1, 4), ids(TaskFilters(day = DayFilter.Week)))
        assertEquals(listOf(4, 6), ids(TaskFilters(day = DayFilter.Deadline)))
        assertEquals(listOf(3), ids(TaskFilters(day = DayFilter.NoDate)))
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
}
