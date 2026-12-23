package me.pallino.ui.pool

import androidx.compose.runtime.Composable
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId

/**
 * What the page at the left of the tasks is given: what is chosen there, which it stays with, and the way back. The line
 * is under both, so it has none of its own.
 */
class PoolBeside(
    /** The space chosen, or null for all of them. */
    val space: SpaceId?,
    /** The projects chosen (one "#" can be several, each in its space), or null for all of them. */
    val projects: Set<ProjectId>?,
    val onTasks: () -> Unit,
    /** The name of the project chosen, to take it off; nothing when there is none. */
    val chosen: @Composable () -> Unit,
)
