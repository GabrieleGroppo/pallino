package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.data.sameProjectName
import com.gabriele.pallino.data.sameSpaceName
import com.gabriele.pallino.logic.formatTime
import com.gabriele.pallino.logic.timeOf
import java.time.LocalTime
import java.util.Locale

/** What the rules of Add and the AI can read differently in a task, and where they put it. */
enum class TaskField { Day, Time, Deadline, DeadlineTime, Priority, Location, Space, Project }

/**
 * A task as written on Add ([written]), read by the rules ([rules]) and by the AI ([ai]). Where the two agree, the AI
 * only gives the task its title as an action. Where they don't ([disagreements]: something read differently, or read
 * by one of them only), one of them wins as a whole: the AI ([applyTo] with aiWins), or the rules, which leave the task
 * as written. The rules are never mixed with half of the AI's reading, so a title without the words of a date can't
 * end up on a task without that date.
 */
data class Prettified(
    val written: String,
    val rules: TaskReading,
    val ai: TaskReading,
    /** The space [ai] puts the task in ([TaskReading.space] by name); null where it has none to put it in. */
    val aiSpace: SpaceId? = null,
    /** The project [ai] puts the task in ([TaskReading.project] by name), in [aiSpace]; null for none, or a new one. */
    val aiProject: ProjectId? = null,
) {
    val disagreements: List<TaskField> = buildList {
        if (rules.day != ai.day) add(TaskField.Day)
        if (rules.time != ai.time) add(TaskField.Time)
        if (rules.deadline != ai.deadline) add(TaskField.Deadline)
        if (rules.deadlineTime != ai.deadlineTime) add(TaskField.DeadlineTime)
        if (rules.priority != ai.priority) add(TaskField.Priority)
        if (place(rules.location) != place(ai.location)) add(TaskField.Location)
        val sameSpace = same(rules.space, ai.space, ::sameSpaceName)
        if (!sameSpace && aiSpace != null) add(TaskField.Space)
        // a project is of its space: another space is another project, even of the same name
        if (!same(rules.project, ai.project, ::sameProjectName) || (TaskField.Space in this && (rules.project != null || ai.project != null))) {
            add(TaskField.Project)
        }
    }

    /** The AI words the task otherwise than the rules left it. */
    val retitled: Boolean get() = ai.title != rules.title

    /**
     * Whether [applyTo] puts the task in the AI's space or project: then the project written with "&" isn't the one
     * it goes in.
     */
    fun movesProject(aiWins: Boolean): Boolean = aiWins && (TaskField.Space in disagreements || TaskField.Project in disagreements)

    /** Whether [applyTo] changes a task the rules read. */
    fun changes(aiWins: Boolean): Boolean = if (disagreements.isEmpty()) retitled else aiWins

    /**
     * [task] (what the rules read, saved or about to be) tidied: its title the AI's, and where they disagree the AI's
     * reading when [aiWins]; then it keeps [written] as its source, to be seen on its page. Otherwise [task] as it is.
     * Only the fields that disagree are taken from the AI: a place both read keeps the name the rules gave it.
     */
    fun applyTo(task: Task, aiWins: Boolean): Task {
        if (!changes(aiWins)) return task
        if (disagreements.isEmpty()) return task.copy(title = ai.title, source = written)
        var tidied = task.copy(title = ai.title, source = written)
        disagreements.forEach { field ->
            tidied = when (field) {
                TaskField.Day -> tidied.copy(day = ai.day)
                TaskField.Time -> tidied.copy(time = ai.time?.let(::taskTime).orEmpty())
                TaskField.Deadline -> tidied.copy(deadline = ai.deadline)
                TaskField.DeadlineTime -> tidied.copy(deadlineTime = ai.deadlineTime?.let(::taskTime).orEmpty())
                TaskField.Priority -> tidied.copy(prio = ai.priority ?: NO_PRIORITY)
                TaskField.Location -> tidied.copy(location = ai.location.orEmpty())
                // its project goes with it: the AI's in that space, or none
                TaskField.Space -> tidied.copy(space = aiSpace ?: tidied.space, projectId = aiProject)
                TaskField.Project -> tidied.copy(projectId = aiProject)
            }
        }
        // a deadline's time goes with its deadline
        return if (tidied.deadline == null) tidied.copy(deadlineTime = "") else tidied
    }

    companion object {
        /** What the rules read in [task]: the reading the AI is given to check. */
        fun readingOf(task: Task): TaskReading = TaskReading(
            title = task.title,
            day = task.day,
            time = timeOf(task.time),
            deadline = task.deadline,
            deadlineTime = timeOf(task.deadlineTime),
            priority = task.prio.takeIf { it in 1..3 },
            location = task.location.ifBlank { null },
        )

        private fun place(name: String?) = name?.trim()?.lowercase(Locale.ROOT)?.ifEmpty { null }

        private fun same(a: String?, b: String?, sameName: (String, String) -> Boolean) =
            if (a == null || b == null) a == b else sameName(a, b)

        private fun taskTime(time: LocalTime) = formatTime(String.format(Locale.ROOT, "%d:%02d", time.hour, time.minute))

        private const val NO_PRIORITY = 4
    }
}
