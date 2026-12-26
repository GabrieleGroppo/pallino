package me.pallino.logic.notes

import me.pallino.logic.noteTags

// compiled once, not at every call
private val RUN_OF_BLANKS = Regex("[ \\t]{2,}")
private val BLANK_LINES = Regex("\n{3,}")

/** A text after something was put in it, and where the cursor goes. */
data class TextEdit(val text: String, val cursor: Int)

/** [insert] in place of [start]..[end] of [text] (the cursor, or what is selected); the cursor goes after it. */
fun insertAt(text: String, start: Int, end: Int, insert: String): TextEdit {
    val s = start.coerceIn(0, text.length)
    val e = end.coerceIn(s, text.length)
    return TextEdit(text.replaceRange(s, e, insert), s + insert.length)
}

/** [block] (a template's Markdown) at the cursor, on a line of its own when the cursor is after some text. */
fun insertBlock(text: String, start: Int, end: Int, block: String): TextEdit {
    val s = start.coerceIn(0, text.length)
    return insertAt(text, s, end, if (s > 0 && text[s - 1] != '\n') "\n$block" else block)
}

/** Whether #[tag] is written in [text]. */
fun hasTag(text: String, tag: String): Boolean = noteTags(text).any { it.equals(tag, ignoreCase = true) }

/**
 * [text] without #[tag], wherever it is written: the spaces it leaves collapse, and a line that held only tags goes
 * when it is left empty. The indent of a list item stays.
 */
fun withoutTagWritten(text: String, tag: String): String {
    val re = Regex("(?<![\\w#&/])#${Regex.escape(tag)}(?![\\p{L}\\p{N}_-])", RegexOption.IGNORE_CASE)
    // a #word in a link or a web address isn't the tag
    return text.split('\n').zip(replaceInProse(text, re) { "" }.split('\n')).mapNotNull { (line, without) ->
        if (without == line) return@mapNotNull line
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        val rest = without.drop(indent.length).replace(RUN_OF_BLANKS, " ").trim()
        if (rest.isEmpty()) null else indent + rest
    }.joinToString("\n").replace(BLANK_LINES, "\n\n").trimEnd()
}
