package me.pallino.logic.tidy

/** A validated reading. Days and minutes use Add's local calendar. The clients resolve names to IDs. */
data class Reading(
    val title: String, val day: Int? = null, val time: Int? = null,
    val deadline: Int? = null, val deadlineTime: Int? = null, val priority: Int? = null,
    val location: String? = null, val space: String? = null, val project: String? = null,
)

enum class TaskField { Day, Time, Deadline, DeadlineTime, Priority, Location, Space, Project }

/** A missing day can come from the start of a repeat, or from a time alone. */
fun tidyDay(day: Int?, time: Int?, repeatStart: Int?, today: Int): Int? =
    day ?: repeatStart ?: today.takeIf { time != null }

internal fun place(name: String?) = name?.trim()?.lowercase()?.ifEmpty { null }

/** Compare the answer once. Disagreements are accepted as a group, or the whole draft stays as written. */
class TidyReview(
    rules: Reading, val ai: Reading, spaceKnown: Boolean,
    sameSpaceName: (String, String) -> Boolean, sameProjectName: (String, String) -> Boolean,
) {
    val retitled = ai.title != rules.title
    val disagreements: List<TaskField> = buildList {
        if (rules.day != ai.day) add(TaskField.Day)
        if (rules.time != ai.time) add(TaskField.Time)
        if (rules.deadline != ai.deadline) add(TaskField.Deadline)
        if (rules.deadlineTime != ai.deadlineTime) add(TaskField.DeadlineTime)
        if (rules.priority != ai.priority) add(TaskField.Priority)
        if (place(rules.location) != place(ai.location)) add(TaskField.Location)
        if (spaceKnown && !same(rules.space, ai.space, sameSpaceName)) add(TaskField.Space)
        // Projects belong to a space even when two spaces have a project with the same name.
        if (!same(rules.project, ai.project, sameProjectName) || (TaskField.Space in this && (rules.project != null || ai.project != null))) {
            add(TaskField.Project)
        }
    }

    fun changes(aiWins: Boolean) = if (disagreements.isEmpty()) retitled else aiWins
    fun movesProject(aiWins: Boolean) = aiWins && (TaskField.Space in disagreements || TaskField.Project in disagreements)

    private fun same(a: String?, b: String?, test: (String, String) -> Boolean) =
        if (a == null || b == null) a == b else test(a, b)
}
