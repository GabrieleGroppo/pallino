package me.pallino.logic.notes

import kotlin.math.max
import kotlin.math.min

/*
 * Two texts that started from the same one, joined: what was written here and what came meanwhile from elsewhere (the
 * account, a widget, another tab), as Git joins two branches. Line by line first; on the lines both
 * changed, word by word; where both changed the same words, both texts stay, one after the other: nothing written is
 * ever lost. Pure.
 */

/** [from]..[to] (not included) of the old pieces replaced by [insert]. */
internal class Hunk(val from: Int, val to: Int, val insert: List<String>)

/** Beyond this many differences a part is taken as changed whole: the work grows with their square. */
private const val MOST_CHANGES = 1500

/** What turns [a] into [b], in order (Myers' algorithm on what is between their common start and end). */
internal fun hunks(a: List<String>, b: List<String>): List<Hunk> {
    var start = 0
    while (start < a.size && start < b.size && a[start] == b[start]) start++
    var endA = a.size
    var endB = b.size
    while (endA > start && endB > start && a[endA - 1] == b[endB - 1]) {
        endA--
        endB--
    }
    if (start == endA && start == endB) return emptyList()
    val whole = listOf(Hunk(start, endA, b.subList(start, endB)))
    val n = endA - start
    val m = endB - start
    if (n == 0 || m == 0) return whole

    // the furthest place reached on each diagonal, for each number of differences
    val most = min(n + m, MOST_CHANGES)
    val reach = IntArray(2 * most + 3)
    val mid = most + 1
    val trace = ArrayList<IntArray>()
    var found = -1
    var d = 0
    while (d <= most && found < 0) {
        var k = -d
        while (k <= d) {
            var x = if (k == -d || (k != d && reach[mid + k - 1] < reach[mid + k + 1])) reach[mid + k + 1] else reach[mid + k - 1] + 1
            while (x < n && x - k < m && a[start + x] == b[start + x - k]) x++
            reach[mid + k] = x
            if (x >= n && x - k >= m) {
                found = d
                break
            }
            k += 2
        }
        trace += reach.copyOfRange(mid - d - 1, mid + d + 2)
        d++
    }
    if (found < 0) return whole

    // back from the end: each step is a piece taken out or put in; those that touch are one change
    class Step(var from: Int, val to: Int, val insert: ArrayDeque<String>)
    val out = ArrayDeque<Step>()
    var x = n
    var y = m
    for (step in found downTo 1) {
        val before = trace[step - 1]
        fun at(k: Int) = before[k + step]
        val k = x - y
        val down = k == -step || (k != step && at(k - 1) < at(k + 1))
        val px = if (down) at(k + 1) else at(k - 1)
        val py = px - if (down) k + 1 else k - 1
        val from = start + px
        val to = if (down) from else from + 1
        val next = out.firstOrNull()
        if (next != null && next.from == to) {
            next.from = from
            if (down) next.insert.addFirst(b[start + py])
        } else out.addFirst(Step(from, to, ArrayDeque<String>().apply { if (down) add(b[start + py]) }))
        x = px
        y = py
    }
    return out.map { Hunk(it.from, it.to, it.insert) }
}

/** What [side]'s changes make of the old pieces [from]..[to]. */
private fun rewritten(base: List<String>, side: List<Hunk>, from: Int, to: Int): List<String> = buildList {
    var at = from
    for (h in side) {
        addAll(base.subList(at, h.from))
        addAll(h.insert)
        at = h.to
    }
    addAll(base.subList(at, to))
}

/** What becomes of a part both changed: the old pieces, mine and theirs; null when it can't tell. */
private typealias Both = (base: List<String>, mine: List<String>, theirs: List<String>) -> List<String>?

/** The old text's pieces, as each side has them now; null when [both] can't tell for a part both changed. */
private fun join(base: List<String>, mine: List<String>, theirs: List<String>, both: Both): List<String>? {
    val m = hunks(base, mine)
    val t = hunks(base, theirs)
    val out = ArrayList<String>()
    var at = 0
    var i = 0
    var j = 0
    while (i < m.size || j < t.size) {
        // the next part changed, with every change of either side that is over it
        val from = min(m.getOrNull(i)?.from ?: Int.MAX_VALUE, t.getOrNull(j)?.from ?: Int.MAX_VALUE)
        var to = from
        val ours = ArrayList<Hunk>()
        val others = ArrayList<Hunk>()
        fun over(h: Hunk?, facing: List<Hunk>): Boolean = when {
            h == null -> false
            ours.isEmpty() && others.isEmpty() -> h.from == from
            // inside what is taken out or rewritten, or both putting something in at the same place
            else -> h.from < to || (h.from == to && h.from == h.to && facing.any { it.from == it.to && it.from == h.from })
        }
        var more = true
        while (more) {
            more = false
            if (over(m.getOrNull(i), others)) {
                to = max(to, m[i].to)
                ours += m[i++]
                more = true
            }
            if (over(t.getOrNull(j), ours)) {
                to = max(to, t[j].to)
                others += t[j++]
                more = true
            }
        }
        out += base.subList(at, from)
        at = to
        out += when {
            others.isEmpty() -> rewritten(base, ours, from, to)
            ours.isEmpty() -> rewritten(base, others, from, to)
            else -> both(base.subList(from, to), rewritten(base, ours, from, to), rewritten(base, others, from, to)) ?: return null
        }
    }
    out += base.subList(at, base.size)
    return out
}

