package me.pallino.logic.notes

/*
 * A table written in its cells (ui/notes/TableCells.kt), its text staying Markdown, as the web's is (tableEdit.ts): what
 * a cell's words are in its row's line, and what becomes of the table's lines as rows and columns come, go and move.
 * Pure. Only the lines that change are written again, so a table laid out by hand keeps its spaces. Whatever is written
 * in a cell, the row reads back with the same cells: a "`" or a "$" left alone would take the "|" after it, and gets a
 * "\" then.
 */

private val LINE_BREAK = Regex("""\s*\r?\n\s*""")
private val TICK_OR_DOLLAR = Regex("[`$]")
private val KEPT_APART = Regex("""\\([`$])""")
private val MAYBE_KEPT_APART = Regex("""\\?([`$])""")

/** [words] as a cell has them: one line, without spaces around. */
private fun oneLine(words: String): String = words.replace(LINE_BREAK, " ").trim()

/** A cell's words as a table's line holds them: a "|" written "\|", but in `code` or a $formula$, where it can stay. */
private fun cellMarkdown(cell: String): String {
    val s = oneLine(cell)
    if ('|' !in s) return s
    val formulas = formulaRanges(s)
    return buildString {
        var code = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                formulas.any { i in it } -> append(c)
                c == '\\' && !code && s.getOrNull(i + 1) == '`' -> { append("\\`"); i++ }
                c == '`' -> { code = !code; append(c) }
                c == '|' && !code -> append("\\|")
                else -> append(c)
            }
            i++
        }
    }
}

/** [text] with a "\" before its last "`" when they are odd, and before each "$" of no formula: they open nothing. */
private fun alone(text: String): String {
    val ticks = text.indices.filter { text[it] == '`' && text.getOrNull(it - 1) != '\\' }
    val odd = if (ticks.size % 2 == 1) ticks.last() else -1
    val formulas = formulaRanges(text)
    return buildString {
        text.forEachIndexed { i, c ->
            val opens = when (c) {
                '`' -> i == odd
                '$' -> text.getOrNull(i - 1) != '\\' && formulas.none { i in it }
                else -> false
            }
            if (opens) append('\\')
            append(c)
        }
    }
}

/** Every "`" and "$" of [text] with its "\": what is left when nothing else keeps the row's cells apart. */
private fun escaped(text: String): String = MAYBE_KEPT_APART.replace(text) { "\\" + it.groupValues[1] }

private fun reads(line: String, cells: List<String>): Boolean = tableCells(line) == cells

/** A row of [cells]. */
private fun rowMarkdown(cells: List<String>): String {
    fun line(texts: List<String>) = texts.joinToString(" | ", "| ", " |") { cellMarkdown(it) }
    val asWritten = cells.map(::oneLine)
    line(asWritten).let { if (reads(it, asWritten)) return it }
    val closed = asWritten.map(::alone)
    line(closed).let { if (reads(it, closed)) return it }
    return line(cells.map(::escaped))
}

/** Row [line] of a table of [columns] with [words] in its cell [c]: the rest of it stays as it is written. */
fun withCell(line: String, c: Int, words: String, columns: Int): String {
    val cells = tableRow(line)
    val text = oneLine(words)
    val texts = cells.map { it.text }
    // a row with its "|" at both ends, and this cell in it: its words alone change
    if (c < cells.size && line.trimStart().startsWith('|') && line.trim().length > 1 && line.getOrNull(cells.last().end) == '|') {
        val cell = cells[c]
        val before = line.substring(cell.start, cell.from).ifEmpty { " " }
        val after = line.substring(if (cell.from == cell.to) minOf(cell.from, cell.end) else cell.to, cell.end).ifEmpty { " " }
        for (way in listOf(text, alone(text))) {
            val next = line.substring(0, cell.start) + before + cellMarkdown(way) + after + line.substring(cell.end)
            if (reads(next, texts.mapIndexed { i, t -> if (i == c) way else t })) return next
        }
    }
    return rowMarkdown(List(maxOf(columns, cells.size)) { if (it == c) text else texts.getOrElse(it) { "" } })
}

