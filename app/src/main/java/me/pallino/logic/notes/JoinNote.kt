package me.pallino.logic.notes

import me.pallino.data.Note

/**
 * [note], a change made to the note as it was [from], made to the note as it is [now]: changed elsewhere in the meantime
 * (the sync, another page), it keeps both changes, its texts joined ([mergeText]). As the web saves a note.
 */
fun joinedNote(from: Note, note: Note, now: Note): Note {
    fun <T> pick(of: (Note) -> T): T = if (of(note) == of(from)) of(now) else of(note)
    // a project is of its space: the two go together
    val moved = note.space != from.space || note.projectId != from.projectId
    val tags = if (note.tags == from.tags) now.tags else (now.tags.filter { it in note.tags || it !in from.tags } + note.tags).distinct()
    return now.copy(
        title = pick { it.title }, body = mergeText(from.body, note.body, now.body), tags = tags,
        pinned = pick { it.pinned }, archived = pick { it.archived }, type = pick { it.type },
        space = if (moved) note.space else now.space, projectId = if (moved) note.projectId else now.projectId,
    )
}
