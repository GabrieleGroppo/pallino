package me.pallino.ui.pool

import java.time.LocalDate
import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.notes.dayOfNote
import me.pallino.logic.projectSlug
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.notes.noteName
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

/** [n] in [projects]; the note of a day is called by it, over what is written in it. */
internal fun poolNoteUi(n: NoteHeader, projects: List<Project>, today: LocalDate): PoolNoteUi {
    val lines = rowLines(noteCardUi(n))
    val (first, rest) = if (dayOfNote(n.title) == null) lines else noteName(n.title, today) to listOf(lines.first, lines.second).filter { it.isNotBlank() }.joinToString("  ·  ")
    return PoolNoteUi(
        n.id, n.space, first.ifBlank { n.title }.ifBlank { "Untitled" }, rest, projects.map { projectSlug(it.name) },
        (n.todoDone to n.todoTotal).takeIf { n.todoTotal > 0 },
    )
}
