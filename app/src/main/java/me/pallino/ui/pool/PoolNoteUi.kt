package me.pallino.ui.pool

import me.pallino.data.NoteId
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.projectSlug
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.notes.rowLines

/** A note as a row of the pool: its first line and what follows, made ready off the main thread. */
data class PoolNoteUi(
    val id: NoteId,
    val space: SpaceId,
    val project: ProjectId?,
    /** Markdown, as [text]. */
    val title: String,
    val text: String,
    /** Its project, as it is called after "#". */
    val name: String?,
    /** Its to-dos done and all of them, if it has some. */
    val todos: Pair<Int, Int>?,
)

internal fun poolNoteUi(n: NoteHeader, projectName: String?): PoolNoteUi {
    val (first, rest) = rowLines(noteCardUi(n))
    return PoolNoteUi(
        n.id, n.space, n.projectId, first.ifBlank { n.title }.ifBlank { "Untitled" }, rest, projectName?.let(::projectSlug),
        (n.todoDone to n.todoTotal).takeIf { n.todoTotal > 0 },
    )
}
