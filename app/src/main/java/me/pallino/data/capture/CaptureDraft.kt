package me.pallino.data.capture

import me.pallino.data.ProjectId

/**
 * What a version before 0.31 had on Add, not saved yet: a task's [task] or a note's [body], kept apart as on Add; [isNote]
 * says which one was in front. [title] is a note's title, from a version before notes lost theirs: read so it isn't
 * lost, never written.
 */
data class CaptureDraft(
    val isNote: Boolean = false,
    val task: String = "",
    val title: String = "",
    val body: String = "",
    val project: ProjectId? = null,
) {
    /** Nothing written: there is nothing to find again, whatever the mode or the project picked. */
    val isEmpty: Boolean get() = listOf(task, title, body).all { it.isBlank() }
}
