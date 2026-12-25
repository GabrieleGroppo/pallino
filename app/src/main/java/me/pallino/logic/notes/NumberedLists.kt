package me.pallino.logic.notes

/*
 * The numbered lists of a note counting on as one types: which lines are of a list, and their numbers, are the shared
 * core's (NumberedList.kt); here is when a text just changed asks for it.
 */

/**
 * [new], which [old] became by typing, with the numbered lists around the change counting on from their first item, and
 * where [cursor] goes. A number written on a list's first item is the one it starts from; the first item taken out, the
 * next counts from its number. Words typed in an item change nothing.
 */
fun renumbered(old: String, new: String, cursor: Int): TextEdit {
    val same = TextEdit(new, cursor)
    if (old == new) return same
    // the one change: from [start], up to [oldEnd] before and [newEnd] after
    val start = old.commonPrefixWith(new).length
    var tail = 0
    while (tail < minOf(old.length, new.length) - start && old[old.length - 1 - tail] == new[new.length - 1 - tail]) tail++
    val oldEnd = old.length - tail
    val newEnd = new.length - tail
    val lineStart = new.lastIndexOf('\n', start - 1) + 1
    val broken = '\n' in new.substring(start, newEnd) || '\n' in old.substring(start, oldEnd)
    if (!broken) {
        val line = new.substring(lineStart, new.indexOf('\n', lineStart).let { if (it < 0) new.length else it })
        val item = numberedItem(line) ?: return same
        if (start - lineStart > item.to + 1) return same
    }
    val lines = new.split('\n')
    val at = IntArray(lines.size)
    for (i in 1 until lines.size) at[i] = at[i - 1] + lines[i - 1].length + 1
    val first = LiveMarkdown.lineOf(new, start)
    val last = LiveMarkdown.lineOf(new, newEnd)

    /** The number the list whose first item is line [i] starts from. */
    fun startOf(i: Int): Int {
        val item = numberedItem(lines[i])!!
        val from = at[i] + item.from
        val to = at[i] + item.to
        val written = if (newEnd > start) newEnd > from && start < to else start > from && start <= to
        if (written) return item.number
        val before = when {
            at[i] < start -> at[i]
            at[i] < newEnd -> oldEnd
            else -> at[i] - newEnd + oldEnd
        }
        val oldLines = old.split('\n')
        return numberedList(oldLines::get, oldLines.size, LiveMarkdown.lineOf(old, before)).firstOrNull()?.let { numberedItem(oldLines[it])?.number } ?: item.number
    }

    val done = HashSet<Int>()
    val out = lines.toMutableList()
    var moved = cursor
    for (n in maxOf(0, first - 1)..minOf(lines.lastIndex, last + 1)) {
        if (n in done) continue
        val items = numberedList(lines::get, lines.size, n)
        if (items.isEmpty()) continue
        done += items
        if (items.first() in fencedLines(new, openEnded = true)) continue
        for (c in renumbered(lines::get, items, startOf(items.first()))) {
            out[c.line] = lines[c.line].replaceRange(c.from, c.to, c.insert)
            if (at[c.line] + c.to <= cursor) moved += c.insert.length - (c.to - c.from)
        }
    }
    return if (out == lines) same else TextEdit(out.joinToString("\n"), moved)
}
