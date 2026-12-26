package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.NoteStats
import me.pallino.logic.filterTags
import java.time.Instant

/**
 * The version of the rules [noteDerived] follows ([previewSource], the to-dos, the title's heading, the tags): raised
 * when one of them changes, so that what was worked out with the old one is worked out again.
 */
const val NOTE_DERIVED_VERSION = 2 // 2: no bookmark reads only its notes, no list keeps its title over its text

/**
 * What a list of notes needs of a note's text, worked out once when the note is saved, so that the list doesn't read
 * the text: the start a card is made from, the to-dos outside code and how many are ticked, the line of the heading the
 * title is taken from, every #tag written.
 */
data class NoteDerived(
    val preview: String,
    val todoTotal: Int,
    val todoDone: Int,
    val titleLine: Int?,
    val filterTags: List<String>,
)

fun noteDerived(note: Note): NoteDerived {
    val stats = NoteStats(note.body)
    return NoteDerived(previewSource(note.body), stats.todos, stats.todos - stats.todosOpen, titleHeadingLine(note), note.filterTags())
}

/** [note] as a list of notes reads it, with what its text gives worked out now. */
fun noteHeader(note: Note, derived: NoteDerived = noteDerived(note)): NoteHeader = NoteHeader(
    id = note.id, space = note.space, title = note.title, tags = note.tags, projectId = note.projectId,
    type = note.type, archived = note.archived, createdAt = note.createdAt, preview = derived.preview,
    filterTags = derived.filterTags, todoTotal = derived.todoTotal, todoDone = derived.todoDone, titleLine = derived.titleLine,
)

/** The notes written or changed last first; those from before it was kept, last. */
fun List<NoteHeader>.lastWrittenFirst(): List<NoteHeader> = sortedByDescending { it.updatedAt ?: it.createdAt ?: Instant.EPOCH }