/** Both the same; or one that goes on from the other (the same words, seen a moment earlier): the longer. */
private fun longer(mine: List<String>, theirs: List<String>, between: String): List<String>? {
    val m = mine.joinToString(between)
    val t = theirs.joinToString(between)
    return if (m.startsWith(t)) mine else if (t.startsWith(m)) theirs else null
}

private val WORD = Regex("""[\p{L}\p{N}\p{M}_]+|\s|[^\p{L}\p{N}\p{M}_\s]""")
private fun wordsOf(lines: List<String>): List<String> = WORD.findAll(lines.joinToString("\n")).map { it.value }.toList()
private fun blank(lines: List<String>) = lines.all { it.isBlank() }
private fun lengthOf(words: List<String>) = words.sumOf { it.trim().length }

/** Whether [words] are still those of [base], changed here and there, and not others written in their place. */
private fun stillThose(base: List<String>, words: List<String>): Boolean =
    hunks(base, words).sumOf { lengthOf(base.subList(it.from, it.to)) } * 2 <= lengthOf(base)

/** Lines both changed: word by word when they are still those lines; else, or on the same words, theirs and then mine. */
private fun bothLines(base: List<String>, mine: List<String>, theirs: List<String>): List<String> {
    // taken out by one and changed by the other, what is changed stays
    if (!blank(base) && blank(mine)) return theirs
    if (!blank(base) && blank(theirs)) return mine
    longer(mine, theirs, "\n")?.let { return it }
    val both = theirs + mine
    if (blank(base)) return both
    val b = wordsOf(base)
    val m = wordsOf(mine)
    val t = wordsOf(theirs)
    if (!stillThose(b, m) || !stillThose(b, t)) return both
    val words = join(b, m, t) { old, x, y -> longer(x, y, "") ?: (y + x).takeIf { old.isEmpty() } }
    return words?.joinToString("")?.split('\n') ?: both
}

/** The lines of [text]: the editor writes "\n" alone, whatever the text came with. */
private fun linesOf(text: String): List<String> =
    (if ('\r' in text) text.replace("\r\n", "\n").replace('\r', '\n') else text).split('\n')

/**
 * [mine] and [theirs], both written from [base], as one text with what each changed. Where both wrote in the same place
 * theirs comes first, then mine.
 */
fun mergeText(base: String, mine: String, theirs: String): String {
    if (mine == theirs || theirs == base) return mine
    if (mine == base) return theirs
    return join(linesOf(base), linesOf(mine), linesOf(theirs), ::bothLines)!!.joinToString("\n")
}

/** [from]..[to] of a text replaced by [insert]. */
data class TextChange(val from: Int, val to: Int, val insert: String)

/** What changes in [current] to make it [next], line by line: the text between two changes, and a cursor in it, stays. */
fun textChanges(current: String, next: String): List<TextChange> {
    if (current == next) return emptyList()
    val a = current.split('\n')
    val out = ArrayList<TextChange>()
    var at = 0
    var line = 0
    for (h in hunks(a, next.split('\n'))) {
        while (line < h.from) at += a[line++].length + 1
        val from = at
        val old = a.subList(h.from, h.to)
        while (line < h.to) at += a[line++].length + 1
        val last = h.to == a.size
        val now = h.insert.joinToString("\n")
        // lines put in or taken out go with their line break: the one before them at the end of the text
        when {
            old.isEmpty() -> out += if (last) TextChange(current.length, current.length, "\n$now") else TextChange(from, from, "$now\n")
            h.insert.isEmpty() -> out += if (last) TextChange(max(0, from - 1), current.length, "") else TextChange(from, at, "")
            // as many lines as before: each on its own
            old.size == h.insert.size -> {
                var start = from
                old.forEachIndexed { i, l ->
                    if (l != h.insert[i]) out += within(start, l, h.insert[i])
                    start += l.length + 1
                }
            }
            else -> out += within(from, old.joinToString("\n"), now)
        }
    }
    return out
}

/** [now] in the place of [old], which is at [from]: only what differs in them. */
private fun within(from: Int, old: String, now: String): TextChange {
    val start = old.commonPrefixWith(now).length
    val end = old.substring(start).commonSuffixWith(now.substring(start)).length
    return TextChange(from + start, from + old.length - end, now.substring(start, now.length - end))
}

/** Where place [at] of a text is once [changes] are made to it: what is put in right there comes after it. */
fun placeAfter(changes: List<TextChange>, at: Int): Int {
    var moved = 0
    for (c in changes) {
        if (c.from >= at) break
        // in what is replaced: at the end of what takes its place
        if (c.to > at) return c.from + moved + c.insert.length
        moved += c.insert.length - (c.to - c.from)
    }
    return at + moved
}
