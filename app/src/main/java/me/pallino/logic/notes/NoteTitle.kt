package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.logic.autoTitle
import me.pallino.logic.leadingH1Title
import me.pallino.logic.noteTitleFrom

/**
 * Whether [note]'s title is the one its text gives it ([autoTitle]): the title was left empty, or written the same.
 * Rename shows such a title empty, in transparency.
 */
fun hasAutoTitle(note: Note): Boolean = note.title == autoTitle(note.body)

/**
 * [new] as it is saved over [old], as on the web: a note's title is the "# heading" it starts with, unless it was renamed
 * away from it. Without one the title stays as saved while the text changes, so a note is found by the name it had. Only
 * a note with nothing but its first line yet, still being written, goes on taking its title from it.
 */
fun titleFollowingText(old: Note, new: Note): Note {
    if (new.title != old.title) return new
    val heading = leadingH1Title(new.body)
    if (heading != null) {
        val was = leadingH1Title(old.body)
        return if (was == null || old.title.trim() == was) new.copy(title = heading) else new
    }
    val beginning = '\n' !in old.body.trim() && leadingH1Title(old.body) == null && hasAutoTitle(old)
    return if (old.title.isBlank() || beginning) new.copy(title = autoTitle(new.body)) else new
}

/**
 * The line of the "# heading" [note]'s title is taken from, wherever it is in the text, or null. Shown as the title,
 * the note's page and card don't show it again under it; a written title, or one from the first words, leave all the
 * text in view. [fromText] is the title its text gives, when it has been worked out already.
 */
fun titleHeadingLine(note: Note, fromText: String? = null): Int? {
    if (note.title != (fromText ?: autoTitle(note.body))) return null
    return parseBlocks(note.body).firstOrNull { it.kind == BlockKind.H1 && noteTitleFrom("# " + it.text) == note.title }?.line
}
