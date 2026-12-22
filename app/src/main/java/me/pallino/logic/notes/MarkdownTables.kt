package me.pallino.logic.notes

/** How a table's column lines up: ":--" (or "---") to the start, ":-:" centred, "--:" to the end. */
enum class ColumnAlign { Start, Center, End }

/** A table as GitHub writes it: its [header] cells, how each column lines up, and the cells of its [rows]. */
data class MarkdownTable(val header: List<String>, val aligns: List<ColumnAlign>, val rows: List<List<String>>)

/** The line under a table's header: "| --- | :-: |", one dash or more a column, a "|" at least. */
private val delimiterRe = Regex("""^[ \t]*\|?(?:[ \t]*:?-+:?[ \t]*\|)*[ \t]*:?-+:?[ \t]*\|?[ \t]*$""")

/** A cell of a table's row: [start]..[end] of its line between the "|"s, its words [from]..[to] there, read as [text]. */
data class TableCell(val start: Int, val end: Int, val from: Int, val to: Int, val text: String)

/**
 * A row's cells: what is between the "|" (the ones at the ends are optional). "\|" is a "|" in a cell, and so is a
 * "|" in `code` or in a $formula$, where the "\|" stays as it is: it is LaTeX. "\`" is a "`" that opens no code.
 */
fun tableRow(line: String): List<TableCell> {
    var a = line.length - line.trimStart().length
    var b = maxOf(a, line.trimEnd().length)
    if (a < b && line[a] == '|') a++
    if (b > a && line[b - 1] == '|' && !(b - 1 > a && line[b - 2] == '\\')) b--
    val cells = mutableListOf<TableCell>()
    val text = StringBuilder()
    // in the order they are in the line: one step through them, not a search at each character
    val formulas = formulaRanges(line.substring(a, b))
    var f = 0
    var start = a
    var code = false
    fun close(end: Int) {
        val within = line.substring(start, end)
        val words = within.trim()
        val from = if (words.isEmpty()) minOf(start + 1, end) else start + within.indexOf(words)
        cells += TableCell(start, end, from, from + words.length, text.toString().trim())
        text.clear()
    }
    var i = a
    while (i < b) {
        val c = line[i]
        while (f < formulas.size && formulas[f].last < i - a) f++
        when {
            f < formulas.size && i - a in formulas[f] -> text.append(c)
            c == '\\' && i + 1 < b && line[i + 1] == '|' -> { text.append('|'); i++ }
            c == '\\' && !code && i + 1 < b && line[i + 1] == '`' -> { text.append("\\`"); i++ }
            c == '`' -> { code = !code; text.append(c) }
            c == '|' && !code -> { close(i); start = i + 1 }
            else -> text.append(c)
        }
        i++
    }
    close(b)
    return cells
}

/** What the cells of row [line] read as. */
internal fun tableCells(line: String): List<String> = tableRow(line).map { it.text }

/** Whether [line] can be a table's row: it has a "|". */
private fun rowLike(line: String) = '|' in line && line.isNotBlank()

/**
 * The table starting at [start] of [lines], with the index of its last line, or null: a header with a "|", the line
 * of dashes under it with as many columns, then the rows that have a "|", up to an empty line or one without.
 */
internal fun tableAt(lines: List<String>, start: Int): Pair<MarkdownTable, Int>? {
    // the line of dashes has a "|" too: "---" alone is a rule
    if (start + 1 >= lines.size || !rowLike(lines[start]) || '|' !in lines[start + 1] || !delimiterRe.matches(lines[start + 1])) return null
    val header = tableCells(lines[start])
    val aligns = tableCells(lines[start + 1]).map {
        val left = it.startsWith(":")
        val right = it.endsWith(":")
        when {
            left && right -> ColumnAlign.Center
            right -> ColumnAlign.End
            else -> ColumnAlign.Start
        }
    }
    if (aligns.size != header.size) return null
    var end = start + 1
    val rows = mutableListOf<List<String>>()
    while (end + 1 < lines.size && rowLike(lines[end + 1])) {
        end++
        // as many cells as the header has: the missing ones empty, the extra ones left out
        val cells = tableCells(lines[end])
        rows += List(header.size) { cells.getOrElse(it) { "" } }
    }
    return MarkdownTable(header, aligns, rows) to end
}
