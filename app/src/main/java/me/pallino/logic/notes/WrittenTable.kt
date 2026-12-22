package me.pallino.logic.notes

/*
 * A table of a note while it is written in its cells: where the cursor goes with each key, and what the note's text
 * becomes, as on the web (tables.ts). The cursor is always a place of the text, in a cell's words, so Undo, the bar's
 * marks and the rules of typing find it there. Pure; the cells are drawn by ui/notes/TableCells.kt.
 */

/** The table of [text] from [start] to [end], its lines: row 0 is its header, the line of dashes is never counted. */
class WrittenTable(val text: String, val start: Int, val end: Int) {
    val source: String = text.substring(start, end)
    private val lines = source.split('\n')

    val aligns: List<ColumnAlign> = tableAt(lines, 0)?.first?.aligns ?: listOf(ColumnAlign.Start)
    val columns: Int get() = aligns.size
    val rows: Int = maxOf(1, lines.size - 1)

    private fun line(r: Int) = lines[lineOfRow(r)]

    /** The words of cell [c] of row [r], as they are written. */
    fun words(r: Int, c: Int): String = cellWords(line(r), c)

    /** Whether nothing is written in row [r]. */
    private fun empty(r: Int) = tableRow(line(r)).all { it.text.isEmpty() }

    /** The cell place [at] of the text is in; null when it isn't in the table, or is on its line of dashes. */
    fun cellAt(at: Int): TablePlace? = if (at in start..end) placeAt(source, at - start) else null

    /**
     * What [from]..[to] of the text selects, as a cell and a stretch of its words: null when it isn't all in one cell.
     */
    fun selected(from: Int, to: Int): Pair<TablePlace, Int>? {
        val a = cellAt(from) ?: return null
        val b = if (to == from) a else cellAt(to) ?: return null
        return if (a.r == b.r && a.c == b.c) a to b.at else null
    }

    /** Where character [at] of cell [c]'s words, of row [r], is in the text. */
    fun placeOf(r: Int, c: Int, at: Int): Int = start + placeInTable(source, TablePlace(r, c, at))

    /** The cursor after character [at] of cell [c] of row [r]; at the end of its words by default. */
    fun go(r: Int, c: Int, at: Int = Int.MAX_VALUE) = FormattedText(text, placeOf(r, c, at))

    /** All the words of cell [c] of row [r] selected, as Tab leaves them. */
    fun all(r: Int, c: Int) = FormattedText(text, placeOf(r, c, 0), placeOf(r, c, Int.MAX_VALUE))

    /** [words] written in cell [c] of row [r], with what is selected in them. */
    fun write(r: Int, c: Int, words: String, from: Int, to: Int = from): FormattedText {
        val old = line(r)
        val next = withCell(old, c, words, columns)
        val at = start + lines.take(lineOfRow(r)).sumOf { it.length + 1 }
        // the spaces typed around the words aren't in the text: the cursor in them is by the words
        val lead = words.length - words.trimStart().length
        fun place(i: Int) = at + placeInLine(next, c, maxOf(0, i - lead))
        return FormattedText(text.replaceRange(at, at + old.length, next), place(from), place(to))
    }

    /** [change] made, with the cursor in cell [c] of row [r] of the table then, at the end of its words. */
    fun change(change: TableChange, r: Int, c: Int): FormattedText {
        val next = changeTable(source, change)
        return WrittenTable(text.replaceRange(start, end, next), start, start + next.length).go(r, c)
    }

    /** The table gone, the cursor where it was. */
    fun remove() = FormattedText(text.removeRange(start, end), start)

    /** The cursor on the line over the table, or under it, one made where the note starts or ends with the table. */
    fun over(): FormattedText = if (start == 0) FormattedText("\n" + text, 0) else FormattedText(text, start - 1)
    fun under(): FormattedText = if (end == text.length) FormattedText(text + "\n", end + 1) else FormattedText(text, end + 1)

    /**
     * Enter in cell [c] of row [r]: the cell under it, or a new row under the last. An empty last row is left, as an
     * empty item ends its list: it goes, and writing goes on under the table.
     */
    fun enter(r: Int, c: Int): FormattedText {
        if (r < rows - 1) return go(r + 1, c)
        if (r == 0 || !empty(r)) return change(TableChange.AddRow(r + 1), r + 1, c)
        val next = lines.dropLast(1).joinToString("\n")
        return WrittenTable(text.replaceRange(start, end, next), start, start + next.length).under()
    }

