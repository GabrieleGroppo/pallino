package com.gabriele.pallino.data.capture

import com.gabriele.pallino.data.ProjectId

/**
 * What was being written on Add and not saved yet: a task's [task], a note's [body], a [list] as Markdown under its
 * [listTitle], or a [bookmarkUrl]. They are kept apart, as on Add, and [isNote], [isList] and [isBookmark] say which one
 * was in front. [title] is a note's title, from a version before notes lost theirs: read so it isn't lost, never written.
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
    val listTitle: String = "",
) {
    /** Nothing written: there is nothing to find again, whatever the mode or the project picked. */
    val isEmpty: Boolean get() = listOf(task, title, body, list, listTitle, bookmarkUrl).all { it.isBlank() }
}
