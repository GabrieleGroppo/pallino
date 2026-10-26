package com.gabriele.taskapp.logic

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.taskapp.data.Note

/**
 * The Markdown subset notes understand: # heading, - list, 1. list, - [ ] to-do, > quote,
 * **bold**, _italic_, ==highlight==, plus #tags anywhere in the title or text.
 */
enum class BlockKind { H1, H2, Todo, Bullet, Numbered, Quote, Paragraph }

/** [marker] is the number for a numbered item ("3."). */
data class Block(val kind: BlockKind, val text: String, val line: Int, val done: Boolean = false, val marker: String = "")

private val todoRe = Regex("^\\s*[-*] \\[( |x|X)]\\s?(.*)$")
private val headingRe = Regex("^(#{1,3})\\s+(.*)$")
private val bulletRe = Regex("^\\s*[-*]\\s+(.*)$")
private val numberedRe = Regex("^\\s*(\\d+)\\.\\s+(.*)$")
private val quoteRe = Regex("^>\\s?(.*)$")

fun parseBlocks(body: String): List<Block> = body.split('\n').mapIndexedNotNull { i, l ->
    if (l.isBlank()) return@mapIndexedNotNull null
    headingRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(if (it.groupValues[1].length == 1) BlockKind.H1 else BlockKind.H2, it.groupValues[2], i)
    }
    todoRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x")
    }
    bulletRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Bullet, it.groupValues[1], i) }
    numberedRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Numbered, it.groupValues[2], i, marker = it.groupValues[1] + ".")
    }
    quoteRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Quote, it.groupValues[1], i) }
    Block(BlockKind.Paragraph, l, i)
}

private const val TAG = "(?<![\\w#&/])#[\\p{L}\\p{N}_-]+"
private val tagRe = Regex(TAG)
private val tagOnlyLineRe = Regex("^\\s*($TAG\\s*)+$")

/** "#thesis #research" → [thesis, research]; "# Heading" is not a tag. */
fun noteTags(text: String): List<String> =
    tagRe.findAll(text).map { it.value.drop(1) }.distinctBy { it.lowercase() }.toList()

/** A line made only of tags, which cards show as chips instead of text. */
fun isTagLine(line: String) = tagOnlyLineRe.matches(line)

/** What the note uses, for the feedback chips. */
class NoteStats(body: String) {
    private val lines = body.split('\n')
    val todos = lines.count { todoRe.matches(it) }
    val todosOpen = lines.count { todoRe.matches(it) && it.contains("[ ]") }
    val hasHeading = lines.any { headingRe.matches(it) }
}

data class Seg(val text: String, val bold: Boolean = false, val italic: Boolean = false, val highlight: Boolean = false, val tag: Boolean = false)

private val inlineRe = Regex("\\*\\*[^*]+\\*\\*|==[^=]+==|$TAG|_[^_]+_")

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    inlineRe.findAll(s).forEach { m ->
        if (m.range.first > last) out += Seg(s.substring(last, m.range.first))
        val v = m.value
        out += when {
            v.startsWith("**") -> Seg(v.substring(2, v.length - 2), bold = true)
            v.startsWith("==") -> Seg(v.substring(2, v.length - 2), highlight = true)
            v.startsWith("#") -> Seg(v, tag = true)
            else -> Seg(v.substring(1, v.length - 1), italic = true)
        }
        last = m.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}

/** Flips "- [ ]" ↔ "- [x]" on one line of the body. */
fun toggleTodoLine(body: String, line: Int): String {
    val ls = body.split('\n').toMutableList()
    if (line !in ls.indices) return body
    val m = Regex("\\[( |x|X)]").find(ls[line]) ?: return body
    ls[line] = ls[line].replaceRange(m.range, if (m.groupValues[1] == " ") "[x]" else "[ ]")
    return ls.joinToString("\n")
}

private val todoPrefixRe = Regex("^(\\s*)([-*]) \\[[ xX]]\\s?(.*)$")
private val bulletPrefixRe = Regex("^(\\s*)([-*]) (.*)$")
private val numberPrefixRe = Regex("^(\\s*)(\\d+)\\. (.*)$")

/**
 * Keeps lists going: when Enter is pressed at the end of a to-do, bullet or numbered line that has
 * text, the new line starts with the same marker. Enter on an empty item removes the marker and ends the list.
 */
fun continueLists(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val o = old.text
    val n = new.text
    if (n.length != o.length + 1 || !new.selection.collapsed) return new
    val c = new.selection.start
    if (c == 0 || n[c - 1] != '\n' || n.removeRange(c - 1, c) != o) return new
    val lineStart = if (c < 2) 0 else n.lastIndexOf('\n', c - 2) + 1
    val line = n.substring(lineStart, c - 1)
    val (prefix, content) = todoPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[3] }
        ?: bulletPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3] }
        ?: numberPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2].toInt() + 1}. " to it.groupValues[3] }
        ?: return new
    return if (content.isBlank()) {
        val out = n.substring(0, lineStart) + n.substring(c)
        TextFieldValue(out, TextRange(lineStart))
    } else {
        val out = n.substring(0, c) + prefix + n.substring(c)
        TextFieldValue(out, TextRange(c + prefix.length))
    }
}

/** Turns what was written in the note fields into a saved note. */
fun buildNote(space: Int, title: String, body: String): Note {
    val t = title.trim().ifEmpty { parseBlocks(body).firstOrNull()?.text ?: "Untitled note" }
    return Note(0, space, t, body.trimEnd())
}