    /** Tab ([back]: with Shift): the next cell, its words selected; from the last one, a new row. Null in the first. */
    fun tab(r: Int, c: Int, back: Boolean = false): FormattedText? {
        val n = r * columns + c + if (back) -1 else 1
        return when {
            n < 0 -> null
            n >= rows * columns -> change(TableChange.AddRow(rows), rows, 0)
            else -> all(n / columns, n % columns)
        }
    }

    /**
     * Backspace with nothing before it, at the start of cell [c] of row [r]: an empty row goes, and the table once
     * nothing is in it. Null when it does nothing.
     */
    fun backspace(r: Int, c: Int): FormattedText? = when {
        c > 0 -> null
        r == 0 && (0 until rows).all(::empty) -> remove()
        r > 0 && empty(r) -> change(TableChange.RemoveRow(r), r - 1, columns - 1)
        else -> null
    }

    /** The cursor in the cell before [r], [c], out of the table from the first; or in the one after, out from the last. */
    fun before(r: Int, c: Int): FormattedText? = when {
        c > 0 -> go(r, c - 1)
        r > 0 -> go(r - 1, columns - 1)
        else -> if (start > 0) over() else null
    }
    fun after(r: Int, c: Int): FormattedText? = when {
        c < columns - 1 -> go(r, c + 1, 0)
        r < rows - 1 -> go(r + 1, 0, 0)
        else -> if (end < text.length) under() else null
    }

    /** The cursor in the cell over [r], [c] by character [at] of its words, or under it; out of the table past its ends. */
    fun up(r: Int, c: Int, at: Int): FormattedText = if (r > 0) go(r - 1, c, at) else over()
    fun down(r: Int, c: Int, at: Int): FormattedText = if (r < rows - 1) go(r + 1, c, at) else under()

    /** Cells copied from a spreadsheet or another table written from [r], [c] on; null when [pasted] is only words. */
    fun paste(r: Int, c: Int, pasted: String): FormattedText? {
        val cells = pastedCells(pasted) ?: return null
        return change(TableChange.Fill(r, c, cells), r + cells.size - 1, c + cells.last().size - 1)
    }
}

/** The table the selection [from]..[to] of [text] is in, in one of its cells; null when it is anywhere else. */
fun tableWritten(text: String, from: Int, to: Int): WrittenTable? {
    val lineStart = text.lastIndexOf('\n', from - 1) + 1
    val lineEnd = text.indexOf('\n', from).let { if (it < 0) text.length else it }
    if ('|' !in text.substring(lineStart, lineEnd) || to < from) return null
    val lines = text.split('\n')
    val n = LiveMarkdown.lineOf(text, from)
    // up to the first line of those with a "|" together: the table may start under it
    var top = n
    while (top > 0 && '|' in lines[top - 1]) top--
    if (n in fencesIn(lines, openEnded = true).flatMapTo(HashSet()) { it.open..it.close }) return null
    while (top <= n) {
        val (_, last) = tableAt(lines, top) ?: run { top++; null } ?: continue
        if (n > last) {
            top = last + 1
            continue
        }
        val start = lines.take(top).sumOf { it.length + 1 }
        val end = start + lines.subList(top, last + 1).sumOf { it.length + 1 } - 1
        return WrittenTable(text, start, end).takeIf { it.selected(from, to) != null }
    }
    return null
}

/**
 * [command] of the bar or of "/" done where [from]..[to] is selected, in a table too: in a cell the marks go around its
 * words, a line stays a row of the table, and a block goes on a line under it.
 */
fun formatNote(text: String, from: Int, to: Int, command: FormatCommand): FormattedText {
    val table = tableWritten(text, minOf(from, to), maxOf(from, to)) ?: return formatText(text, from, to, command)
    return when (command) {
        is FormatCommand.Mark, FormatCommand.Link -> formatText(text, from, to, command)
        is FormatCommand.Line, is FormatCommand.Indent -> FormattedText(text, from, to)
        is FormatCommand.Block, is FormatCommand.Insert -> {
            // an empty line, then a line of its own for it
            formatText(text.replaceRange(table.end, table.end, "\n\n"), table.end + 2, table.end + 2, command)
        }
    }
}

/**
 * [command] chosen from the "/" at [slash] of [text], the cursor at [cursor]: "/" and what is after it go, and the line
 * becomes it; a line that is one already stays so.
 */
fun slashChosen(text: String, slash: Int, cursor: Int, command: FormatCommand): FormattedText {
    val cut = text.removeRange(slash, cursor)
    if (command is FormatCommand.Line && formatState(cut, slash, slash).line == command.kind) return FormattedText(cut, slash)
    return formatNote(cut, slash, slash, command)
}
