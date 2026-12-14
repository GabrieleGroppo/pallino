package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.calendar.CalendarEvent
import com.gabriele.pallino.data.calendar.CalendarId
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
            is TimelineItem.Block -> "${it.start} ${it.task.title}" + (it.minutes?.let { m -> " ${m}m" } ?: "") +
                (if (it.overlaps) " overlaps" else "") + if (it.elsewhere) " elsewhere" else ""
            is TimelineItem.Event -> "${it.start} [${it.event.title}]" + (it.minutes?.let { m -> " ${m}m" } ?: "")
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
    fun withASpaceTheOthersTakeTheirTimeButAreNotInThePlan() {
        val tasks = listOf(
            task(1, "Thesis", time = "9:00 AM", minutes = 90),
            task(2, "Lunch with Marta", time = "1:00 PM", minutes = 60, space = 1),
            task(3, "Seminar", time = "3:00 PM", minutes = 60),
            task(4, "Email the professor"),
            task(5, "Water the plants", space = 1),
            task(6, "Pay the rent", today.minusDays(2), space = 1),
            task(7, "Renew the card", null, space = 1).copy(deadline = today),
        )
        val plan = planDay(tasks, today, at(11, 40), sid(0))
        assertEquals(
            listOf(
                "09:00 Thesis 90m", "now 11:40", "free 11:40-13:00", "13:00 Lunch with Marta 60m elsewhere",
                "free 14:00-15:00", "15:00 Seminar 60m",
            ),
            plan.lines(),
        )
        // neither in Anytime nor in the totals
        assertEquals(listOf("Email the professor"), plan.anytime.map { it.title })
        assertEquals(listOf(tid(4), tid(1), tid(3)), plan.tasks.map { it.id })
        assertEquals(3, plan.open)
        assertEquals(150, plan.plannedMinutes)
        // every space together: none is elsewhere
        assertTrue(planDay(tasks, today, at(11, 40)).blocks.none { it.elsewhere })
    }

    @Test
    fun theFreeTimeAndNowAreTheSameWhateverTheSpace() {
        val tasks = listOf(
            task(1, "Run", time = "7:30 AM", minutes = 30, space = 1).copy(done = true),
            task(2, "Thesis", time = "9:00 AM", minutes = 90),
            task(3, "Call the bank", time = "11:00 AM", space = 1),
            task(4, "Dinner", time = "7:00 PM", minutes = 120, space = 2),
        )
        for (now in listOf(at(6), at(7, 45), at(10), at(12), at(20), at(23))) {
            val all = planDay(tasks, today, now).timeline.filter { it !is TimelineItem.Block }
            for (space in 0..3) assertEquals(all, planDay(tasks, today, now, sid(space)).timeline.filter { it !is TimelineItem.Block })
        }
    }

    @Test
    fun anOverlapIsWithATaskOfTheSpace() {
        val tomorrow = today.plusDays(1)
        val tasks = listOf(
            task(1, "Lecture", tomorrow, "9:00 AM", 120),
            task(2, "Dentist", tomorrow, "10:00 AM", 120, space = 1),
            task(3, "Haircut", tomorrow, "11:30 AM", 60, space = 1),
            task(4, "Lab", tomorrow, "12:00 PM", 60),
        )
        // The dentist starts in the lecture. The haircut runs into the lab, so it stands out too.
        assertEquals(
            listOf("09:00 Lecture 120m", "10:00 Dentist 120m overlaps elsewhere", "11:30 Haircut 60m overlaps elsewhere", "12:00 Lab 60m overlaps"),
            planDay(tasks, tomorrow, at(8), sid(0)).lines(),
        )
        assertEquals(3, planDay(tasks, tomorrow, at(8)).blocks.count { it.overlaps })
    }

    @Test
    fun otherProjectsKeepOnlyTheirTimedTasksAndStandOutForConflictsOnEitherSide() {
        val thesis = ProjectId("thesis")
        val other = ProjectId("exams")
        val tasks = listOf(
            task(1, "Early", time = "8:00 AM", minutes = 60),
            task(2, "Lecture", time = "8:30 AM", minutes = 60).copy(projectId = other),
            task(3, "Write", time = "9:00 AM", minutes = 60).copy(projectId = thesis),
            task(4, "Call", time = "9:45 AM", minutes = 15).copy(projectId = other),
            task(5, "After", time = "10:00 AM", minutes = 30),
            task(6, "Read").copy(projectId = thesis),
            task(7, "Revise").copy(projectId = other),
            task(8, "Earlier", day = today.minusDays(1), time = "8:00 AM"),
            task(9, "Coincident", time = "2:00 PM"),
            task(10, "Meet", time = "2:00 PM").copy(projectId = thesis),
        )
        val plan = planDay(tasks, today, at(7), sid(0), project = thesis.value)
        assertEquals(listOf("Read"), plan.anytime.map { it.title })
        assertEquals(listOf("Lecture", "Call", "Coincident"), plan.blocks.filter { it.elsewhere && it.overlaps }.map { it.task.title })
        assertEquals(listOf("Early", "After"), plan.blocks.filter { it.elsewhere && !it.overlaps }.map { it.task.title })
        assertEquals(60, plan.plannedMinutes)
        assertEquals(3, plan.open)
        assertEquals(planDay(tasks, today, at(7)).timeline.filterIsInstance<TimelineItem.Free>(), plan.timeline.filterIsInstance<TimelineItem.Free>())
    }

    @Test
    fun aSpaceWithNothingIsEmptyEvenWithTheOthersOnTheLine() {
        val tomorrow = today.plusDays(1)
        val plan = planDay(listOf(task(1, "Lunch", tomorrow, "1:00 PM", 60, space = 1)), tomorrow, at(8), sid(0))
        assertTrue(plan.isEmpty)
        assertEquals(listOf("13:00 Lunch 60m elsewhere"), plan.lines())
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

    private val work = CalendarId("com.google|ada@example.com|ada@example.com")
    private fun event(title: String, start: LocalDateTime, end: LocalDateTime, allDay: Boolean = false) =
        CalendarEvent(title, work, title, start, end, allDay)

    @Test
    fun anOutsideTaskCanClashWithACalendarEventButNotAnotherOutsideTask() {
        val tasks = listOf(
            task(1, "Early", time = "9:00 AM", minutes = 60, space = 1),
            task(2, "Lecture", time = "9:30 AM", minutes = 60, space = 1),
            task(3, "Call", time = "10:30 AM", space = 1),
        )
        val plan = planDay(tasks, today, at(8), sid(0), events = listOf(event("Seminar", at(10), at(11))))
        assertTrue(plan.isEmpty)
        assertEquals(listOf("Lecture", "Call"), plan.blocks.filter { it.overlaps }.map { it.task.title })
    }

    @Test
    fun eventsTakeTheirTimeOnTheLineButAreNotToDo() {
        val tasks = listOf(task(1, "Thesis", time = "9:00 AM", minutes = 60), task(2, "Gym", time = "6:00 PM", minutes = 60))
        val events = listOf(event("Stand-up", at(10), at(10, 15)), event("Seminar", at(14), at(16)))
        val plan = planDay(tasks, today, at(8), events = events)
        assertEquals(
            listOf(
                "now 08:00", "free 08:00-09:00", "09:00 Thesis 60m", "10:00 [Stand-up] 15m", "free 10:15-14:00",
                "14:00 [Seminar] 120m", "free 16:00-18:00", "18:00 Gym 60m",
            ),
            plan.lines(),
        )
        // the plan is the tasks: the events don't count as to do, nor as planned time
        assertEquals(2, plan.open)
        assertEquals(120, plan.plannedMinutes)
        assertEquals(listOf("Stand-up", "Seminar"), plan.events.map { it.event.title })
        // nothing to do, but the events are there
        val free = planDay(emptyList(), today, at(8), events = events)
        assertTrue(free.isEmpty)
        assertEquals(2, free.events.size)
    }

    @Test
    fun aTaskDuringAnEventOverlapsItAndNowInsideAnEventNeedsNoLine() {
        val tasks = listOf(task(1, "Call the bank", time = "10:30 AM", minutes = 15), task(2, "Write", time = "10:00 AM", minutes = 30))
        val events = listOf(event("Meeting", at(10), at(11)))
        // at the same time the event comes first, and the task that starts with it overlaps it
        assertEquals(
            listOf("10:00 [Meeting] 60m", "10:00 Write 30m overlaps", "10:30 Call the bank 15m overlaps"),
            planDay(tasks, today, at(10, 20), events = events).lines(),
        )
    }

    @Test
    fun theDayHasThePartOfAnEventInItAndThoseTakingAllOfItAreApart() {
        val events = listOf(
            event("Flight", at(22).minusDays(1), at(2)), // began last night
            event("Party", at(21), at(1).plusDays(1)), // goes on after midnight
            event("Conference", at(9).minusDays(1), at(18).plusDays(1)), // all of today
            event("Marta's birthday", today.atStartOfDay(), today.plusDays(1).atStartOfDay(), allDay = true),
            event("Holiday", today.minusDays(1).atStartOfDay(), today.plusDays(2).atStartOfDay(), allDay = true),
            event("Yesterday's dinner", at(20).minusDays(1), at(22).minusDays(1)),
            event("Tomorrow's breakfast", at(8).plusDays(1), at(9).plusDays(1)),
            event("A reminder", at(12), at(12)),
        )
        val plan = planDay(emptyList(), today, at(6), events = events)
        assertEquals(listOf("00:00 [Flight] 120m", "now 06:00", "free 06:00-12:00", "12:00 [A reminder]", "free 12:00-21:00", "21:00 [Party] 180m"), plan.lines())
        assertEquals(listOf("Holiday", "Conference", "Marta's birthday"), plan.allDay.map { it.title })
        // an all-day event ends at the start of the day after it: not on that day
        assertTrue(planDay(emptyList(), today.plusDays(1), at(6), events = listOf(events[3])).allDay.isEmpty())
    }
}
