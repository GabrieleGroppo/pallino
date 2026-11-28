package com.gabriele.pallino.ui.timeline

import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.calendar.CalendarEvent
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.logic.timeline.planDay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** A full Wednesday over three spaces, for the screen's tests and its pictures. */
object TimelineSamples {
    val day: LocalDate = LocalDate.of(2026, 11, 25)
    val university = Space("University", 0, id = SpaceId("university"))
    val personal = Space("Personal", 1, id = SpaceId("personal"))
    val rotaract = Space("Rotaract", 2, id = SpaceId("rotaract"))
    val thesis = Project(ProjectId("thesis"), university.id, "Thesis")
    val spaces = listOf(university, personal, rotaract)

    private fun t(n: Int, space: Space, title: String, time: String = "", minutes: Long? = null, d: LocalDate? = day) =
        Task(tid(n), space.id, title, day = d, time = time, duration = minutes?.let(Duration::ofMinutes))

    val tasks: List<Task> = listOf(
        t(1, personal, "Morning run", "7:30 AM", 30).copy(done = true),
        t(2, university, "Write chapter 3", "9:00 AM", 90).copy(projectId = thesis.id, prio = 2),
        t(3, personal, "Call the bank", "11:00 AM", 20),
        t(4, personal, "Lunch with Marta", "1:00 PM", 60),
        t(5, rotaract, "Plan the charity dinner", "2:30 PM", 120).copy(prio = 1),
        t(6, personal, "Coffee with Luca", "3:00 PM", 30),
        t(7, personal, "Gym", "6:30 PM", 60),
        t(8, personal, "Read 20 pages", "9:30 PM"),
        // anytime: left behind, due today, the day's own
        t(9, personal, "Pay the rent", d = day.minusDays(2)),
        t(10, university, "Hand in the scholarship form", d = null).copy(deadline = day, deadlineTime = "5:00 PM"),
        t(11, personal, "Water the plants", minutes = 15),
        // other days of the week
        t(12, university, "Exam: Distributed systems", "9:00 AM", 120, day.plusDays(2)),
        t(13, rotaract, "Board meeting", "8:30 PM", 90, day.plusDays(1)),
        t(14, personal, "Groceries", d = day.plusDays(1)),
    )

    /** A calendar of the phone, with a seminar in the afternoon and a holiday all day. */
    val work = CalendarId("work")
    val events: List<CalendarEvent> = listOf(
        CalendarEvent("1", work, "Seminar on graphs", day.atTime(16, 0), day.atTime(17, 30), location = "Room B2", color = 0xFF039BE5.toInt()),
        CalendarEvent("2", work, "University closed", day.atStartOfDay(), day.plusDays(2).atStartOfDay(), allDay = true, color = 0xFF039BE5.toInt()),
    )

    /**
     * The screen's state at [now], showing [shown] for [space] (null: all), with [events] of the phone's calendars: what
     * the ViewModel makes of these tasks.
     */
    fun state(now: LocalDateTime, shown: LocalDate = now.toLocalDate(), space: Space? = null, events: List<CalendarEvent> = emptyList()): TimelineUiState {
        val today = now.toLocalDate()
        val plan = planDay(tasks, shown, now, space?.id, events)
        val byId = tasks.associateBy { it.id }
        return TimelineUiState(
            isLoading = false, today = today, now = now, space = space, plan = plan,
            days = (0 until TIMELINE_DAYS).map { today.plusDays(it.toLong()) }.map { TimelineDay(it, planDay(tasks, it, now, space?.id).open) },
            spaces = spaces.associateBy { it.id }, projectNames = mapOf(thesis.id to thesis.name),
            parentTitles = plan.tasks.mapNotNull { t -> t.parentId?.let(byId::get)?.let { t.id to it.title } }.toMap(),
            calendarNames = if (events.isEmpty()) emptyMap() else mapOf(work to "Work"),
        )
    }
}
