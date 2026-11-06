package com.gabriele.pallino.data.capture

import com.gabriele.pallino.data.ProjectId

/**
 * What was being written on Add and not saved yet: a task's [task], a note's [title] and [body], a [list] as Markdown or
 * a [bookmarkUrl]. They are kept apart, as on Add, and [isNote], [isList] and [isBookmark] say which one was in front.
 */
data class CaptureDraft(
    val isNote: Boolean = false,
    val isList: Boolean = false,
    val isBookmark: Boolean = false,
    val task: String = "",
    val title: String = "",
    val body: String = "",
    val list: String = "",
    val bookmarkUrl: String = "",
    val project: ProjectId? = null,
) {
    /** Nothing written: there is nothing to find again, whatever the mode or the project picked. */
    val isEmpty: Boolean get() = listOf(task, title, body, list, bookmarkUrl).all { it.isBlank() }
}
