package me.pallino.ui.pool

import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.projectSlug
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.notes.rowLines

/** A note as a row of the pool: its first line and what follows, made ready off the main thread. */
data class PoolNoteUi(
    val id: NoteId,
    val space: SpaceId,
    /** Markdown, as [text]. */
    val title: String,
    val text: String,
    /** Its projects, as they are called after "#". */
    val names: List<String>,
    /** Its to-dos done and all of them, if it has some. */
    val todos: Pair<Int, Int>?,
)

/** [n] in [projects]. */
internal fun poolNoteUi(n: NoteHeader, projects: List<Project>): PoolNoteUi {
    val (first, rest) = rowLines(noteCardUi(n))
    return PoolNoteUi(
        n.id, n.space, first.ifBlank { n.title }.ifBlank { "Untitled" }, rest, projects.map { projectSlug(it.name) },
        (n.todoDone to n.todoTotal).takeIf { n.todoTotal > 0 },
    )
}
