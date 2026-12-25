package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.ai.AiExtraction

/**
 * A task heard, to look at before it is added. Its project is still a [name], and [Task.who] what was said: where it goes
 * is decided after, knowing the [space] the AI understood it is for, if it did. A [name] of "" is no project at all, chosen
 * by hand: not even the one looked at. [said] are its words, as they were heard.
 * [parent] is the index of the one it is under, always before it.
 */
data class SpokenTask(val task: Task, val name: String? = null, val parent: Int? = null, val space: SpaceId? = null, val said: String = "")

/** What was found in what was said: by the AI or, with it off or with a [problem], by the rules of the line. */
data class SpokenTasks(val tasks: List<SpokenTask>, val byAi: Boolean = false, val problem: AiExtraction? = null)

/** Without the one at [index]; what was under it stands on its own. */
fun List<SpokenTask>.without(index: Int): List<SpokenTask> = filterIndexed { i, _ -> i != index }.map { t ->
    t.copy(parent = t.parent?.let { if (it == index) null else if (it > index) it - 1 else it })
}

/** With [more], heard after them. */
fun List<SpokenTask>.and(more: List<SpokenTask>): List<SpokenTask> = this + more.map { t -> t.copy(parent = t.parent?.plus(size)) }

/**
 * Which one of [before] each of these is, found again as more was said: the one called the same or, if none is, the one in
 * the same words, or in them and some more. Null for a new one. Two are never the same one, even said in the same words.
 */
fun List<SpokenTask>.among(before: List<SpokenTask>): List<Int?> {
    val found = arrayOfNulls<Int>(size)
    val left = before.indices.toMutableSet()
    fun pair(same: (SpokenTask, SpokenTask) -> Boolean) = forEachIndexed { i, t ->
        if (found[i] == null) found[i] = left.firstOrNull { same(t, before[it]) }?.also(left::remove)
    }
    pair { a, b -> a.task.title.equals(b.task.title, ignoreCase = true) }
    pair { a, b -> a.said.isNotEmpty() && a.said.equals(b.said, ignoreCase = true) }
    pair { a, b -> a.said.goesOnAs(b.said) || b.said.goesOnAs(a.said) }
    return found.toList()
}

/** What was changed by hand in a task heard: its line, as it was and as it is, and its description ([desc]) if that did. */
class SpokenEdit(private val before: PoolLine, private val after: PoolLine, private val desc: String? = null) {
    /** The project and the person it has now, "" for none; null when they weren't touched. */
    val name: String? = after.name.orEmpty().takeIf { tagKey(it) != tagKey(before.name.orEmpty()) }
    val who: String? = after.who.orEmpty().takeIf { it != before.who.orEmpty() }

    val isEmpty: Boolean get() = desc == null && before.text == after.text

    /** Only what was touched is changed in [heard]: the rest can still be corrected by voice. */
    fun on(heard: SpokenTask): SpokenTask =
        heard.copy(task = heard.task.changed(before, after).let { it.copy(desc = desc ?: it.desc, who = who ?: it.who) }, name = name ?: heard.name)
}

private fun String.goesOnAs(longer: String) = isNotEmpty() && longer.startsWith(this, ignoreCase = true) && longer.getOrNull(length)?.isLetterOrDigit() != true
