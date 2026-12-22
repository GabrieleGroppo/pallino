package me.pallino.logic.notes

/*
 * The callouts of a note where they are written ("> [!TIP] Title" and the "> " lines under it), for the editor: their
 * boxes, and what Enter, Backspace and Delete do in one, as on the web (live.ts). How a kind looks is in
 * ui/notes/CalloutBlock.kt.
 */

/**
 * A callout, from line [from] (its head) to line [to] of the note: its [kind] ("TIP"), its [title] as written, how it
 * [fold]s, and where its title starts in the head's line ([titleAt], after "> [!TIP]- ").
 */
data class CalloutBox(val from: Int, val to: Int, val kind: String, val title: String, val fold: Char?, val titleAt: Int) {
    val callout: Callout get() = Callout(kind, title, fold)
}

private val HEAD = Regex("""^( {0,3}>[ \t]?)(\[!([\p{L}][\p{L}\p{N}_-]*)]([+-]?)[ \t]*)(.*)$""")
private val QUOTE_START = Regex("^ {0,3}>")
private val QUOTE_MARK = Regex("^ {0,3}>[ \\t]?")

/** How long the ">" that starts [line] is, with the space after it; 0 without one. */
fun quoteMark(line: String): Int = QUOTE_MARK.find(line)?.value?.length ?: 0

/** The callouts of [lines], in order; the lines of code and formulas ([fenced]) hold none. */
fun calloutsIn(lines: List<String>, fenced: Set<Int>): List<CalloutBox> {
    val out = ArrayList<CalloutBox>()
    var open: CalloutBox? = null
    fun close() {
        open?.let { out += it }
        open = null
    }
    lines.forEachIndexed { n, t ->
        if ('>' !in t || n in fenced) return@forEachIndexed close()
        val m = if ("[!" in t && t.length < 2000) HEAD.matchEntire(t) else null
        when {
            m != null -> {
                close()
                open = CalloutBox(
                    n, n, m.groupValues[3].uppercase(), m.groupValues[5].trim(), m.groupValues[4].firstOrNull(),
                    m.groupValues[1].length + m.groupValues[2].length,
                )
            }
            open != null && QUOTE_START.containsMatchIn(t) -> open = open!!.copy(to = n)
            else -> close()
        }
    }
    close()
    return out
}

/** The callout line [n] of [lines] is in, or null: only the lines around it are read, and the fences above. */
fun calloutAt(lines: List<String>, n: Int): CalloutBox? {
    if (n !in lines.indices || !QUOTE_START.containsMatchIn(lines[n])) return null
    var from = n
    while (from >= 0 && QUOTE_START.containsMatchIn(lines[from]) && !HEAD.matches(lines[from])) from--
    if (from < 0 || !HEAD.matches(lines[from])) return null
    if (n in fencesIn(lines, openEnded = true).flatMapTo(HashSet()) { it.open..it.close }) return null
    var to = from
    while (to + 1 < lines.size && QUOTE_START.containsMatchIn(lines[to + 1]) && !HEAD.matches(lines[to + 1])) to++
    return calloutsIn(lines.subList(from, to + 1), emptySet()).first().copy(from = from, to = to)
}

/** A key that means something of its own in a callout. */
enum class CalloutKey { Enter, Backspace, Delete }

private val ITEM_START = Regex("""^(\s*[-+*]|\s*\d+[.)])\s""")

/**
 * What [key] does with the cursor (or, for Enter, the words selected) at [from]..[to] of [text], in a callout: Enter goes
 * on with a "> " line and leaves the box from a last empty one; Backspace at the start of a line joins it with the one
 * above, its ">" with it, and Delete at the end the one below. The change, the cursor after what it puts in; null when
 * the key does what it does elsewhere.
 */
fun calloutKey(text: String, from: Int, to: Int, key: CalloutKey): TextChange? {
    if (from != to && key != CalloutKey.Enter) return null
    val lines = text.split('\n')
    val n = LiveMarkdown.lineOf(text, from)
    val c = calloutAt(lines, n) ?: return null
    if (from != to && LiveMarkdown.lineOf(text, to) > c.to) return null
    val line = lines[n]
    val lineFrom = if (from == 0) 0 else text.lastIndexOf('\n', from - 1) + 1
    val lineTo = lineFrom + line.length
    val head = c.from == n
    val start = lineFrom + if (head) c.titleAt else quoteMark(line)
    if (from < start) return null
    val last = c.to == n
    val blank = line.trim() == ">"
    return when (key) {
        CalloutKey.Enter -> when {
            // a list in the callout goes on as lists do
            from == to && !head && ITEM_START.containsMatchIn(line.substring(start - lineFrom)) -> null
            last && blank -> TextChange(lineFrom, lineTo, "")
            else -> TextChange(from, to, "\n> ")
        }
        CalloutKey.Delete -> when {
            last || from != lineTo -> null
            // the head's line stays its own
            head -> TextChange(from, from, "")
            else -> TextChange(from, lineTo + 1 + quoteMark(lines[n + 1]), "")
        }
        CalloutKey.Backspace -> when {
            from != start -> null
            head -> if (lineTo == start && last) TextChange(lineFrom, start, "") else null
            blank && last -> TextChange(lineFrom, lineTo, "")
            // a line under the head, taken up to it: only the cursor goes there
            n == c.from + 1 -> TextChange(lineFrom - 1, lineFrom - 1, "")
            else -> TextChange(lineFrom - 1, start, "")
        }
    }
}

private val LINE_WITHOUT_MARK = Regex("""\n(?! {0,3}>)""")

/** [pasted] with a "> " on each of its lines, when it goes at [from]..[to] of [text] in one callout: it stays in the box. */
fun pastedInCallout(text: String, from: Int, to: Int, pasted: String): String {
    if ('\n' !in pasted) return pasted
    val lines = text.split('\n')
    val n = LiveMarkdown.lineOf(text, from)
    val c = calloutAt(lines, n) ?: return pasted
    if (LiveMarkdown.lineOf(text, to) > c.to) return pasted
    val lineFrom = if (from == 0) 0 else text.lastIndexOf('\n', from - 1) + 1
    if (from - lineFrom < (if (c.from == n) c.titleAt else quoteMark(lines[n]))) return pasted
    return pasted.replace(LINE_WITHOUT_MARK, "\n> ")
}
