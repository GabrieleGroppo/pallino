package me.pallino.ui.notes

import androidx.compose.runtime.Stable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.logic.notes.CalloutKey
import me.pallino.logic.notes.DollarTyped
import me.pallino.logic.notes.FormatBlock
import me.pallino.logic.notes.FormatCommand
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.TextChange
import me.pallino.logic.notes.WRAP_MARKS
import me.pallino.logic.notes.calloutAt
import me.pallino.logic.notes.calloutKey
import me.pallino.logic.notes.dollarTyped
import me.pallino.logic.notes.emptyDollars
import me.pallino.logic.notes.emptyItemStart
import me.pallino.logic.notes.fencedLines
import me.pallino.logic.notes.formatText
import me.pallino.logic.notes.isDoneLastLine
import me.pallino.logic.notes.numberedItem
import me.pallino.logic.notes.numberedList
import me.pallino.logic.notes.openedAbove
import me.pallino.logic.notes.pastedInCallout
import me.pallino.logic.notes.placeAfter
import me.pallino.logic.notes.priceDollar
import me.pallino.logic.notes.quoteMark
import me.pallino.logic.notes.renumbered
import me.pallino.logic.notes.wrapSelection

/*
 * What a note's text field does to what is typed or pasted in it, as the web's editor does (codemirror.ts): lists going
 * on at Enter and counting on, marks and links around the words selected, "$" closing itself, the keys of a callout,
 * plain line ends. It edits a TextFieldValue, so it lives with the editor; what the marks mean is in logic.
 */

/**
 * What a key made of the text; [step]: more than typing, one step of its own for Undo. [paired]: a pair of "$" was put,
 * the cursor between them.
 */
internal class Typed(val value: TextFieldValue, val step: Boolean = false, val paired: Boolean = false)

/** Lines longer than this are not read at each key. */
private const val LONG_LINE = 4_000

/** From [from] to [to] of the text before, [insert] was put, the cursor after it. */
private class Change(val from: Int, val to: Int, val insert: String)

/**
 * What a note's text field keeps of each change. It remembers the "$"s it put by itself, which go when a space says that
 * an amount was written ("$5"), and not the ones written by hand.
 */
@Stable
internal class NoteTyping {
    /** Where the "$"s put to close one are in [putIn], while the cursor is on their line. */
    private var put: List<Int> = emptyList()
    private var putIn = ""

    /**
     * What [old] becomes when the field says it is [new]: by a key, the keyboard's words, a paste, or the cursor moved.
     * [live]: the Markdown is rendered as it is written, and a callout's ">" are kept out of the way.
     */
    fun typed(old: TextFieldValue, new: TextFieldValue, live: Boolean = true): Typed {
        if (new.text == old.text) {
            val moved = if (live) keptInCallout(old, new) else new
            // the cursor gone to another line, the "$"s left there are as written
            if (putIn == old.text) remember(moved, put)
            return Typed(moved)
        }
        val now = plainLineEnds(new)
        val mine = if (putIn == old.text) put else emptyList()
        val made = change(old, now, mine, live)
        val counted = countedOn(old, made.value)
        val moved = mine.mapNotNull { at -> placeOf(at, old.text, counted.text) }
        remember(counted, if (made.paired) moved + counted.selection.start else moved)
        return Typed(counted, made.step)
    }

    /** The "$"s [at] still there on the cursor's line of [now]. */
    private fun remember(now: TextFieldValue, at: List<Int>) {
        put = if (at.isEmpty()) emptyList() else {
            val (from, to) = lineAround(now.text, now.selection.end)
            at.filter { it in from until to && now.text[it] == '$' }
        }
        putIn = now.text
    }

