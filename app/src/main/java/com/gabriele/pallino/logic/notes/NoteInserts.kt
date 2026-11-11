package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.isTagLine
import com.gabriele.pallino.logic.noteTags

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

/** [word] at the cursor, with a space before it when it would stick to the word before ("Call on" + "2026-11-05"). */
fun insertWord(text: String, start: Int, end: Int, word: String): TextEdit {
    val s = start.coerceIn(0, text.length)
    val glued = s > 0 && !text[s - 1].isWhitespace()
    return insertAt(text, s, end, if (glued) " $word" else word)
}

/** [block] (a template's Markdown) at the cursor, on a line of its own when the cursor is after some text. */
fun insertBlock(text: String, start: Int, end: Int, block: String): TextEdit {
    val s = start.coerceIn(0, text.length)
    return insertAt(text, s, end, if (s > 0 && text[s - 1] != '\n') "\n$block" else block)
}

/**
 * A line starting with [marker] ("- [ ] " for a to-do) where the cursor is: on its line when that is empty, else on a
 * new line after it. The cursor goes after the marker, ready for the item.
 */
fun startLine(text: String, cursor: Int, marker: String): TextEdit {
    val c = cursor.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', c - 1) + 1
    val lineEnd = text.indexOf('\n', c).let { if (it < 0) text.length else it }
    return if (text.substring(lineStart, lineEnd).isBlank()) insertAt(text, lineStart, lineEnd, marker)
    else insertAt(text, lineEnd, lineEnd, "\n$marker")
}

/** Whether #[tag] is written in [text]. */
fun hasTag(text: String, tag: String): Boolean = noteTags(text).any { it.equals(tag, ignoreCase = true) }

/**
 * A note's text with #[tag] written in it as the app writes tags back: on its last line when that is only tags, or
 * else on a line of its own after a blank one. Unchanged when the tag is there already.
 */
fun withTagLine(text: String, tag: String): String {
    if (hasTag(text, tag)) return text
    val body = text.trimEnd()
    return when {
        body.isEmpty() -> "#$tag"
        isTagLine(body.substringAfterLast('\n')) -> "$body #$tag"
        else -> "$body\n\n#$tag"
    }
}

/** A list's title with #[tag] at its end (a line of a list would be one more item). */
fun withTagAtEnd(title: String, tag: String): String =
    if (hasTag(title, tag)) title else "${title.trimEnd()} #$tag".trim()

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
