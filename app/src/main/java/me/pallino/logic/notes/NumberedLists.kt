package me.pallino.logic.notes

/*
 * The numbered lists of a note counting on, as on the web (numberedLists.ts): an item put in, taken out or moved, and
 * the items next to it, at its level, take their numbers again from the list's first. Only adjacent items: a blank line
 * or a line less indented ends the list.
 */

/** "1. ", "  12) ", "> 3. ": the line's prefix (indent and quote marks), its number and its delimiter. */
private val ITEM = Regex("""^((?:[ \t]*>)*[ \t]*)(\d{1,9})([.)])(?=[ \t]|$)""")
private val LEAD = Regex("""^(?:[ \t]*>)*[ \t]*""")

/** A numbered item's line: [lead], the indent and the quote marks before its number, the same for the items of one list. */
data class NumberedItem(val lead: String, val number: Int, val delim: Char, private val digits: Int) {
    /** Where the number is in the line. */
    val from: Int get() = lead.length
    val to: Int get() = lead.length + digits
}

fun numberedItem(line: String): NumberedItem? {
    val m = ITEM.find(line) ?: return null
    val digits = m.groupValues[2]
    return NumberedItem(m.groupValues[1], digits.toInt(), m.groupValues[3][0], digits.length)
}

/** What a line under an item can be and still be of it: more indented than the item (its words, its own list). */
private fun inside(line: String, lead: String): Boolean {
    if (line.isBlank() || line.trim() == ">") return false
    val own = LEAD.find(line)!!.value
    return own.length > lead.length && own.startsWith(lead)
}

/**
 * The items of the numbered list line [at] of [lines] is an item of, in order: the adjacent ones at its level, the lines
 * of each (more indented) between them. Null when the line is not a numbered item.
 */
fun numberedList(lines: List<String>, at: Int): List<Int>? {
    val first = numberedItem(lines[at]) ?: return null
    fun same(i: Int) = numberedItem(lines[i])?.let { it.lead == first.lead && it.delim == first.delim } == true
    var start = at
    for (i in at - 1 downTo 0) {
        if (same(i)) start = i else if (!inside(lines[i], first.lead)) break
    }
    val items = mutableListOf<Int>()
    for (i in start until lines.size) {
        if (same(i)) items += i else if (!inside(lines[i], first.lead)) break
    }
    return items
}

/** The number of line [line], [from]..[to] of it, that becomes [insert]. */
data class NumberChange(val line: Int, val from: Int, val to: Int, val insert: String)

/** The numbers of [items] (from [numberedList]) that aren't [start], [start] + 1, … */
fun renumbered(lines: List<String>, items: List<Int>, start: Int): List<NumberChange> = items.mapIndexedNotNull { k, i ->
    val item = numberedItem(lines[i])!!
    val want = (start + k).toString()
    NumberChange(i, item.from, item.to, want).takeIf { lines[i].substring(item.from, item.to) != want }
}
