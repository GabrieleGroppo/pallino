package com.gabriele.pallino.logic.notes

/** How a table's column lines up: ":--" (or "---") to the start, ":-:" centred, "--:" to the end. */
enum class ColumnAlign { Start, Center, End }

/** A table as GitHub writes it: its [header] cells, how each column lines up, and the cells of its [rows]. */
data class MarkdownTable(val header: List<String>, val aligns: List<ColumnAlign>, val rows: List<List<String>>)

/** The line under a table's header: "| --- | :-: |", one dash or more a column, a "|" at least. */
private val delimiterRe = Regex("""^[ \t]*\|?(?:[ \t]*:?-+:?[ \t]*\|)*[ \t]*:?-+:?[ \t]*\|?[ \t]*$""")

/**
 * A row's cells: what is between the "|" (the ones at the ends are optional). "\|" is a "|" in a cell, and so is a
 * "|" in `code` or in a $formula$, where the "\|" stays as it is: it is LaTeX.
 */
internal fun tableCells(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    // in the order they are in the line: one step through them, not a search at each character
    val formulas = formulaRanges(s)
    var f = 0
    var code = false
    var i = 0
    while (i < s.length) {
        val c = s[i]
        while (f < formulas.size && formulas[f].last < i) f++
        when {
            f < formulas.size && i in formulas[f] -> cell.append(c)
            c == '\\' && i + 1 < s.length && s[i + 1] == '|' -> { cell.append('|'); i++ }
            c == '`' -> { code = !code; cell.append(c) }
            c == '|' && !code -> { cells += cell.toString().trim(); cell.clear() }
            else -> cell.append(c)
        }
        i++
    }
    cells += cell.toString().trim()
    return cells
}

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
