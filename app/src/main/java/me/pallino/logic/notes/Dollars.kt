package me.pallino.logic.notes

/*
 * "$" while a formula is written: it closes itself, as on the web (dollars.ts). "$" puts "$|$", a second one "$$|$$", or
 * on a line of its own a formula's block; at the end of a formula it goes over the one that is there. Pure: a line and
 * the cursor go in.
 */

/** What "$" does: a pair around the cursor, a step over the one after it, or the line made a formula's block. */
enum class DollarTyped { Pair, Over, Block }

/** What is open at a place of a line. */
private sealed interface Open {
    data object None : Open
    data object Code : Open
    data object Escape : Open

    /** A formula with its [marks] (1 or 2) and where it starts. */
    data class Math(val marks: Int, val from: Int) : Open
}

private fun openAt(line: String, at: Int): Open {
    var math: Open.Math? = null
    var i = 0
    while (i < at) {
        val c = line[i]
        when {
            c == '\\' -> {
                if (i + 1 == at) return Open.Escape
                i += 2
            }
            c == '`' && math == null -> {
                val close = line.indexOf('`', i + 1)
                // also code being written, its "`" to come; one before a space is only a character
                if (close >= at || (close < 0 && line.getOrNull(i + 1)?.isWhitespace() != true)) return Open.Code
                i = if (close < 0) i + 1 else close + 1
            }
            c == '$' -> {
                val two = i + 1 < at && line[i + 1] == '$'
                val open = math
                when {
                    open == null -> {
                        math = Open.Math(if (two) 2 else 1, i)
                        i += if (two) 2 else 1
                    }
                    open.marks == 1 || two -> {
                        i += open.marks
                        math = null
                    }
                    else -> i++
                }
            }
            else -> i++
        }
    }
    return math ?: Open.None
}

/** What "$" typed at [at] of [line] does; null when it is only a "$". Not for the lines of code and formulas' blocks. */
fun dollarTyped(line: String, at: Int): DollarTyped? {
    val open = openAt(line, at)
    if (open == Open.Code || open == Open.Escape) return null
    val before = line.getOrNull(at - 1)
    val next = line.getOrNull(at)
    if (open is Open.Math) {
        if (next == '$') {
            val twice = open.marks == 1 && open.from == at - 1 && line.getOrNull(at + 1) != '$'
            return if (!twice) DollarTyped.Over else if (line.trim() == "$$") DollarTyped.Block else DollarTyped.Pair
        }
        // "costs $5 and $": a "$" after a space can't close, so it opens; any other closes what was opened by hand
        if (open.marks == 2 || before == null || !before.isWhitespace()) return null
    }
    // before a word it is put around it by hand; after one ("US$") it opens nothing
    if (next != null && (next == '$' || next == '\\' || isWord(next))) return null
    if (before != null && (before == '$' || isWord(before))) return null
    return DollarTyped.Pair
}

/** Whether the cursor is in a pair with nothing in it yet ("$|$"), that Backspace takes away whole. */
fun emptyDollars(line: String, at: Int): Boolean {
    if (line.getOrNull(at - 1) != '$' || line.getOrNull(at) != '$') return false
    val open = openAt(line, at)
    return open is Open.Math && open.from == at - open.marks && (open.marks == 1 || line.getOrNull(at + 1) == '$')
}

private val PRICE = Regex("""(?:^|[^$\\])\$\d+(?:[.,]\d+)*[.,;:!?)]*$""")

/**
 * Whether what is before the cursor is an amount ("$5"), the "$" put for it after the cursor: a space or a new line
 * there says it is no formula, and the "$" goes. One that was a formula after all ("$2 + 3$") is closed by hand.
 */
fun priceDollar(line: String, at: Int): Boolean =
    line.getOrNull(at) == '$' && line.getOrNull(at + 1) != '$' && PRICE.containsMatchIn(line.substring(0, at))
