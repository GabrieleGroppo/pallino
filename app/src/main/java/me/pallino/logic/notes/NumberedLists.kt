package me.pallino.logic.notes

/*
 * The numbered lists of a note counting on, as on the web (numberedLists.ts): an item put in or taken out, and the
 * items next to it, at its level, take their numbers again from the list's first. Only adjacent items: a blank line or
 * a line less indented ends the list.
 */

/** "1. ", "  12) ", "> 3. ": the line's prefix (indent and quote marks), its number and its delimiter. */
private val numberedItemRe = Regex("""^((?:[ \t]*>)*[ \t]*)(\d{1,9})([.)])(?=[ \t]|$)""")
private val leadRe = Regex("""^(?:[ \t]*>)*[ \t]*""")

private class NumberedItem(val lead: String, val number: Int, val digits: Int, val delimiter: String) {
    val from get() = lead.length
    val to get() = lead.length + digits
}

private fun numberedItem(line: String): NumberedItem? = numberedItemRe.find(line)?.let { m ->
    NumberedItem(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[2].length, m.groupValues[3])
}

/** Whether [line], under an item with [lead], is still of it: more indented than it (its words, its own list). */
private fun insideItem(line: String, lead: String): Boolean {
    if (line.isBlank() || line.trim() == ">") return false
    val own = leadRe.find(line)?.value.orEmpty()
    return own.length > lead.length && own.startsWith(lead)
}

/** The items of the numbered list that line [at] of [lines] is an item of, in order; none when it isn't one. */
private fun numberedList(lines: List<String>, at: Int): List<Int> {
    val item = numberedItem(lines[at]) ?: return emptyList()
    fun same(i: Int) = numberedItem(lines[i])?.let { it.lead == item.lead && it.delimiter == item.delimiter } == true
    var start = at
    var i = at - 1
    while (i >= 0 && (same(i) || insideItem(lines[i], item.lead))) {
        if (same(i)) start = i
        i--
    }
    val items = mutableListOf<Int>()
    i = start
    while (i < lines.size && (same(i) || insideItem(lines[i], item.lead))) {
        if (same(i)) items += i
        i++
    }
    return items
}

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
        return numberedList(oldLines, LiveMarkdown.lineOf(old, before)).firstOrNull()?.let { numberedItem(oldLines[it])?.number } ?: item.number
    }

    val done = HashSet<Int>()
    val out = lines.toMutableList()
    var moved = cursor
    for (n in maxOf(0, first - 1)..minOf(lines.lastIndex, last + 1)) {
        if (n in done) continue
        val items = numberedList(lines, n)
        if (items.isEmpty()) continue
        done += items
        if (items.first() in fencedLines(new, openEnded = true)) continue
        val from = startOf(items.first())
        items.forEachIndexed { k, i ->
            val item = numberedItem(lines[i])!!
            val number = (from + k).toString()
            if (lines[i].substring(item.from, item.to) == number) return@forEachIndexed
            out[i] = lines[i].replaceRange(item.from, item.to, number)
            if (at[i] + item.to <= cursor) moved += number.length - item.digits
        }
    }
    return if (out == lines) same else TextEdit(out.joinToString("\n"), moved)
}