    private fun change(old: TextFieldValue, new: TextFieldValue, mine: List<Int>, live: Boolean): Typed {
        wrapped(old, new)?.let { return Typed(it, step = true) }
        val linked = linkPasted(old, new)
        if (linked != new) return Typed(linked, step = true)
        val c = changeOf(old, new) ?: return Typed(new)
        if (c.from == c.to) when (c.insert) {
            "$" -> dollar(old, c.from)?.let { return it }
            // the "$" put for an amount goes with a space, or a new line, after it
            " " -> if (isPrice(old.text, c.from, mine)) return Typed(at(old.text.replaceRange(c.from, c.from + 1, " "), c.from + 1))
        }
        // Enter, by itself or with the word the keyboard was still writing
        if (c.insert.endsWith('\n') && c.insert.indexOf('\n') == c.insert.lastIndex) {
            val word = c.insert.dropLast(1)
            if (word.isEmpty() || (old.composition != null && c.from >= old.composition!!.min && c.to <= old.composition!!.max)) {
                val before = if (word.isEmpty() && c.from == c.to) old
                else if (word.isEmpty()) old.copy(selection = TextRange(c.from, c.to))
                else at(old.text.replaceRange(c.from, c.to, word), c.from + word.length)
                return entered(before, mine, live)
            }
        }
        val gone = c.to - c.from
        if (c.insert.isEmpty() && gone == 1 && old.selection.collapsed) {
            val back = old.selection.start == c.to
            deleted(old, if (back) CalloutKey.Backspace else CalloutKey.Delete, live)?.let { return it }
        }
        // several lines pasted in a callout stay in it
        if (live && c.insert.length > 1 && '\n' in c.insert) {
            val kept = pastedInCallout(old.text, c.from, c.to, c.insert)
            if (kept != c.insert) return Typed(at(old.text.replaceRange(c.from, c.to, kept), c.from + kept.length), step = true)
        }
        return Typed(new, step = c.insert.length > 1 && '\n' in c.insert)
    }

    /** A mark typed over the words selected in [old] put around them, line by line; they stay selected. */
    private fun wrapped(old: TextFieldValue, new: TextFieldValue): TextFieldValue? {
        if (old.selection.collapsed) return null
        val from = old.selection.min
        val to = old.selection.max
        if (new.text.length != old.text.length - (to - from) + 1 || new.selection != TextRange(from + 1)) return null
        val (open, close) = WRAP_MARKS[new.text.substring(from, from + 1)] ?: return null
        if (!new.text.regionMatches(0, old.text, 0, from) || !new.text.regionMatches(from + 1, old.text, to, old.text.length - to)) return null
        val w = wrapSelection(old.text, from, to, open, close) ?: return null
        return TextFieldValue(old.text.replaceRange(from, to, w.replacement), TextRange(from + w.start, from + w.end))
    }

    /** "$" typed at [at] of [old] closes itself, opens a formula's block, or goes over the one that is there. */
    private fun dollar(old: TextFieldValue, at: Int): Typed? {
        val text = old.text
        val (from, to) = lineAround(text, at)
        if (to - from > LONG_LINE) return null
        val does = dollarTyped(text.substring(from, to), at - from) ?: return null
        // in a block opened above; a "$$" of this line, being written, opens nothing yet
        if (("$$" in text || "```" in text || "~~~" in text) && openedAbove(text, LiveMarkdown.lineOf(text, at))) return null
        return when (does) {
            DollarTyped.Pair -> Typed(at(text.replaceRange(at, at, "$$"), at + 1), paired = true)
            DollarTyped.Over -> Typed(at(text, at + 1))
            DollarTyped.Block -> {
                val done = formatText(text.removeRange(from, to), from, from, FormatCommand.Block(FormatBlock.Formula))
                Typed(TextFieldValue(done.text, TextRange(done.start, done.end)), step = true)
            }
        }
    }