/** The words of cell [c] of row [line], as they are written in it: without the "\" that only keep the cells apart. */
fun cellWords(line: String, c: Int): String {
    val text = tableRow(line).getOrNull(c)?.text ?: ""
    if (!KEPT_APART.containsMatchIn(text)) return text
    val words = KEPT_APART.replace(text) { it.groupValues[1] }
    return if (withCell(line, c, words, 0) == line) words else text
}

/** Where character [at] of cell [c]'s words ([cellWords]) is in its row's line. */
fun placeInLine(line: String, c: Int, at: Int): Int {
    val cell = tableRow(line).getOrNull(c) ?: return line.length
    return placeOf(line, cell, cellWords(line, c), at)
}

private fun placeOf(line: String, cell: TableCell, words: String, at: Int): Int {
    var i = cell.from
    for (k in 0 until minOf(at, words.length)) {
        while (i < cell.to && line[i] != words[k]) i++
        i++
    }
    return minOf(i, cell.to)
}

/** The cell, of the first [columns], that place [at] of a row's line is in, and which character of its words. */
fun placeInCell(line: String, at: Int, columns: Int): Pair<Int, Int> {
    val cells = tableRow(line)
    var c = 0
    while (c + 1 < minOf(cells.size, columns) && cells[c + 1].start <= at) c++
    val words = cellWords(line, c)
    var k = 0
    while (k < words.length && placeOf(line, cells[c], words, k + 1) <= at) k++
    return c to k
}

/** A place in a table: its row (0 the header), its column, and which character of the cell's words. */
data class TablePlace(val r: Int, val c: Int, val at: Int)

/** The line of a table's text row [r] is on: the header, the line of dashes, then the others. */
fun lineOfRow(r: Int): Int = if (r == 0) 0 else r + 1

/** Where [p] is in a table's lines ([source]). */
fun placeInTable(source: String, p: TablePlace): Int {
    val lines = source.split('\n')
    val n = minOf(lineOfRow(p.r), lines.lastIndex)
    return (0 until n).sumOf { lines[it].length + 1 } + placeInLine(lines[n], p.c, p.at)
}

/** The place [offset] of a table's lines is; null on the line of dashes. */
fun placeAt(source: String, offset: Int): TablePlace? {
    val lines = source.split('\n')
    var n = 0
    var at = offset
    while (n < lines.lastIndex && at > lines[n].length) at -= lines[n++].length + 1
    if (n == 1) return null
    val (c, k) = placeInCell(lines[n], at, tableRow(lines.getOrElse(1) { "" }).size)
    return TablePlace(if (n == 0) 0 else n - 1, c, k)
}

// ---- rows and columns ----

/** What is done to a table's rows and columns. Row 0 is the header; the line of dashes under it is never counted. */
sealed interface TableChange {
    data class AddRow(val at: Int) : TableChange
    data class RemoveRow(val at: Int) : TableChange
    data class MoveRow(val at: Int, val to: Int) : TableChange
    data class AddColumn(val at: Int) : TableChange
    data class RemoveColumn(val at: Int) : TableChange
    data class MoveColumn(val at: Int, val to: Int) : TableChange
    data class Align(val at: Int, val align: ColumnAlign) : TableChange

    /** [cells] written from row [at], column [column], with the rows and columns they need. */
    data class Fill(val at: Int, val column: Int, val cells: List<List<String>>) : TableChange
}

private fun dashes(align: ColumnAlign) = when (align) {
    ColumnAlign.Start -> "---"
    ColumnAlign.Center -> ":-:"
    ColumnAlign.End -> "--:"
}

private fun <T> List<T>.plusAt(at: Int, x: T): List<T> = toMutableList().apply { add(at.coerceIn(0, size), x) }
private fun <T> List<T>.minusAt(at: Int): List<T> = filterIndexed { i, _ -> i != at }
private fun <T> List<T>.moved(at: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(at)) }

