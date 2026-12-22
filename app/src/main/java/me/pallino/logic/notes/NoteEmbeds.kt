package me.pallino.logic.notes

import me.pallino.logic.notes.LiveMarkdown.Embed
import me.pallino.logic.notes.LiveMarkdown.EmbedKind

/*
 * The parts of a note drawn whole while it is written (LiveMarkdown's embeds), changed in an editor of their own: what
 * the note's text becomes when one is written anew or taken away.
 */

/**
 * [text] with [embed] (read from it) holding [source] instead: a code block's or a formula's lines, a formula's LaTeX,
 * a table's lines. A code block or a diagram takes [info] as its language. A formula in a line stays on one: its line
 * breaks become spaces.
 */
fun Embed.rewritten(text: String, source: String, info: String = this.info): String {
    if (embed(text) != this) return text
    // a picture's words, on its line
    if (kind == EmbedKind.Picture) return text.replaceRange(innerStart, innerEnd, escapeCaption(source.replace('\n', ' ').trim()))
    val inner = when (kind) {
        EmbedKind.Formula -> source.replace('\n', ' ')
        else -> source.trimEnd('\n')
    }
    val withSource = when {
        kind == EmbedKind.Table -> text.replaceRange(start, end, inner)
        // a block that held nothing gets its lines before the closing fence, as lines of their own
        block && innerStart == innerEnd && innerStart > start -> text.replaceRange(innerStart, innerEnd, if (inner.isEmpty()) "" else inner + "\n")
        else -> text.replaceRange(innerStart, innerEnd, inner)
    }
    if ((kind != EmbedKind.Code && kind != EmbedKind.Diagram) || info == this.info) return withSource
    // the language, after the opening fence's marks
    val lineEnd = withSource.indexOf('\n', start).let { if (it < 0) withSource.length else it }
    val open = withSource.substring(start, lineEnd)
    val marks = Regex("""^[ \t]*(`{3,}|~{3,})""").find(open)?.value ?: return withSource
    return withSource.replaceRange(start, lineEnd, marks + info.trim())
}

/**
 * [text] without [embed] (read from it): a block with its line, a formula in a line alone. [text] as it is when the
 * embed isn't there any more.
 */
fun Embed.removed(text: String): String {
    if (embed(text) != this) return text
    if (!block) return text.removeRange(start, end)
    return when {
        end < text.length && text[end] == '\n' -> text.removeRange(start, end + 1)
        start > 0 && text[start - 1] == '\n' -> text.removeRange(start - 1, end)
        else -> text.removeRange(start, end)
    }
}

/** [this] as it is in [text] now, which may have changed since it was read: itself, or null. */
private fun Embed.embed(text: String): Embed? =
    takeIf { end <= text.length && text.substring(innerStart, innerEnd) == source }

/** The table [source] (a table's lines, as an embed holds them) reads as, or null. */
fun tableOf(source: String): MarkdownTable? = tableAt(source.split('\n'), 0)?.first

/**
 * The table written in Markdown, as GitHub reads it: its header, the line of dashes with how each column lines up, its
 * rows; a "|" in a cell written "\|", but in `code` or a $formula$, where it can stay; a line break a space.
 */
fun MarkdownTable.markdown(): String {
    val columns = maxOf(header.size, aligns.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    fun row(cells: List<String>) = (0 until columns).joinToString(" | ", "| ", " |") { cellMarkdown(cells.getOrElse(it) { "" }) }
    val dashes = (0 until columns).joinToString(" | ", "| ", " |") {
        when (aligns.getOrElse(it) { ColumnAlign.Start }) {
            ColumnAlign.Start -> "---"
            ColumnAlign.Center -> ":-:"
            ColumnAlign.End -> "--:"
        }
    }
    return (listOf(row(header), dashes) + rows.map(::row)).joinToString("\n")
}

/** A cell as a table's line holds it: [tableCells] reads it back as [cell]. */
private fun cellMarkdown(cell: String): String {
    val s = cell.replace('\n', ' ').trim()
    if ('|' !in s) return s
    val formulas = formulaRanges(s)
    val out = StringBuilder()
    var code = false
    s.forEachIndexed { i, c ->
        when {
            formulas.any { i in it } -> out.append(c)
            c == '`' -> { code = !code; out.append(c) }
            c == '|' && !code -> out.append("\\|")
            else -> out.append(c)
        }
    }
    return out.toString()
}

/**
 * Whether place [at] of [text] is in a code block or a formula on lines of its own, one being written too (its fence
 * not closed yet): where a keyboard shouldn't correct what is written. Reads the text only up to [at]'s line.
 */
fun inPlainBlock(text: String, at: Int): Boolean {
    val a = at.coerceIn(0, text.length)
    val lineEnd = text.indexOf('\n', a).let { if (it < 0) text.length else it }
    val before = text.substring(0, lineEnd)
    if ("```" !in before && "~~~" !in before && "$$" !in before) return false
    val lines = before.split('\n')
    val line = lines.lastIndex
    return fencesIn(lines, openEnded = true).any { line in it.open..it.close }
}

/**
 * Whether "$$" was just typed, [before] becoming [after] with the cursor at [cursor] after the second "$": a formula to
 * write in its editor. Its "$$" is from the place given to the cursor; it is a formula on lines of its own when nothing
 * else is on its line, else one in the line. Null when it is not: "$$$", "\$$", in `code`, or closing a formula or a
 * code block being written.
 */
fun formulaStarted(before: String, after: String, cursor: Int): Pair<Int, Boolean>? {
    if (after.length != before.length + 1 || cursor < 2 || cursor > after.length) return null
    if (!after.regionMatches(cursor - 2, "$$", 0, 2)) return null
    if (!after.regionMatches(0, before, 0, cursor - 1) || !after.regionMatches(cursor, before, cursor - 1, before.length - cursor + 1)) return null
    val at = cursor - 2
    if (at > 0 && (after[at - 1] == '$' || after[at - 1] == '\\')) return null
    if (cursor < after.length && after[cursor] == '$') return null
    val lineStart = after.lastIndexOf('\n', at - 1) + 1
    // in `code` of its line
    if (after.substring(lineStart, at).count { it == '`' } % 2 == 1) return null
    // its line in a block, a closed one or one being written, as it was before the second "$"
    if (inPlainBlock(before, at)) return null
    val lineEnd = after.indexOf('\n', cursor).let { if (it < 0) after.length else it }
    val alone = after.substring(lineStart, at).isBlank() && after.substring(cursor, lineEnd).isBlank()
    return at to alone
}

/** [latex] written as a formula of its own lines ([block]) or in a line, as a note holds it. */
fun formulaMarkdown(latex: String, block: Boolean): String =
    if (block) "$$\n" + latex.trim('\n') + "\n$$" else "$" + latex.replace('\n', ' ').trim() + "$"