    /** Enter in [old]: over the words selected, or where the cursor is. */
    private fun entered(old: TextFieldValue, mine: List<Int>, live: Boolean): Typed {
        var was = old
        if (was.selection.collapsed && isPrice(was.text, was.selection.start, mine)) {
            val at = was.selection.start
            was = at(was.text.removeRange(at, at + 1), at)
        }
        val from = was.selection.min
        val to = was.selection.max
        if (from == to) emptyItemLeft(was.text, from)?.let { return Typed(it, step = true) }
        if (live) calloutKey(was.text, from, to, CalloutKey.Enter)?.let { return Typed(it.of(was.text), step = true) }
        val text = was.text.replaceRange(from, to, "\n")
        return Typed(continueLists(at(was.text.removeRange(from, to), from), at(text, from + 1)))
    }

    /** Backspace or Delete of one character of [old] that takes more, or less, than it: null for the others. */
    private fun deleted(old: TextFieldValue, key: CalloutKey, live: Boolean): Typed? {
        val text = old.text
        val at = old.selection.start
        if (key == CalloutKey.Backspace) {
            val (from, to) = lineAround(text, at)
            if (to - from <= LONG_LINE && emptyDollars(text.substring(from, to), at - from)) return Typed(at(text.removeRange(at - 1, at + 1), at - 1))
        }
        if (!live) return null
        return calloutKey(text, at, at, key)?.let { Typed(it.of(text), step = it.from != it.to) }
    }

    /**
     * The cursor, or the end of the selection, moved onto a callout's ">": after it, where its words are; back from there
     * it goes to the line above. On the callout's first line, its Markdown to change, it goes everywhere.
     */
    private fun keptInCallout(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        if (!new.selection.collapsed || new.selection == old.selection) return new
        val at = new.selection.start
        val (from, to) = lineAround(new.text, at)
        val start = from + quoteMark(new.text.substring(from, minOf(to, from + 8)))
        if (at >= start) return new
        val lines = new.text.split('\n')
        val n = LiveMarkdown.lineOf(new.text, at)
        val c = calloutAt(lines, n) ?: return new
        if (c.from == n) return new
        val back = old.selection == TextRange(start) && at == start - 1
        return new.copy(selection = TextRange(if (back) from - 1 else start))
    }

    /**
     * [now] with the numbered lists around what changed from [old] counting on from their first item: when a line came,
     * went or moved, or a number was written. Words typed in an item change nothing.
     */
    private fun countedOn(old: TextFieldValue, now: TextFieldValue): TextFieldValue {
        val a = old.text
        val b = now.text
        if (a == b) return now
        val c = between(a, b)
        val end = c.from + c.insert.length
        val (from, to) = lineAround(b, c.from)
        val lines = '\n' in c.insert || a.indexOf('\n', c.from).let { it in c.from until c.to }
        if (!lines) {
            val item = numberedItem(b.substring(from, minOf(to, from + LONG_LINE))) ?: return now
            if (c.from - from > item.to + 1) return now
        }
        val all = b.split('\n')
        val first = LiveMarkdown.lineOf(b, from)
        val last = first + c.insert.count { it == '\n' }
        val starts = IntArray(all.size)
        for (i in 1 until all.size) starts[i] = starts[i - 1] + all[i - 1].length + 1
        val done = HashSet<Int>()
        val changes = ArrayList<TextChange>()
        var fenced: Set<Int>? = null
        for (n in maxOf(0, first - 1)..minOf(all.lastIndex, last + 1)) {
            if (n in done) continue
            val items = numberedList(all, n) ?: continue
            done += items
            if (items.first() in (fenced ?: fencedLines(b, openEnded = true).also { fenced = it })) continue
            val start = listStart(a, all, starts, items.first(), c, end)
            renumbered(all, items, start).forEach { changes += TextChange(starts[it.line] + it.from, starts[it.line] + it.to, it.insert) }
        }
        if (changes.isEmpty()) return now
        changes.sortBy { it.from }
        val text = StringBuilder(b)
        changes.asReversed().forEach { text.replace(it.from, it.to, it.insert) }
        return TextFieldValue(text.toString(), TextRange(placeAfter(changes, now.selection.start), placeAfter(changes, now.selection.end)))
    }

