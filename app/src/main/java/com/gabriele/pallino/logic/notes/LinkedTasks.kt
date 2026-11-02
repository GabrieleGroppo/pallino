package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import java.time.LocalDate
import java.time.MonthDay

/**
 * The tasks already made from a note, to recognize what extracting it again finds there. A task whose words
 * ([Task.source]) are still in the note is as it was: nothing is proposed for it, whatever its dates would now read as
 * ("domani" written last week). One whose words changed gets what the note now says, for the user to confirm. Titles
 * are compared by [key]; each task is found once, a second action found as the same task is a repeat.
 */
internal class LinkedTasks(note: Note, existing: List<Task>, private val key: (String) -> String) {
    /** What extraction reads, and what [Task.source] is found in. */
    private val text = note.title + "\n" + note.body
    private val tasks = existing.filter { it.noteId == note.id }
    private val found = mutableSetOf<TaskId>()

    /** The note's task an action is, by its [words] first, then by its [title]; null for a new one. */
    fun match(title: String, words: String?): Task? =
        tasks.firstOrNull { words != null && it.source.isNotEmpty() && it.source == words } ?: tasks.firstOrNull { key(it.title) == key(title) }

    /**
     * [task] changed as [fresh] (the same action as the note says it now) says, with [words] as its new source; null
     * when nothing is to change: found already, done, extracted before Pallino kept the words, words unchanged, or the
     * note saying nothing different. Only what the note now says is changed, nothing is cleared, and the day only
     * when the note gives one ([explicitDay]), not the one a time implies; for a repeat, only when it moves the repeat
     * to another day of the week, of the month or of the year (its first day is just the next one).
     */
    fun refreshed(task: Task, fresh: Task, explicitDay: LocalDate?, words: String): Task? {
        if (!found.add(task.id) || task.done || task.source.isEmpty() || task.source in text) return null
        val changed = task.copy(
            title = if (key(fresh.title) == key(task.title)) task.title else fresh.title,
            desc = fresh.desc.ifBlank { task.desc },
            day = explicitDay?.takeUnless { day -> repeatsOnTheSameDay(task.day, day, fresh.recurrence ?: task.recurrence) } ?: task.day,
            time = fresh.time.ifEmpty { task.time },
            duration = fresh.duration ?: task.duration,
            deadline = fresh.deadline ?: task.deadline,
            deadlineTime = fresh.deadlineTime.ifEmpty { task.deadlineTime },
            prio = fresh.prio.takeIf { it != NO_PRIORITY } ?: task.prio,
            who = fresh.who.ifEmpty { task.who },
            location = fresh.location.ifEmpty { task.location },
            reminders = fresh.reminders.ifEmpty { task.reminders },
            recurrence = fresh.recurrence ?: task.recurrence,
        )
        return changed.takeIf { it != task }?.copy(source = words)
    }

    /** Whether a task repeating as [recurrence] falls on the same days from [old] as from [new]. */
    private fun repeatsOnTheSameDay(old: LocalDate?, new: LocalDate, recurrence: Recurrence?): Boolean = old != null && when (recurrence?.unit) {
        null -> false
        RepeatUnit.Day, RepeatUnit.Weekday -> true
        RepeatUnit.Week -> old.dayOfWeek == new.dayOfWeek
        RepeatUnit.Month -> old.dayOfMonth == new.dayOfMonth
        RepeatUnit.Year -> MonthDay.from(old) == MonthDay.from(new)
    }

    /** Whether [task] can have what's found under it: an open top-level task. */
    fun canHaveSubtasks(task: Task) = task.parentId == null && !task.done

    private companion object {
        const val NO_PRIORITY = 4
    }
}
