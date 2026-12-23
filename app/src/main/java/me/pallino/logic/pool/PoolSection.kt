package me.pallino.logic.pool

import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.firstDay
import me.pallino.logic.mondayOf
import me.pallino.logic.timeOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** When the tasks of a section are, in the order the pool shows them. */
enum class PoolTime { Overdue, Today, Tomorrow, ThisWeek, NextWeek, Month, NoDate, Done }

/** The [tasks] of one stretch of time; [month] for the ones further than next week. */
data class PoolSection(val time: PoolTime, val month: YearMonth? = null, val tasks: List<Task>) {
    val key: String get() = time.name + (month ?: "")
}

/**
 * [tasks] by when they are, all in one list: the first of a task's day and its deadline says where it goes, so nothing
 * due is left out for having no day. Weeks end on Sunday.
 */
fun poolSections(tasks: List<Task>, today: LocalDate): List<PoolSection> {
    val sunday = mondayOf(today).plusDays(6)
    fun timeOf(t: Task): Pair<PoolTime, YearMonth?> {
        if (t.done) return PoolTime.Done to null
        val day = t.firstDay() ?: return PoolTime.NoDate to null
        return when {
            day < today -> PoolTime.Overdue to null
            day == today -> PoolTime.Today to null
            day == today.plusDays(1) -> PoolTime.Tomorrow to null
            day <= sunday -> PoolTime.ThisWeek to null
            day <= sunday.plusWeeks(1) -> PoolTime.NextWeek to null
            else -> PoolTime.Month to YearMonth.from(day)
        }
    }
    return tasks.groupBy(::timeOf)
        .map { (at, list) -> PoolSection(at.first, at.second, if (at.first == PoolTime.Done) list else list.sortedWith(BY_WHEN)) }
        .sortedWith(compareBy({ it.time }, { it.month }))
}

/** By day, then the ones with an hour first, by hour, then the most urgent; else as they are in the list. */
private val BY_WHEN: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.firstDay() }.thenBy { startOf(it) }.thenBy { it.prio }

private fun startOf(t: Task): LocalTime = timeOf(t.time.ifEmpty { if (t.day == null) t.deadlineTime else "" }) ?: LocalTime.MAX

/** The section [task] is in. */
fun List<PoolSection>.of(task: TaskId): PoolSection? = firstOrNull { s -> s.tasks.any { it.id == task } }