/** The table [source] (its lines) once [change] is made. The header alone, or the only column, doesn't go. */
fun changeTable(source: String, change: TableChange): String {
    val lines = source.split('\n')
    var rows = listOf(lines[0]) + lines.drop(2)
    val aligns = tableCells(lines[1])
    val columns = aligns.size
    var line = lines[1]

    /** A row's cells, [n] of them at least. */
    fun texts(l: String, n: Int): List<String> = tableCells(l).let { it + List(maxOf(0, n - it.size)) { "" } }
    fun withDashes(all: List<String>) = all.joinToString(" | ", "| ", " |")
    fun empty(n: Int) = rowMarkdown(List(n) { "" })
    when (change) {
        is TableChange.AddRow -> rows = rows.plusAt(change.at, empty(columns))
        is TableChange.RemoveRow -> if (rows.size > 1) rows = rows.minusAt(change.at)
        is TableChange.MoveRow -> rows = rows.moved(change.at, change.to)
        is TableChange.AddColumn -> {
            rows = rows.map { rowMarkdown(texts(it, columns).plusAt(change.at, "")) }
            line = withDashes(aligns.plusAt(change.at, dashes(ColumnAlign.Start)))
        }
        is TableChange.RemoveColumn -> if (columns > 1) {
            rows = rows.map { rowMarkdown(texts(it, columns).minusAt(change.at)) }
            line = withDashes(aligns.minusAt(change.at))
        }
        is TableChange.MoveColumn -> {
            rows = rows.map { rowMarkdown(texts(it, columns).moved(change.at, change.to)) }
            line = withDashes(aligns.moved(change.at, change.to))
        }
        is TableChange.Align -> line = withDashes(aligns.mapIndexed { i, a -> if (i == change.at) dashes(change.align) else a })
        is TableChange.Fill -> {
            val wide = maxOf(columns, change.column + change.cells.maxOf { it.size })
            rows = rows + List(maxOf(0, change.at + change.cells.size - rows.size)) { empty(wide) }
            rows = rows.mapIndexed { r, row ->
                val cells = change.cells.getOrNull(r - change.at)
                when {
                    cells != null -> rowMarkdown(texts(row, wide).mapIndexed { c, t -> cells.getOrElse(c - change.column) { t } })
                    wide > columns -> rowMarkdown(texts(row, wide))
                    else -> row
                }
            }
            if (wide > columns) line = withDashes(aligns + List(wide - columns) { dashes(ColumnAlign.Start) })
        }
    }
    // the header has as many cells as the line of dashes, or it is no table any more
    val named = tableRow(rows[0]).size
    val wide = tableRow(line).size
    val header = if (named != wide || !rows[0].trimStart().startsWith('|')) rowMarkdown(texts(rows[0], wide)) else rows[0]
    if (named > wide) line = withDashes(tableCells(line) + List(named - wide) { dashes(ColumnAlign.Start) })
    return (listOf(header, line) + rows.drop(1)).joinToString("\n")
}

private val QUOTED_CELL = Regex("""^"((?:[^"]|"")*+)"(?=[\t\n]|$)""")
private val DASHES_CELL = Regex("""^:?-+:?$""")

/**
 * What is copied from a spreadsheet or another table, as rows of cells: a tab between the cells, "…" around one with a
 * line break; or a Markdown table. Null for words, that go in one cell.
 */
fun pastedCells(text: String): List<List<String>>? {
    val t = text.replace("\r\n", "\n").replace('\r', '\n').trimEnd('\n')
    if ('\t' !in t) {
        val lines = t.trim().split('\n')
        if (lines.size < 2 || !lines.all { it.trimStart().startsWith('|') }) return null
        val rows = lines.map(::tableCells)
        return rows.filterIndexed { i, r -> i != 1 || !r.all(DASHES_CELL::matches) }
    }
    val rows = mutableListOf(mutableListOf<String>())
    var i = 0
    while (i <= t.length) {
        val quoted = if (t.getOrNull(i) == '"') QUOTED_CELL.find(t.substring(i, minOf(t.length, i + 20_000))) else null
        if (quoted != null) {
            rows.last() += quoted.groupValues[1].replace("\"\"", "\"")
            i += quoted.value.length
        } else {
            val end = t.indexOfAny(charArrayOf('\t', '\n'), i).let { if (it < 0) t.length else it }
            rows.last() += t.substring(i, end)
            i = end
        }
        if (i >= t.length) break
        if (t[i] == '\n') rows += mutableListOf<String>()
        i++
    }
    return rows
}