    /**
     * The number a list starts from after [c], its first item on line [line] now: the one just written on it, or the one
     * it started from before (its first item taken out, the next one is first and counts from there).
     */
    private fun listStart(old: String, lines: List<String>, starts: IntArray, line: Int, c: TextChange, end: Int): Int {
        val item = numberedItem(lines[line])!!
        val from = starts[line] + item.from
        val to = starts[line] + item.to
        val written = if (end > c.from) end > from && c.from < to else c.from > from && c.from <= to
        if (written) return item.number
        // where that line was in the text before
        val at = starts[line].let { s -> if (s < c.from) s else if (s >= end) s - end + c.to else c.from }
        val before = old.split('\n')
        val n = LiveMarkdown.lineOf(old, at.coerceIn(0, old.length))
        val items = numberedList(before, n) ?: return item.number
        return numberedItem(before[items.first()])!!.number
    }
}

/** What a note's text field keeps of one change, with nothing known of the ones before. */
fun noteTextTyped(old: TextFieldValue, new: TextFieldValue): TextFieldValue = NoteTyping().typed(old, new).value

private fun at(text: String, cursor: Int) = TextFieldValue(text, TextRange(cursor))

/** [this] made to [text], the cursor after what it puts in. */
private fun TextChange.of(text: String) = at(text.replaceRange(from, to, insert), from + insert.length)

/** Where the line place [at] of [text] is on starts and ends. */
private fun lineAround(text: String, at: Int): Pair<Int, Int> {
    val from = if (at <= 0) 0 else text.lastIndexOf('\n', at - 1) + 1
    val to = text.indexOf('\n', at).let { if (it < 0) text.length else it }
    return from to to
}

/** What changed from [old] to [new], ending where the cursor is now: which "$" of two was typed is told by it. */
private fun changeOf(old: TextFieldValue, new: TextFieldValue): Change? {
    if (!new.selection.collapsed) return null
    val a = old.text
    val b = new.text
    val cursor = new.selection.start
    // Delete takes what is after the cursor, and leaves it where it is
    val after = b.length - cursor
    if (after > a.length || !a.regionMatches(a.length - after, b, cursor, after)) return null
    val end = a.length - after
    val most = minOf(end, cursor)
    var from = 0
    while (from < most && a[from] == b[from]) from++
    return Change(from, end, b.substring(from, cursor))
}

/** What differs between [a] and [b], from their common start to their common end. */
private fun between(a: String, b: String): TextChange {
    val start = a.commonPrefixWith(b).length
    val most = minOf(a.length, b.length) - start
    var end = 0
    while (end < most && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
    return TextChange(start, a.length - end, b.substring(start, b.length - end))
}

/** Where place [at] of [a] is in [b], which it became; null when it went. */
private fun placeOf(at: Int, a: String, b: String): Int? {
    val c = between(a, b)
    return if (at < c.from) at else if (at >= c.to) at + b.length - a.length else null
}

/** Whether the "$" at [at] of [text], one of [mine], closes an amount ("costs $5|$"): nobody wrote it. */
private fun isPrice(text: String, at: Int, mine: List<Int>): Boolean {
    if (at !in mine) return false
    val (from, to) = lineAround(text, at)
    return to - from <= LONG_LINE && priceDollar(text.substring(from, to), at - from)
}

/**
 * Enter on an item with no words yet, the cursor at [at] of [text]: its mark goes, on the same line, and the list ends.
 * The line that kept the ticked at the bottom goes with the only item it had. Null when it isn't one.
 */
private fun emptyItemLeft(text: String, at: Int): TextFieldValue? {
    val (from, to) = lineAround(text, at)
    if (to - from > LONG_LINE) return null
    val start = emptyItemStart(text.substring(from, to)) ?: return null
    if (LiveMarkdown.lineOf(text, from) in fencedLines(text, openEnded = true)) return null
    var out = from + start
    if (start == 0 && from > 0) {
        val (above, end) = lineAround(text, from - 1)
        if (isDoneLastLine(text.substring(above, end))) out = above
    }
    return at(text.removeRange(out, to), out)
}
