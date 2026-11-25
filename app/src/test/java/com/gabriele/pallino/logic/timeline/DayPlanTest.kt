package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayPlanTest {
    private val today = LocalDate.of(2026, 11, 25)
    private fun at(h: Int, m: Int = 0) = today.atTime(h, m)
    private fun task(n: Int, title: String, day: LocalDate? = today, time: String = "", minutes: Long? = null, space: Int = 0) =
        Task(tid(n), sid(space), title, day = day, time = time, duration = minutes?.let(Duration::ofMinutes))

    /** The timeline as one line per item, to compare at a glance. */
    private fun DayPlan.lines() = timeline.map {
        when (it) {
            is TimelineItem.Block -> "${it.start} ${it.task.title}" + (it.minutes?.let { m -> " ${m}m" } ?: "") + if (it.overlaps) " overlaps" else ""
            is TimelineItem.Free -> "free ${it.from}-${it.to}"
            is TimelineItem.Now -> "now ${it.time}"
        }
    }

    @Test
    fun theDayGoesFromTheTopDownWithTheFreeTimeAndNow() {
        val tasks = listOf(
            task(1, "Lunch with Marta", time = "1:00 PM", minutes = 60, space = 1),
            task(2, "Thesis: chapter 3", time = "9:00 AM", minutes = 90),
            task(3, "Call the bank", time = "11:00 AM"),
            task(4, "Gym", time = "6:30 PM", minutes = 60, space = 1),
        )
        val plan = planDay(tasks, today, at(11, 40))
        assertEquals(
            listOf(
                "09:00 Thesis: chapter 3 90m", "free 10:30-11:00", "11:00 Call the bank",
                "now 11:40", "free 11:40-13:00", "13:00 Lunch with Marta 60m", "free 14:00-18:30", "18:30 Gym 60m",
            ),
            plan.lines(),
        )
        assertEquals(210, plan.plannedMinutes)
        assertEquals(4, plan.open)
    }

    @Test
    fun aTaskGoingOnNeedsNoLineForNow() {
        val tasks = listOf(task(1, "Thesis", time = "9:00 AM", minutes = 120), task(2, "Lunch", time = "12:30 PM", minutes = 45))
        assertEquals(listOf("09:00 Thesis 120m", "free 11:00-12:30", "12:30 Lunch 45m"), planDay(tasks, today, at(10)).lines())
        // before everything, and once everything is over
        assertEquals("now 07:15", planDay(tasks, today, at(7, 15)).lines().first())
        assertEquals("now 21:00", planDay(tasks, today, at(21)).lines().last())
        // free time already gone isn't counted, and what's left under a quarter of an hour isn't either
        assertEquals(listOf("09:00 Thesis 120m", "now 12:20", "12:30 Lunch 45m"), planDay(tasks, today, at(12, 20)).lines())
    }

    @Test
    fun otherDaysHaveNoNowAndKeepTheirTasks() {
        val tomorrow = today.plusDays(1)
        val tasks = listOf(task(1, "Exam", tomorrow, "9:00 AM", 120), task(2, "Left behind", today.minusDays(2)), task(3, "Buy milk", tomorrow))
        val plan = planDay(tasks, tomorrow, at(10))
        assertEquals(listOf("09:00 Exam 120m"), plan.lines())
        // what is overdue belongs to today, not to every day
        assertEquals(listOf("Buy milk"), plan.anytime.map { it.title })
    }

    @Test
    fun aTaskStartingBeforeTheOneAboveEndsOverlapsIt() {
        val tomorrow = today.plusDays(1)
        val tasks = listOf(
            task(1, "Lecture", tomorrow, "9:00 AM", 180),
            task(2, "Coffee with Luca", tomorrow, "10:00 AM", 30),
            task(3, "Reading", tomorrow, "12:30 PM", 30),
        )
        // the lecture ends at 12:00: the coffee overlaps it, and the free time is counted from the lecture's end
        assertEquals(
            listOf("09:00 Lecture 180m", "10:00 Coffee with Luca 30m overlaps", "free 12:00-12:30", "12:30 Reading 30m"),
            planDay(tasks, tomorrow, at(8)).lines(),
        )
    }

    @Test
    fun anytimeTodayHasWhatIsLeftBehindAndWhatIsDue() {
        val tasks = listOf(
            task(1, "Water the plants"),
            task(2, "Pay the rent", today.minusDays(3)),
            task(3, "Hand in the form", null).copy(deadline = today, deadlineTime = "5:00 PM"),
            task(4, "Renew the card", null).copy(deadline = today.minusDays(1)),
            task(5, "Someday", null),
            task(6, "Next week", null).copy(deadline = today.plusDays(7)),
            task(7, "Urgent email").copy(prio = 1),
            task(8, "Done already").copy(done = true),
            task(9, "Done long ago", today.minusDays(2)).copy(done = true),
            // a time that isn't one stays at no particular time
            task(10, "Odd time", time = "soon"),
        )
        val plan = planDay(tasks, today, at(9))
        assertEquals(
            listOf("Pay the rent", "Renew the card", "Hand in the form", "Urgent email", "Water the plants", "Odd time", "Done already"),
            plan.anytime.map { it.title },
        )
        assertTrue(plan.timeline.isEmpty())
        assertEquals(1, plan.done)
    }

    @Test
    fun theSameTimeKeepsTheOrderAndDoneTasksStayInPlace() {
        val tasks = listOf(
            task(1, "Stand-up", time = "9:00 AM", minutes = 15).copy(done = true),
            task(2, "Review", time = "9:00 AM", minutes = 30),
        )
        val plan = planDay(tasks, today, at(9, 5))
        assertEquals(listOf("09:00 Stand-up 15m", "09:00 Review 30m overlaps"), plan.lines())
        assertEquals(LocalTime.of(9, 30), plan.blocks.last().end)
        assertTrue(planDay(emptyList(), today, LocalDateTime.of(today, LocalTime.NOON)).isEmpty)
    }
}
