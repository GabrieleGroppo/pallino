package me.pallino.logic

import me.pallino.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val shortDayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val yearDayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** Compact creation date for a note in the list or grid. */
fun noteDateLabel(day: LocalDate, today: LocalDate): String = when (val age = daysFrom(day, today)) {
    0 -> "Today"
    1 -> "Yesterday"
    in 2..6 -> "$age days ago"
    else -> day.format(if (day.year == today.year) shortDayFormat else yearDayFormat)
}

/**
 * When something was made, in [zone]: "Created today, 2:07 PM", "Created yesterday, 9:15 AM", "Created Thu 5 Nov,
 * 2:07 PM" this year, "Created 5 Nov 2025, 2:07 PM" before.
 */
fun createdLabel(at: Instant, zone: ZoneId, today: LocalDate): String {
    val moment = at.atZone(zone)
    val day = moment.toLocalDate()
    val dayPart = when {
        day == today -> "today"
        day == today.minusDays(1) -> "yesterday"
        day.year == today.year -> dateLabel(day)
        else -> day.format(yearDayFormat)
    }
    return "Created $dayPart, ${moment.format(clockFormat)}"
}

/** Days from [today] to [date]: 0 today, 1 tomorrow, negative in the past. */
fun daysFrom(today: LocalDate, date: LocalDate): Int = ChronoUnit.DAYS.between(today, date).toInt()

/** The Monday of [day]'s week: weeks start on Monday, as in Italy. */
fun mondayOf(day: LocalDate): LocalDate = day.minusDays(day.dayOfWeek.value - 1L)

/** "Fri 30 Oct". */
fun dateLabel(date: LocalDate): String = date.format(dayFormat)

/** "No date", "Overdue", "Today", "Tomorrow", or the date. */
fun dayLabel(date: LocalDate?, today: LocalDate): String = when {
    date == null -> "No date"
    date.isBefore(today) -> "Overdue"
    date == today -> "Today"
    date == today.plusDays(1) -> "Tomorrow"
    else -> dateLabel(date)
}

/** When a task is due, as one line ("Today, 5:30 PM", "Fri 30 Oct"), or null when it has no date or time. */
fun whenLabel(t: Task, today: LocalDate): String? = when {
    t.day == null -> t.time.ifEmpty { null }
    else -> dayLabel(t.day, today) + if (t.time.isNotEmpty()) ", ${t.time}" else ""
}

/** The first of the task's day and its deadline, or null when it has neither. */
fun Task.firstDay(): LocalDate? = listOfNotNull(day, deadline).minOrNull()

/** A task's deadline, as one line ("Fri 30 Oct", "Fri 30 Oct, 5:00 PM"), or null when it has none. */
fun deadlineLabel(t: Task): String? =
    t.deadline?.let { dateLabel(it) + if (t.deadlineTime.isNotEmpty()) ", ${t.deadlineTime}" else "" }

/** Open with its day before [today]: overdue. A task without a date never is. */
fun Task.isOverdue(today: LocalDate): Boolean = !done && day?.isBefore(today) == true
