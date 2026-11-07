package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.tasks.statusAt
import java.time.LocalDate
import java.time.LocalDateTime

/** [TaskFilters.project] for the tasks without a project (project ids are UUIDs, never empty). */
const val NO_PROJECT = ""

/** [TaskFilters.prio] for the tasks without a priority: a task's own "none" ([Task.prio] 4). */
const val NO_PRIORITY = 4

/** When a task is, for the filters of Tasks, seen from a given day. */
enum class DayFilter(val label: String) {
    Any("Any"),
    /** Open, with its day or its deadline gone. */
    Overdue("Overdue"),
    /** With its day or its deadline today. */
    Today("Today"),
    /** With its day or its deadline from today to six days from now. */
    Week("Next 7 days"),
    Deadline("With a deadline"),
    /** In the Inbox. */
    NoDate("No date");

    fun matches(t: Task, today: LocalDate): Boolean = when (this) {
        Any -> true
        Overdue -> !t.done && listOfNotNull(t.day, t.deadline).any { it.isBefore(today) }
        Today -> t.day == today || t.deadline == today
        Week -> listOfNotNull(t.day, t.deadline).any { daysFrom(today, it) in 0..6 }
        Deadline -> t.deadline != null
        NoDate -> t.day == null
    }
}

/**
 * The filters of Tasks, beyond the space and the note it can be showing: each one is "any" by default, but completed
 * tasks are hidden until they are asked for. They are kept as they were left (in the preferences).
 * A subtask is shown or not on its own, like any task.
 */
data class TaskFilters(
    /** A project's id, [NO_PROJECT] for the tasks without one, or null for any. */
    val project: String? = null,
    /** 1 (urgent) to 3, [NO_PRIORITY], or 0 for any. */
    val prio: Int = 0,
    /** Who the task is for: [ME], a person of its space, "" for nobody, or null for anyone. */
    val who: String? = null,
    val day: DayFilter = DayFilter.Any,
    /** To do or in progress ([statusAt]), or null for any; completed tasks are [hideDone]'s. */
    val status: TaskStatus? = null,
    val hideDone: Boolean = true,
) {
    /** Whether [t] passes, on [today] at [now] (for the tasks whose day and time have come: in progress). */
    fun matches(t: Task, today: LocalDate, now: LocalDateTime = today.atStartOfDay()): Boolean =
        (project == null || (t.projectId?.value ?: NO_PROJECT) == project) && (prio == 0 || t.prio == prio) &&
            (who == null || t.who == who) && day.matches(t, today) && (status == null || t.statusAt(now) == status) &&
            (!hideDone || !t.done)

    /** Whether a filter is changed from how they start (with completed tasks hidden). */
    val any: Boolean get() = this != TaskFilters()

    /**
     * The filters for another space: a project or a person belong to the space they were picked in, so they go back
     * to any; "no project", you and nobody stay. On All ([toAll]) the projects aren't shown to be picked, so "no
     * project" goes back to any too, or it would hide tasks with no chip to undo it.
     */
    fun forOtherSpace(toAll: Boolean = false): TaskFilters =
        copy(project = project.takeIf { it == NO_PROJECT && !toAll }, who = who.takeIf { it == null || it == ME || it.isEmpty() })

    /**
     * The filters as they apply where [projects] (ids) and [people] are the ones there: a project or a person that
     * isn't (deleted, renamed, or saved for a space no longer shown) counts as any.
     */
    fun keeping(projects: Collection<String>, people: Collection<String>): TaskFilters = copy(
        project = project.takeIf { it == null || it == NO_PROJECT || it in projects },
        who = who.takeIf { it == null || it.isEmpty() || it == ME || it in people },
    )
}
