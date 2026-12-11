package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.noteTitleFrom

/**
 * Whether [note]'s title is the one its text gives it ([autoTitle]): the title was left empty, or written the same.
 * Such a title follows the text ([titleFollowingText]) and the note's editor shows it empty, in transparency.
 */
fun hasAutoTitle(note: Note): Boolean = note.title == autoTitle(note.type, note.body)

/**
 * [new] as it is saved over [old]: a title taken from the text that the change leaves as it was is taken again from
 * the new text, so it follows the first heading (or the first words, or a list's items) wherever the text is changed.
 */
fun titleFollowingText(old: Note, new: Note): Note =
    if (new.title == old.title && hasAutoTitle(old)) new.copy(title = autoTitle(new.type, new.body)) else new

/**
 * The line of the "# heading" [note]'s title is taken from, wherever it is in the text, or null. Shown as the title,
 * the note's page and card don't show it again under it; a written title, a list's, or one from the first words
 * leave all the text in view. [fromText] is the title its text gives, when it has been worked out already.
 */
fun titleHeadingLine(note: Note, fromText: String? = null): Int? {
    if (note.type == NoteType.List || note.title != (fromText ?: autoTitle(note.type, note.body))) return null
    return parseBlocks(note.body).firstOrNull { it.kind == BlockKind.H1 && noteTitleFrom("# " + it.text) == note.title }?.line
}

/**
 * [note] as a note when it is a list (type List, made when Notes had lists of their own): its items as they are, under
 * its title as a "# heading", which the note's name then follows. A title taken from the items adds no heading: the
 * name is taken from the text, as any note's. Anything else is left as it is.
 */
fun listAsNote(note: Note): Note {
    if (note.type != NoteType.List) return note
    val title = note.title.trim()
    val heading = title.isNotEmpty() && !hasAutoTitle(note)
    val body = if (!heading) note.body else listOf("# $title", note.body.trim('\n')).filter { it.isNotBlank() }.joinToString("\n\n")
    return note.copy(type = NoteType.Note, body = body, title = autoTitle(NoteType.Note, body))
}
