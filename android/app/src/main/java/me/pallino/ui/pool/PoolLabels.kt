package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.YearMonth
import me.pallino.data.ME
import me.pallino.data.Task
import me.pallino.data.settings.TaskGrouping
import me.pallino.logic.dateLabel
import me.pallino.logic.firstDay
import me.pallino.logic.pool.PoolGroup
import me.pallino.logic.pool.PoolSection
import me.pallino.logic.pool.PoolStats
import me.pallino.logic.pool.PoolTarget
import me.pallino.logic.pool.PoolTime
import me.pallino.logic.pool.slug
import me.pallino.logic.prioLabel
import me.pallino.logic.prioMarks
import me.pallino.logic.projectSlug
import me.pallino.logic.timeOf
import me.pallino.logic.timeWordFor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val WEEK_DAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val MONTH_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val SHORT_MONTH_YEAR = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val YEAR_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** What a section is called: "Today", "#Thesis", "!!! Urgent", "Luca". */
internal fun PoolSection.label(today: LocalDate): String = when (val g = group) {
    is PoolGroup.When -> g.label(today)
    is PoolGroup.Of -> g.tag?.let { "#" + it.slug } ?: "No project"
    is PoolGroup.Urgency -> prioLabel(g.priority)
    is PoolGroup.For -> g.person ?: "You"
}

/** "Today", "This week", "February", "January 2027" once the year is another. */
private fun PoolGroup.When.label(today: LocalDate): String = when (time) {
    PoolTime.Overdue -> "Overdue"
    PoolTime.Today -> "Today"
    PoolTime.Tomorrow -> "Tomorrow"
    PoolTime.ThisWeek -> "This week"
    PoolTime.NextWeek -> "Next week"
    PoolTime.Month -> month?.label(today).orEmpty()
    PoolTime.NoDate -> "No date"
    PoolTime.Done -> "Done"
}

/** "February", "January 2027" once the year is another. */
private fun YearMonth.label(today: LocalDate): String = if (year == today.year) month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) else format(MONTH_YEAR)

/** The [day] a note was last written, short as a card wants it: "Today", "Tue" in the last week, "18 Dec", "Dec 2025" once the year is another. */
internal fun writtenOn(day: LocalDate, today: LocalDate): String = when {
    day >= today -> "Today"
    day > today.minusDays(7) -> day.format(WEEK_DAY)
    day.year == today.year -> day.format(MONTH_DAY)
    else -> day.format(SHORT_MONTH_YEAR)
}

internal fun notesSaid(count: Int): String = when (count) {
    0 -> "No notes"
    1 -> "1 note"
    else -> "$count notes"
}

internal fun TaskGrouping.label(): String = when (this) {
    TaskGrouping.Day -> "Day"
    TaskGrouping.Project -> "Project"
    TaskGrouping.Priority -> "Priority"
    TaskGrouping.Person -> "Person"
}

/** The day in few words: "1 overdue, 2 today", "Nothing for today". */
internal fun PoolStats.said(): String =
    listOfNotNull("$overdue overdue".takeIf { overdue > 0 }, "$today today".takeIf { today > 0 }).joinToString(", ").ifEmpty { "Nothing for today" }

/** "1 task", "3 tasks". */
internal fun tasksSaid(count: Int) = if (count == 1) "1 task" else "$count tasks"

/** The date of the sections that are one day. */
internal fun PoolSection.date(today: LocalDate): String? = when (time) {
    PoolTime.Today -> dateLabel(today)
    PoolTime.Tomorrow -> dateLabel(today.plusDays(1))
    else -> null
}

/** [time] ("6:00 PM") as the phone shows the hour: "18:00" when it goes to 24. */
internal fun clockLabel(time: String, hours24: Boolean): String = if (hours24) timeOf(time)?.let(::timeWordFor) ?: time else time

/** This task with its hours as the phone shows them, to be read: never to be saved, a task's own are kept as "6:00 PM". */
@Composable
internal fun Task.onThisClock(): Task {
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    return copy(time = clockLabel(time, hours24), deadlineTime = clockLabel(deadlineTime, hours24))
}

/** The day of [t] in a list: "Today", "Tomorrow", "Yesterday", "Fri 8 Jan", "8 Jan 2028". */
internal fun dayOf(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    today.minusDays(1) -> "Yesterday"
    else -> if (day.year == today.year || day in today..today.plusMonths(6)) dateLabel(day) else day.format(YEAR_DAY)
}

/** When [t] is: its day unless the list says it ([withDay]), and its hour; a deadline alone is "by". */
internal fun whenOf(t: Task, today: LocalDate, hours24: Boolean, withDay: Boolean = true): String {
    val day = t.firstDay() ?: return clockLabel(t.time, hours24)
    val due = t.day == null || day != t.day
    val hour = clockLabel(if (due) t.deadlineTime else t.time, hours24)
    val said = listOfNotNull(dayOf(day, today).takeIf { withDay }, hour.ifEmpty { null }).joinToString(" ")
    return if (due) listOfNotNull("by".takeIf { withDay || hour.isNotEmpty() }, said.ifEmpty { null }).joinToString(" ").ifEmpty { "due" } else said
}

/** What the line being written will be: "Tomorrow 18:00 · !! · #Dinner · Rotaract, with Luca and Marta". */
internal fun previewOf(t: Task, target: PoolTarget, today: LocalDate, hours24: Boolean, manySpaces: Boolean): String = listOfNotNull(
    whenOf(t.copy(deadline = null), today, hours24).ifEmpty { null },
    t.recurrence?.label,
    t.deadline?.let { "by " + dayOf(it, today) + if (t.deadlineTime.isEmpty()) "" else " " + clockLabel(t.deadlineTime, hours24) },
    prioMarks(t.prio).ifEmpty { null },
    target.projectSaid(),
    t.who.takeIf { it.isNotEmpty() && it != ME }?.let { "for $it" },
    target.spaceSaid(manySpaces),
).joinToString(" · ")

/** Where the note being written goes: "#Dinner · Rotaract, with Luca and Marta". */
internal fun previewOf(target: PoolTarget, manySpaces: Boolean): String = listOfNotNull(target.projectSaid(), target.spaceSaid(manySpaces)).joinToString(" · ")

private fun PoolTarget.projectSaid(): String? = name?.let { "#" + projectSlug(it) + if (fresh) " (new)" else "" }

private fun PoolTarget.spaceSaid(manySpaces: Boolean): String? = space.name.takeIf { manySpaces || space.people.isNotEmpty() }?.let { it + withPeople(space.people.map { p -> p.name }) }

/** ", with Luca and Marta": who else sees what goes there. */
internal fun withPeople(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> ", with ${names[0]}"
    2 -> ", with ${names[0]} and ${names[1]}"
    else -> ", with ${names[0]} and ${names.size - 1} more"
}
