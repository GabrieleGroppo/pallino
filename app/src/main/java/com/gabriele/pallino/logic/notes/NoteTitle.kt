package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.BlockKind
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.noteTitleFrom
import com.gabriele.pallino.logic.parseBlocks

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
 * leave all the text in view.
 */
fun titleHeadingLine(note: Note): Int? {
    if (note.type == NoteType.List || !hasAutoTitle(note)) return null
    return parseBlocks(note.body).firstOrNull { it.kind == BlockKind.H1 && noteTitleFrom("# " + it.text) == note.title }?.line
}
