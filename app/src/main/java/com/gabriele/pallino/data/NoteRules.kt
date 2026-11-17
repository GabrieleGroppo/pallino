package com.gabriele.pallino.data

import com.gabriele.pallino.logic.notes.titleFollowingText

/**
 * [note] as the app keeps it: three tags at most, no pin or archive for a template, a project only of its own space
 * ([projectSpace] says a project's, null for none). [DataEditor] and the saving of one note ([updatedNote]) share it.
 */
internal fun fitNote(note: Note, projectSpace: (ProjectId) -> SpaceId?): Note = note.copy(
    tags = capTags(note.tags),
    archived = note.archived && !note.isTemplate,
    pinned = note.pinned && !note.isTemplate,
).let { n ->
    if (n.projectId == null || projectSpace(n.projectId) == n.space) n else n.copy(projectId = null)
}

/** [new] saved over [old]: a title taken from the text, left as it was, follows the new text ([titleFollowingText]). */
internal fun updatedNote(old: Note, new: Note, projectSpace: (ProjectId) -> SpaceId?): Note =
    fitNote(titleFollowingText(old, new), projectSpace)
