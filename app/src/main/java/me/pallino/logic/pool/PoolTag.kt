package me.pallino.logic.pool

import me.pallino.data.Project
import me.pallino.data.SpaceId

/**
 * Something called up with "#": the project of that name, one in each space that has it, and the plain tags written the
 * same way. A project stays a project, with its id and its note; this is only how it is named and looked at.
 */
data class PoolTag(
    /** [tagKey] of its name. */
    val key: String,
    val name: String,
    val projects: List<Project>,
    /** The spaces with a task, a note or a project of this name, in the spaces' order. */
    val spaces: List<SpaceId>,
    /** The tasks still to do, by space. */
    val open: Map<SpaceId, Int>,
) {
    /** The tasks still to do in [space], or everywhere. */
    fun openIn(space: SpaceId?): Int = if (space == null) open.values.sum() else open[space] ?: 0

    fun projectIn(space: SpaceId): Project? = projects.firstOrNull { it.space == space }
}
