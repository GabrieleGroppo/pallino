package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.ai.AiExtraction

/**
 * A task heard, to look at before it is added. Its project is still a [name], and [Task.who] what was said: where it goes
 * is decided after, knowing the [space] the AI understood it is for, if it did. [said] are its words, as they were heard.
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

/** It is [other], found again as more was said: called the same, or in the same words, or in them and some more. */
fun SpokenTask.isAgain(other: SpokenTask): Boolean = task.title.equals(other.task.title, ignoreCase = true) || said.goesOnAs(other.said) || other.said.goesOnAs(said)

private fun String.goesOnAs(longer: String) = isNotEmpty() && longer.startsWith(this, ignoreCase = true) && longer.getOrNull(length)?.isLetterOrDigit() != true
