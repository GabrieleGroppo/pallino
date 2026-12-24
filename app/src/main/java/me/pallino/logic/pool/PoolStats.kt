package me.pallino.logic.pool

import me.pallino.data.Space
import java.time.LocalDate

/** How much of a [space]'s work is done. */
data class SpaceShare(val space: Space, val done: Int, val all: Int)

/** The pool in numbers, as its list counts them: a subtask is part of its task. */
data class PoolStats(
    val today: Int = 0,
    val overdue: Int = 0,
    val toDo: Int = 0,
    val done: Int = 0,
    /** The spaces with tasks, in their order. */
    val spaces: List<SpaceShare> = emptyList(),
)

/** What is in [place] in numbers. */
fun Pool.stats(today: LocalDate, place: PoolPlace = PoolPlace()): PoolStats {
    val listed = tasksIn(place)
    val sections = poolSections(listed, today).groupBy { it.time }.mapValues { (_, s) -> s.sumOf { it.tasks.size } }
    val done = listed.count { it.done }
    return PoolStats(
        sections[PoolTime.Today] ?: 0, sections[PoolTime.Overdue] ?: 0, listed.size - done, done,
        spaces.mapNotNull { s -> listed.filter { it.space == s.id }.takeIf { it.isNotEmpty() }?.let { SpaceShare(s, it.count { t -> t.done }, it.size) } },
    )
}
