package me.pallino.logic.pool

import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.settings.TaskGrouping
import me.pallino.logic.firstDay
import me.pallino.logic.isYours
import me.pallino.logic.mondayOf
import me.pallino.logic.timeOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** The [tasks] that have [group] in common. */
data class PoolSection(val group: PoolGroup, val tasks: List<Task>) {
    /** The stretch of time it is, or null for what is divided by something else. */
    val time: PoolTime? get() = (group as? PoolGroup.When)?.time

    val isDone: Boolean get() = time == PoolTime.Done

    val key: String get() = when (group) {
        is PoolGroup.When -> group.time.name + (group.month ?: "")
        is PoolGroup.Of -> "#" + group.tag?.key.orEmpty()
        is PoolGroup.Urgency -> "!" + group.priority
        is PoolGroup.For -> "@" + group.person.orEmpty()
    }
}

/**
 * [tasks] by when they are, all in one list: the first of a task's day and its deadline says where it goes, so nothing
 * due is left out for having no day. Weeks end on Sunday.
 */
fun poolSections(tasks: List<Task>, today: LocalDate): List<PoolSection> {
    val sunday = mondayOf(today).plusDays(6)
    fun timeOf(t: Task): PoolGroup.When {
        if (t.done) return DONE
        val day = t.firstDay() ?: return PoolGroup.When(PoolTime.NoDate)
        return when {
            day < today -> PoolGroup.When(PoolTime.Overdue)
            day == today -> PoolGroup.When(PoolTime.Today)
            day == today.plusDays(1) -> PoolGroup.When(PoolTime.Tomorrow)
            day <= sunday -> PoolGroup.When(PoolTime.ThisWeek)
            day <= sunday.plusWeeks(1) -> PoolGroup.When(PoolTime.NextWeek)
            else -> PoolGroup.When(PoolTime.Month, YearMonth.from(day))
        }
    }
    return tasks.groupBy(::timeOf).entries.sortedWith(compareBy({ it.key.time }, { it.key.month }))
        .map { (at, list) -> PoolSection(at, if (at == DONE) list else list.sortedWith(BY_WHEN)) }
}

/** What the tasks of [place] can be divided by: by project where there is one to choose, by person where there are others. */
fun Pool.groupingsIn(place: PoolPlace): List<TaskGrouping> = TaskGrouping.entries.filter { by ->
    when (by) {
        TaskGrouping.Day, TaskGrouping.Priority -> true
        TaskGrouping.Project -> place.tag == null && tagsIn(place).isNotEmpty()
        TaskGrouping.Person -> spaces.any { it.people.isNotEmpty() && (place.space == null || it.id == place.space) }
    }
}

/**
 * The tasks of [place] divided by [grouping], all of them whatever it is, each section by when its tasks are: the projects
 * with most to do first, the most urgent first, the user's before the others'. What has none of it, and what is done, last.
 */
fun Pool.sections(place: PoolPlace, grouping: TaskGrouping, today: LocalDate): List<PoolSection> {
    val listed = tasksIn(place)
    if (grouping == TaskGrouping.Day) return poolSections(listed, today)
    val (done, open) = listed.partition { it.done }
    val order = tagsIn(place).withIndex().associate { (i, t) -> t.key to i }
    val sections = open.sortedWith(BY_WHEN).groupBy { t ->
        when (grouping) {
            TaskGrouping.Project -> PoolGroup.Of(tag(keyOf(t)))
            TaskGrouping.Person -> PoolGroup.For(t.who.takeUnless { _ -> t.isYours })
            else -> PoolGroup.Urgency(t.prio)
        }
    }.map { (group, tasks) -> PoolSection(group, tasks) }.sortedWith(
        compareBy<PoolSection> { s ->
            when (val g = s.group) {
                is PoolGroup.Urgency -> g.priority
                is PoolGroup.Of -> if (g.tag == null) 1 else 0
                is PoolGroup.For -> if (g.person == null) 0 else 1
                is PoolGroup.When -> 0
            }
        }.thenByDescending { it.tasks.size }.thenBy { s -> (s.group as? PoolGroup.Of)?.tag?.let { order[it.key] } ?: 0 }.thenBy { (it.group as? PoolGroup.For)?.person },
    )
    return if (done.isEmpty()) sections else sections + PoolSection(DONE, done)
}

private val DONE = PoolGroup.When(PoolTime.Done)

/** By day, then the ones with an hour first, by hour, then the most urgent; else as they are in the list. */
private val BY_WHEN: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.firstDay() }.thenBy { startOf(it) }.thenBy { it.prio }

private fun startOf(t: Task): LocalTime = timeOf(t.time.ifEmpty { if (t.day == null) t.deadlineTime else "" }) ?: LocalTime.MAX

/** The section [task] is in. */
fun List<PoolSection>.of(task: TaskId): PoolSection? = firstOrNull { s -> s.tasks.any { it.id == task } }
