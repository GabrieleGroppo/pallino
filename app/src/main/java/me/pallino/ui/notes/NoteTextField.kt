package me.pallino.ui.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.data.withPlainLineEnds
import me.pallino.logic.notes.fencedLines

/*
 * Pieces of what a note's text field does to what is typed or pasted in it (NoteTyping puts them together): lists going
 * on at Enter, links over selected words, plain line ends. They edit a TextFieldValue, so they live with the editor.
 */

private val todoPrefixRe = Regex("^(\\s*)([-*+]) \\[[ xX]]\\s?(.*)$")
private val quotePrefixRe = Regex("^(\\s*(?:>[ \\t]?)+)(.*)$")
private val bulletPrefixRe = Regex("^(\\s*)([-*+]) (.*)$")
private val numberPrefixRe = Regex("^(\\s*)(\\d+)([.)]) (.*)$")

/**
 * Keeps lists and quotes going: when Enter is pressed at the end of a to-do, bullet, numbered or quote line that has
 * text, the new line starts with the same marker ("> " in a callout too). Enter on an empty item removes the marker
 * and ends the list; an empty quote line ends the quote with an empty line after it.
 */
internal fun continueLists(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val o = old.text
    val n = new.text
    if (n.length != o.length + 1 || !new.selection.collapsed) return new
    val c = new.selection.start
    if (c == 0 || n[c - 1] != '\n' || n.removeRange(c - 1, c) != o) return new
    val lineStart = if (c < 2) 0 else n.lastIndexOf('\n', c - 2) + 1
    // in a code block, being written too, Enter is only a new line
    if (n.substring(0, lineStart).count { it == '\n' } in fencedLines(n, openEnded = true)) return new
    // the item as it was, also what is after the cursor: its words split keep a mark each
    val line = n.substring(lineStart, c - 1)
    val rest = n.substring(c, n.indexOf('\n', c).let { if (it < 0) n.length else it })
    // a list in a quote goes on in it
    val quote = quotePrefixRe.matchEntire(line)?.groupValues?.get(1).orEmpty()
    val item = line.substring(quote.length)
    val (prefix, content) = todoPrefixRe.matchEntire(item)?.let { quote + "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[3] }
        ?: bulletPrefixRe.matchEntire(item)?.let { quote + "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3] }
        ?: numberPrefixRe.matchEntire(item)?.let { quote + "${it.groupValues[1]}${(it.groupValues[2].toIntOrNull() ?: 0) + 1}${it.groupValues[3]} " to it.groupValues[4] }
        // a quote, a callout too, goes on with its ">"
        ?: if (quote.isEmpty()) return new else quote.trimEnd() + " " to item
    return if (content.isBlank() && rest.isBlank()) {
        // a quote ends with an empty line: the words written next, right under it, would still be part of it
        val gap = if (quotePrefixRe.matches(line) && !bulletPrefixRe.matches(line)) "\n" else ""
        val out = n.substring(0, lineStart) + gap + n.substring(c)
        TextFieldValue(out, TextRange(lineStart + gap.length))
    } else {
        val out = n.substring(0, c) + prefix + n.substring(c)
        TextFieldValue(out, TextRange(c + prefix.length))
    }
}

/** [new] with the line ends pasted from Windows made plain, its selection where it was. */
internal fun plainLineEnds(new: TextFieldValue): TextFieldValue {
    if ('\r' !in new.text) return new
    fun place(i: Int) = new.text.take(i).withPlainLineEnds().length
    return TextFieldValue(new.text.withPlainLineEnds(), TextRange(place(new.selection.start), place(new.selection.end)))
}

/** What a new note's text starts with on Add: its title, a heading, the cursor after it. */
const val NEW_NOTE_START = "# "

/** Whether a note's text on Add has nothing written in it: blank, or the heading it starts with ([NEW_NOTE_START]) alone. */
fun noteTextEmpty(text: String): Boolean = text.isBlank() || text.trim() == "#"

/**
 * A web address pasted over selected words links them: "the docs" selected, "https://…" pasted, and the text has
 * "[the docs](https://…)", with the cursor after it. Anything else typed or pasted stays as it is.
 */
internal fun linkPasted(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    if (old.selection.collapsed || !new.selection.collapsed) return new
    val before = old.text.substring(0, old.selection.min)
    val after = old.text.substring(old.selection.max)
    val n = new.text
    if (n.length <= before.length + after.length || !n.startsWith(before) || !n.endsWith(after)) return new
    val pasted = n.substring(before.length, n.length - after.length).trim()
    val words = old.text.substring(old.selection.min, old.selection.max)
    if (!pastedAddressRe.matches(pasted) || words.isBlank() || '\n' in words) return new
    val link = "[" + words.replace("[", "\\[").replace("]", "\\]") + "](" + pasted + ")"
    return TextFieldValue(before + link + after, TextRange(before.length + link.length))
}

private val pastedAddressRe = Regex("""(?i)(?:https?://|www\.)[^\s()<>]+""")
