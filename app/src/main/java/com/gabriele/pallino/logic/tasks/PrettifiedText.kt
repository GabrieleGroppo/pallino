package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.logic.TaskMark
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.dateWordFor
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.projectKey
import com.gabriele.pallino.logic.timeWordFor
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * The AI's reading of [Prettified.written] written back in Add's words, to go in its field: the AI's title, the marks
 * the rules read where the AI agrees, as they were written ("domani alle 7"), and Add's own for what it reads otherwise,
 * as the bar's shortcuts write them ("tomorrow", "at 19:00", "by mon 17:00", "!!", "at Banca"). Then the task is
 * the AI's and stays editable like any other: the chips and the bar read it. Tags, people, durations, reminders and
 * repeats stay as they were written. Where the AI puts the task in another space or project ([movesProject]), the
 * "&project" written goes: Add moves to the AI's space and project itself.
 *
 * The words are read back with the rules, as Add will read them: of the ways of putting them, the first read as the AI
 * read the task is the one given (a time after a deadline would be the deadline's, so it goes before). One that can't
 * be ([Prettified.ai]'s title says a date, say) is given all the same: the chips show what it is.
 */
fun Prettified.textOnAdd(places: List<String> = emptyList(), now: LocalDateTime = LocalDateTime.now(), dayParts: DayParts = DayParts()): String {
    val before = TaskParse(written, places, now, dayParts)
    val today = now.toLocalDate()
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
        return written.indices.joinToString("") { i -> if (keep[i]) written[i].toString() else " " }.replace(SPACES, " ").trim()
    }

    fun fresh(redate: Boolean): List<String> = buildList {
        if (TaskField.Day in d || (redate && dateChanged)) ai.day?.let { add(dayWord(it, today)) }
        if (TaskField.Time in d || (redate && dateChanged)) ai.time?.let { add("at " + timeWordFor(it)) }
        if (TaskField.Priority in d) ai.priority?.takeIf { it in 1..3 }?.let { add(prioMarks(it)) }
        if (TaskField.Location in d) ai.location?.let { add("at $it") }
    }
    // a deadline last: a time after it would be its own
    val deadline = if (!deadlineChanged) null else ai.deadline?.let { day ->
        listOfNotNull("by", dayWord(day, today), ai.deadlineTime?.let(::timeWordFor)).joinToString(" ")
    }

    val ways = listOf(false, true).flatMap { redate ->
        val k = kept(redate)
        val f = fresh(redate)
        listOf(listOf(ai.title, k) + f, listOf(ai.title) + f + k).map { (it + listOfNotNull(deadline)).filter(String::isNotBlank).joinToString(" ") }
    }.distinct()
    return ways.firstOrNull { readsAsAi(it, before, places, now, dayParts, moved) } ?: ways.first()
}

/** Whether [text], read by the rules, is the task as the AI read it: what it reads, and what the rules alone do. */
private fun Prettified.readsAsAi(text: String, before: TaskParse, places: List<String>, now: LocalDateTime, dayParts: DayParts, moved: Boolean): Boolean {
    val parse = TaskParse(text, places, now, dayParts)
    val task = parse.toTask(SpaceId(""))
    val was = before.toTask(SpaceId(""))
    val read = Prettified.readingOf(task)
    val deadlineTime = ai.deadlineTime.takeIf { ai.deadline != null }
    val project = if (moved) null else before.projectToken
    return read.title == ai.title && read.day == ai.day && read.time == ai.time && read.deadline == ai.deadline &&
        read.deadlineTime == deadlineTime && read.priority == ai.priority && place(read.location) == place(ai.location) &&
        parse.projectToken?.let(::projectKey) == project?.let(::projectKey) &&
        task.tags == was.tags && task.who == was.who && task.duration == was.duration && task.reminders == was.reminders &&
        task.recurrence == was.recurrence
}

/** "today", "tomorrow", within the week its day ("mon"), as the bar's Date menu offers them; further on, "14/1". */
private fun dayWord(day: LocalDate, today: LocalDate): String =
    if (day.toEpochDay() - today.toEpochDay() in 2..6) day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase(Locale.ROOT)
    else dateWordFor(day, today)

private fun place(name: String?) = name?.trim()?.lowercase(Locale.ROOT)?.ifEmpty { null }

private val SPACES = Regex("\\s+")
