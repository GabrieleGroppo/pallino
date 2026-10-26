package com.gabriele.taskapp.logic

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.taskapp.data.LineKind
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.NoteLine

/** The small Markdown subset notes understand: # heading, - list, - [ ] to-do, > quote, **bold**, _italic_. */
enum class BlockKind { H1, H2, Todo, Bullet, Quote, Paragraph }

data class Block(val kind: BlockKind, val text: String, val line: Int, val done: Boolean = false)

private val todoRe = Regex("^\\s*[-*] \\[( |x|X)]\\s?(.*)$")
private val headingRe = Regex("^(#{1,3})\\s+(.*)$")
private val bulletRe = Regex("^\\s*[-*]\\s+(.*)$")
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
    quoteRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Quote, it.groupValues[1], i) }
    Block(BlockKind.Paragraph, l, i)
}

/** What the note uses, to light up the tiles. */
class NoteStats(body: String) {
    private val lines = body.split('\n')
    val todos = lines.count { todoRe.matches(it) }
    val todosOpen = lines.count { todoRe.matches(it) && it.contains("[ ]") }
    val hasHeading = lines.any { Regex("^#{1,3}\\s").containsMatchIn(it) }
    val hasBold = Regex("\\*\\*[^*]+\\*\\*").containsMatchIn(body)
    val hasItalic = Regex("(^|[^\\w*])_[^_]+_").containsMatchIn(body)
    val hasList = lines.any { bulletRe.matches(it) && !todoRe.matches(it) }
    val hasQuote = lines.any { quoteRe.matches(it) }
}

data class Seg(val text: String, val bold: Boolean = false, val italic: Boolean = false)

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    Regex("\\*\\*[^*]+\\*\\*|_[^_]+_").findAll(s).forEach { m ->
        if (m.range.first > last) out += Seg(s.substring(last, m.range.first))
        val v = m.value
        out += if (v.startsWith("**")) Seg(v.substring(2, v.length - 2), bold = true) else Seg(v.substring(1, v.length - 1), italic = true)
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

/** Inserts a line prefix at the start of the line holding the cursor (or a new last line when unfocused). */
fun insertLinePrefix(v: TextFieldValue, prefix: String, focused: Boolean): TextFieldValue {
    val b = v.text
    return if (focused) {
        val cursor = v.selection.start
        val lineStart = if (cursor == 0) 0 else b.lastIndexOf('\n', cursor - 1) + 1
        val nb = b.substring(0, lineStart) + prefix + b.substring(lineStart)
        TextFieldValue(nb, TextRange(cursor + prefix.length))
    } else {
        val nb = b + (if (b.isNotEmpty() && !b.endsWith('\n')) "\n" else "") + prefix
        TextFieldValue(nb, TextRange(nb.length))
    }
}

/** Wraps the selection (or the word "text") with a Markdown symbol. */
fun wrapSelection(v: TextFieldValue, sym: String, focused: Boolean): TextFieldValue {
    val b = v.text
    val s = if (focused) v.selection.min else b.length
    val e = if (focused) v.selection.max else b.length
    val sel = b.substring(s, e).ifEmpty { "text" }
    val nb = b.substring(0, s) + sym + sel + sym + b.substring(e)
    return TextFieldValue(nb, TextRange(s + sym.length, s + sym.length + sel.length))
}

/** Turns what was written in the note fields into a saved note. */
fun buildNote(space: Int, title: String, body: String, pinned: Boolean): Note {
    val lines = parseBlocks(body).map { b ->
        when (b.kind) {
            BlockKind.Todo -> NoteLine(LineKind.Todo, b.text, b.done)
            BlockKind.Bullet -> NoteLine(LineKind.Bullet, b.text)
            else -> NoteLine(LineKind.Paragraph, b.text.replace("**", "").replace("_", ""))
        }
    }
    val t = title.trim().ifEmpty { lines.firstOrNull()?.text ?: "Untitled note" }
    return Note(0, space, t, lines, pinned)
}
