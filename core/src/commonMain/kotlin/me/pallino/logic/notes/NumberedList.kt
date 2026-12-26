package me.pallino.logic.notes

/*
 * The numbered lists of a note counting on: an item put in, taken out or moved, and the items next to it, at its level,
 * take their numbers again from the list's first. Only adjacent items: a blank line or a line less indented ends the
 * list. The lines are asked for one at a time, by their place: an editor has them without the whole text written out,
 * and this runs as one types.
 */

/** "1. ", "  12) ", "> 3. ": the line's [lead] (indent and quote marks), its [number], ending at [to], and its [delimiter]. */
class NumberedItem(val lead: String, val number: Int, val to: Int, val delimiter: Char) {
    /** Where the number starts in the line. */
    val from: Int get() = lead.length

    fun isOfTheListOf(other: NumberedItem) = delimiter == other.delimiter && lead == other.lead
}

/** The number at [from]..[to] of line [line] becomes [insert]. */
class NumberChange(val line: Int, val from: Int, val to: Int, val insert: String)

/** Where the indent and the quote marks at the start of [line] end. */
private fun leadEnd(line: String): Int {
    var i = 0
    while (i < line.length && (line[i] == ' ' || line[i] == '\t' || line[i] == '>')) i++
    return i
}

/** The numbered item [line] is: up to nine digits, "." or ")", then a space or the end; null when it isn't one. */
fun numberedItem(line: String): NumberedItem? {
    val from = leadEnd(line)
    var to = from
    var number = 0
    while (to < line.length && to - from < 9 && line[to] in '0'..'9') number = number * 10 + (line[to++] - '0')
    if (to == from || to == line.length) return null
    val delimiter = line[to]
    if (delimiter != '.' && delimiter != ')') return null
    if (to + 1 < line.length && line[to + 1] != ' ' && line[to + 1] != '\t' && line[to + 1] != '\r') return null
    return NumberedItem(line.substring(0, from), number, to, delimiter)
}

/** Whether [line], under an item with [lead], is still of it: more indented than it (its words, its own list). */
private fun insideItem(line: String, lead: String): Boolean {
    val own = leadEnd(line)
    return own > lead.length && line.startsWith(lead) && !line.isBlank() && line.trim() != ">"
}

/**
 * The items of the numbered list line [at] is an item of, in order: the adjacent ones at its level, with the lines of
 * each (more indented) between them. None when the line isn't a numbered item. [line] gives each of the [count] lines.
 */
fun numberedList(line: (Int) -> String, count: Int, at: Int): List<Int> {
    val item = numberedItem(line(at)) ?: return emptyList()
    val items = ArrayDeque<Int>()
    items += at
    /** Whether line [i] is still of the list; [found] is told when it is one of its items. */
    fun goesOn(i: Int, found: (Int) -> Unit): Boolean {
        val text = line(i)
        if (numberedItem(text)?.isOfTheListOf(item) != true) return insideItem(text, item.lead)
        found(i)
        return true
    }
    var i = at - 1
    while (i >= 0 && goesOn(i, items::addFirst)) i--
    i = at + 1
    while (i < count && goesOn(i, items::addLast)) i++
    return items
}

/** The numbers of [items] (from [numberedList]) that aren't [start], [start] + 1, … */
fun renumbered(line: (Int) -> String, items: List<Int>, start: Int): List<NumberChange> = buildList {
    items.forEachIndexed { k, i ->
        val text = line(i)
        val item = numberedItem(text) ?: return@forEachIndexed
        val number = (start + k).toString()
        if (text.substring(item.from, item.to) != number) add(NumberChange(i, item.from, item.to, number))
    }
}
