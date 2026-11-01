package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId

/*
 * Subtasks, read from a list of tasks: two levels at most (a subtask has no subtasks of its own). Safe against loops
 * in old data.
 */

/** Direct subtasks of [id], in list order. */
fun List<Task>.childrenOf(id: TaskId): List<Task> = filter { it.parentId == id }

/** Every task below [id], at any depth. */
fun List<Task>.descendantsOf(id: TaskId): List<Task> {
    val out = mutableListOf<Task>()
    val seen = mutableSetOf(id)
    var level = childrenOf(id)
    while (level.isNotEmpty()) {
        val fresh = level.filter { seen.add(it.id) }
        out += fresh
        level = fresh.flatMap { childrenOf(it.id) }
    }
    return out
}

/** (done, total) over all the subtasks below [id]. */
fun List<Task>.progressOf(id: TaskId): Pair<Int, Int> = descendantsOf(id).let { d -> d.count { it.done } to d.size }

/** The parents of [id], top-level first. */
fun List<Task>.ancestorsOf(id: TaskId): List<Task> {
    val byId = associateBy { it.id }
    val out = mutableListOf<Task>()
    val seen = mutableSetOf(id)
    var p = byId[byId[id]?.parentId]
    while (p != null && seen.add(p.id)) {
        out.add(0, p)
        p = byId[p.parentId]
    }
    return out
}

/** Whether [id] can take subtasks: only top-level tasks can. */
fun List<Task>.canHaveSubtasks(id: TaskId): Boolean = firstOrNull { it.id == id }?.parentId == null

/** Tasks that [childId] could be put under: top-level, open, in its space, not itself. Empty if it has subtasks. */
fun List<Task>.parentCandidates(childId: TaskId): List<Task> {
    val child = firstOrNull { it.id == childId } ?: return emptyList()
    if (childrenOf(childId).isNotEmpty()) return emptyList()
    return filter { it.id != childId && it.parentId == null && it.space == child.space && !it.done }
}

/** Tasks that could become subtasks of [parentId]: top-level, without subtasks, open, in its space. */
fun List<Task>.subtaskCandidates(parentId: TaskId): List<Task> {
    val parent = firstOrNull { it.id == parentId } ?: return emptyList()
    if (parent.parentId != null) return emptyList()
    val withChildren = mapNotNull { it.parentId }.toSet()
    return filter { it.id != parentId && it.parentId == null && it.id !in withChildren && it.space == parent.space && !it.done }
}
