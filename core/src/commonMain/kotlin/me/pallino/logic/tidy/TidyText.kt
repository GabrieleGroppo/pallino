package me.pallino.logic.tidy

import me.pallino.logic.add.*
import me.pallino.logic.reminders.ReminderSchedule

/** Keep marks agreed on exactly as written. Rebuild only the parts that changed. */
fun TidyReview.textOnAdd(
    written: String, places: List<String>, now: Double, parts: DayParts,
    calendar: AddCalendar, dateWordFor: (Int, Int) -> String, projectKey: (String) -> String,
): String {
    fun parse(text: String) = TaskParse(text, places, now, calendar, parts)
    val before = parse(written)
    val today = dayOfMoment(now)
    fun dayWord(day: Int) = if (day - today in 2..6) calendar.weekdayName(day).take(3).lowercase() else dateWordFor(day, today)
    val d = disagreements
    val moved = movesProject(aiWins = true)
    val dateChanged = TaskField.Day in d || TaskField.Time in d
    val deadlineChanged = TaskField.Deadline in d || TaskField.DeadlineTime in d

    // the marks written that stay, in their order; [redate]: the day and the time are both written again if either
    // changed, as "sera" can't stay without its "domani"
    fun kept(redate: Boolean): String {
        fun goes(mark: TaskMark) = when (mark) {
            TaskMark.Day -> if (redate) dateChanged else TaskField.Day in d
            TaskMark.Time -> if (redate) dateChanged else TaskField.Time in d
            TaskMark.Deadline -> deadlineChanged
            TaskMark.Priority -> TaskField.Priority in d
            TaskMark.Place -> TaskField.Location in d
            TaskMark.Project -> moved
            else -> false
        }
        val keep = BooleanArray(written.length)
        before.marks.filterNot { goes(it.first) }.forEach { (_, range) -> range.forEach { keep[it] = true } }
        before.marks.filter { goes(it.first) }.forEach { (_, range) -> range.forEach { keep[it] = false } }
        return buildString { for (i in written.indices) append(if (keep[i]) written[i] else ' ') }.replace(SPACES, " ").trim()
    }

    fun fresh(redate: Boolean): List<String> = buildList {
        if (TaskField.Day in d || (redate && dateChanged)) ai.day?.let { add(dayWord(it)) }
        if (TaskField.Time in d || (redate && dateChanged)) ai.time?.let { add("at " + hhmm(it)) }
        if (TaskField.Priority in d) ai.priority?.takeIf { it in 1..3 }?.let { add(prioMarks(it)) }
        if (TaskField.Location in d) ai.location?.let { add("at $it") }
    }
    // a deadline last: a time after it would be its own
    val deadline = if (!deadlineChanged) null else ai.deadline?.let { day ->
        listOfNotNull("by", dayWord(day), ai.deadlineTime?.let(::hhmm)).joinToString(" ")
    }

    val ways = listOf(false, true).flatMap { redate ->
        val k = kept(redate)
        val f = fresh(redate)
        listOf(listOf(ai.title, k) + f, listOf(ai.title) + f + k).map { (it + listOfNotNull(deadline)).filter(String::isNotBlank).joinToString(" ") }
    }.distinct()
    // A time after a deadline would become its time. Reparse each candidate with the same Add settings.
    val expectedProject = if (moved) null else before.projectToken?.let(projectKey)
    return ways.firstOrNull { text ->
        val p = parse(text)
        p.title == ai.title && p.day == ai.day && minutes(p.time) == ai.time &&
            p.deadlineDay == ai.deadline && minutes(p.deadlineAt) == ai.deadlineTime.takeIf { ai.deadline != null } &&
            p.prio == ai.priority && place(p.locVal) == place(ai.location) &&
            p.projectToken?.let(projectKey) == expectedProject &&
            p.tags == before.tags && p.assignedTo == before.assignedTo && p.duration == before.duration &&
            p.reminders == before.reminders && p.recurrence == before.recurrence
    } ?: ways.first()
}

private fun minutes(time: String?) = time?.let { ReminderSchedule.timeOf(formatTime(it)) }
private val SPACES = Regex("\\s+")
