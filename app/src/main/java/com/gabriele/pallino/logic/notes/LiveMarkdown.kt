package com.gabriele.pallino.logic.notes

/**
 * A note's text as it looks while it is written, its Markdown rendered as it is typed: headings big, **bold** bold, a
 * link's words underlined, a to-do with its box. The text stays the one written; only the way it is drawn changes:
 * the marks that only say how words look ("**", "# ", a link's address) are out of sight, and some are drawn as what
 * they mean (a bullet's "•", a to-do's box, a quote's bar). On the revealed lines, where the cursor is, every mark is
 * there, faint, so that what is being written can be seen and changed.
 *
 * [shown] is the text that is drawn; [toShown] and [toWritten] take a place in one to the same place in the other.
 * [spans] and [lines] say, in places of the written text, how stretches and lines look: the UI turns them into styles
 * and drawings. What the editor can't draw (tables, formulas, pictures) stays as it is written.
 */
class LiveMarkdown private constructor(
    val text: String,
    val shown: String,
    val spans: List<Span>,
    val lines: List<Line>,
    private val swaps: List<Swap>,
) {
    enum class Look { Bold, Italic, Underline, Strike, Highlight, Code, Tag, Link, Quote, Done, Faint, Mark }

    /** From [start] to [end] (not included) the written text looks [look]. */
    data class Span(val start: Int, val end: Int, val look: Look)

    enum class Kind { H1, H2, H3, H4, Rule, Code, Fence, Table, Quote, Todo }

    /**
     * Line [index] of the written text, from [start] to [end] (without its "\n"), is a [kind]: for a quote [at] holds
     * where each of its ">" is, for a to-do where its box is drawn ("- [ ]"), [done] or not. A [revealed] line shows its
     * marks as they are written: no bar, no box, no line across.
     */
    data class Line(
        val index: Int, val start: Int, val end: Int, val kind: Kind, val revealed: Boolean,
        val at: List<Int> = emptyList(), val done: Boolean = false,
    )

    /** From [start] to [end] (not included) the written text is drawn as [with]: "" puts it out of sight. */
    private class Swap(val start: Int, val end: Int, val with: String)

    private val starts = IntArray(swaps.size) { swaps[it].start }
    private val shownStarts = IntArray(swaps.size)

    init {
        var delta = 0
        swaps.forEachIndexed { k, s ->
            shownStarts[k] = s.start + delta
            delta += s.with.length - (s.end - s.start)
        }
    }

    /**
     * Where place [written] of the text is drawn. Inside marks put out of sight it is where they would be; inside a
     * mark drawn as something else, before or after that.
     */
    fun toShown(written: Int): Int {
        val k = lastAtMost(starts, written)
        if (k < 0) return written
        val s = swaps[k]
        return if (written < s.end) shownStarts[k] + minOf(written - s.start, s.with.length)
        else shownStarts[k] + s.with.length + (written - s.end)
    }

    /**
     * The place of the written text that place [shown] of the drawing stands for. Where marks are out of sight it is
     * after them: a tap before a bold word writes in it, one after it writes after its closing "**".
     */
    fun toWritten(shown: Int): Int {
        val k = lastAtMost(shownStarts, shown)
        if (k < 0) return shown
        val s = swaps[k]
        val inside = shown - shownStarts[k]
        return when {
            inside == 0 && s.with.isNotEmpty() -> s.start
            inside < s.with.length -> s.start + minOf(inside, s.end - s.start)
            else -> s.end + (inside - s.with.length)
        }
    }

    companion object {
        /** [text] rendered, with the lines [revealed] (their numbers, from 0) as they are written. */
        fun of(text: String, revealed: IntRange? = null): LiveMarkdown = Reader(text, revealed).read()

        /** The number of the line that place [at] of [text] is on. */
        fun lineOf(text: String, at: Int): Int {
            var n = 0
            for (i in 0 until at.coerceAtMost(text.length)) if (text[i] == '\n') n++
            return n
        }

        /** The last index of the sorted [a] whose value is [x] or less, or -1. */
        private fun lastAtMost(a: IntArray, x: Int): Int {
            var lo = 0
            var hi = a.size - 1
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (a[mid] <= x) {
                    found = mid
                    lo = mid + 1
                } else hi = mid - 1
            }
            return found
        }
    }

    /** Reads [text] line by line, as the preview's blocks do (MarkdownBlocks), into how it looks. */
    private class Reader(val text: String, val revealed: IntRange?) {
        private val spans = ArrayList<Span>()
        private val lines = ArrayList<Line>()
        private val swaps = ArrayList<Swap>()
        private val md = MarkdownText.of(text)
        private val refs = md.references

        /** Whether the line being read is revealed. */
        private var open = false

        fun read(): LiveMarkdown {
            val ls = md.lines
            // code blocks, one being written too: their lines as they are, in a typewriter font; formulas as they are
            val fenced = arrayOfNulls<Kind>(ls.size)
            val math = HashSet<Int>()
            md.fences(openEnded = true).forEach { f ->
                if (f.math) {
                    for (i in f.open..minOf(f.close, ls.lastIndex)) math += i
                    return@forEach
                }
                for (i in f.open..minOf(f.close, ls.lastIndex)) {
                    fenced[i] = if (f.open != f.close && (i == f.open || i == f.close)) Kind.Fence else Kind.Code
                }
            }
            var start = 0
            ls.forEachIndexed { i, l ->
                open = revealed != null && i in revealed
                val kind = fenced[i]
                if (kind == null && i in math) {
                    // a formula's lines stay as they are written, like its inline ones
                } else if (kind != null) {
                    lines += Line(i, start, start + l.length, kind, open)
                    if (kind == Kind.Fence) style(start, start + l.length, Look.Mark)
                } else line(i, l, start)
                start += l.length + 1
            }
            // read in order, but a link's or a style's closing marks before what is inside them
            swaps.sortBy { it.start }
            val kept = ArrayList<Swap>(swaps.size)
            swaps.forEach { s -> if (kept.isEmpty() || s.start >= kept.last().end) kept += s }
            val shown = StringBuilder(text.length)
            var last = 0
            kept.forEach { s ->
                shown.append(text, last, s.start).append(s.with)
                last = s.end
            }
            shown.append(text, last, text.length)
            return LiveMarkdown(text, shown.toString(), spans, lines, kept)
        }

        private fun style(start: Int, end: Int, look: Look) {
            if (start < end) spans += Span(start, end, look)
        }

        /** Marks put out of sight, or faint on a revealed line. */
        private fun hide(start: Int, end: Int) {
            if (start >= end) return
            if (open) spans += Span(start, end, Look.Mark) else swaps += Swap(start, end, "")
        }

        /** Line [i], [l], which starts at [base] of the text. */
        private fun line(i: Int, l: String, base: Int) {
            if (l.isBlank()) return
            // what only says where a link goes, and comments, are faint
            if (isLinkDefinition(l)) return style(base, base + l.length, Look.Faint)
            if (ruleLineRe.matches(l)) {
                lines += Line(i, base, base + l.length, Kind.Rule, open)
                return hide(base, base + l.length)
            }
            if (l.trimStart().startsWith("|")) {
                lines += Line(i, base, base + l.length, Kind.Table, open)
                l.forEachIndexed { at, c -> if (c == '|') style(base + at, base + at + 1, Look.Mark) }
                return
            }
            quoteLineRe.matchEntire(l)?.let { m ->
                val marks = m.groups[1]!!.range
                val at = (marks.first..marks.last).filter { l[it] == '>' }.map { base + it }
                lines += Line(i, base, base + l.length, Kind.Quote, open, at = at)
                // each ">" leaves room for its bar
                at.forEach { if (open) style(it, it + 1, Look.Mark) else swaps += Swap(it, it + 1, " ") }
                val rest = m.groups[2]!!.range
                if (!rest.isEmpty()) {
                    style(base + rest.first, base + l.length, Look.Quote)
                    content(i, l.substring(rest.first), base + rest.first, base, l.length)
                }
                return
            }
            content(i, l, base, base, l.length)
        }

        /** What a line holds after its quote marks, if any: [s], at [at] of the text, in line [i] at [base], [length] long. */
        private fun content(i: Int, s: String, at: Int, base: Int, length: Int) {
            headingLineRe.matchEntire(s)?.let { m ->
                val depth = m.groupValues[1].length
                val kind = when (depth) { 1 -> Kind.H1; 2 -> Kind.H2; 3 -> Kind.H3; else -> Kind.H4 }
                lines += Line(i, base, base + length, kind, open)
                val words = m.groups[2]!!.range
                hide(at, at + words.first)
                if (words.isEmpty()) return
                // "## Title ##": the closing "#"s go too
                val w = m.groupValues[2]
                val end = headingEndRe.find(w)?.range?.first ?: w.length
                hide(at + words.first + end, at + words.first + w.length)
                return inline(w.substring(0, end), at + words.first)
            }
            todoLineRe.matchEntire(s)?.let { m ->
                val mark = indent(s, at)
                val done = m.groupValues[1].isNotBlank()
                lines += Line(i, base, base + length, Kind.Todo, open, at = listOf(at + mark), done = done)
                // "- [ ]": room for the box drawn over it
                if (open) style(at + mark, at + mark + 5, Look.Mark) else swaps += Swap(at + mark, at + mark + 5, " ")
                val words = m.groups[2]!!.range
                if (words.isEmpty()) return
                if (done) style(at + words.first, at + s.length, Look.Done)
                return inline(m.groupValues[2], at + words.first)
            }
            bulletLineRe.matchEntire(s)?.let { m ->
                val mark = indent(s, at)
                swaps += Swap(at + mark, at + mark + 1, "•")
                val words = m.groups[1]!!.range
                return if (words.isEmpty()) Unit else inline(m.groupValues[1], at + words.first)
            }
            numberedLineRe.matchEntire(s)?.let { m ->
                indent(s, at)
                val words = m.groups[3]!!.range
                return if (words.isEmpty()) Unit else inline(m.groupValues[3], at + words.first)
            }
            inline(s, at)
        }

        /**
         * The spaces before a list's item, at [at] of the text, a little wider so that the item under another one is
         * clearly in; how many there are.
         */
        private fun indent(s: String, at: Int): Int {
            var n = 0
            while (n < s.length && (s[n] == ' ' || s[n] == '\t')) {
                if (s[n] == ' ') swaps += Swap(at + n, at + n + 1, " ")
                n++
            }
            return n
        }

        /** The words of a line, [s], at [at] of the text: comments faint, and the rest's styles. */
        private fun inline(s: String, at: Int) {
            if ("<!--" !in s) return styles(s, at)
            var last = 0
            commentRe.findAll(s).forEach { c ->
                styles(s.substring(last, c.range.first), at + last)
                style(at + c.range.first, at + c.range.last + 1, Look.Faint)
                last = c.range.last + 1
            }
            styles(s.substring(last), at + last)
        }

        /** The inline Markdown of [s], at [at] of the text: styles inside styles and in a link's words. */
        private fun styles(s: String, at: Int) {
            inlinePieces(s, refs).forEach { p ->
                val a = at + p.range.first
                val b = at + p.range.last + 1
                val v = p.value
                when (p.kind) {
                    Inline.Escape -> hide(a, a + 1)
                    Inline.Code -> {
                        val ticks = if (v.startsWith("``")) 2 else 1
                        hide(a, a + ticks)
                        hide(b - ticks, b)
                        style(a + ticks, b - ticks, Look.Code)
                    }
                    // a formula stays as it is written, without styles: thousands of them in a note would cost
                    // seconds of layout at each key (a typewriter font on each one)
                    Inline.Math -> {}
                    Inline.Url, Inline.Reference -> style(a, b, Look.Link)
                    Inline.Link -> link(v, a, b)
                    Inline.Style -> if (p.marks == 0) style(a, b, Look.Tag) else {
                        val n = p.marks
                        hide(a, a + n)
                        hide(b - n, b)
                        looksOf(v, n).forEach { style(a + n, b - n, it) }
                        styles(v.substring(n, v.length - n), a + n)
                    }
                }
            }
        }

        /** A link, [v], from [a] to [b]: its words underlined, its brackets and address out of sight. */
        private fun link(v: String, a: Int, b: Int) {
            if (v.startsWith("<")) {
                hide(a, a + 1)
                hide(b - 1, b)
                return style(a + 1, b - 1, Look.Link)
            }
            // a picture can't be drawn here: it stays as it is written
            if (v.startsWith("!")) return style(a, b, Look.Faint)
            val words = linkRe.matchEntire(v)?.groups?.get(1)?.range
            if (words == null || words.isEmpty()) return style(a, b, Look.Link)
            hide(a, a + words.first)
            hide(a + words.last + 1, b)
            style(a + words.first, a + words.last + 1, Look.Link)
            styles(v.substring(words.first, words.last + 1), a + words.first)
        }

        /** What a style written with [n] marks, [v], makes of its words: as [inlineSegments] reads it. */
        private fun looksOf(v: String, n: Int): List<Look> = when {
            v.startsWith("*") -> listOfNotNull(Look.Bold.takeIf { n >= 2 }, Look.Italic.takeIf { n != 2 })
            v.startsWith("___") -> listOf(Look.Bold, Look.Underline)
            v.startsWith("__") -> listOf(Look.Bold)
            v.startsWith("~~") -> listOf(Look.Strike)
            v.startsWith("==") -> listOf(Look.Highlight)
            else -> listOf(Look.Underline)
        }
    }
}

private val commentRe = Regex("""<!--.*?(?:-->|$)""")
