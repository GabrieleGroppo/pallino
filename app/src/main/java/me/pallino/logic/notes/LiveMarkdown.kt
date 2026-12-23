package me.pallino.logic.notes

/**
 * A note's text as it looks while it is written, its Markdown rendered as it is typed: headings big, **bold** bold, a
 * link's words underlined, a to-do with its box. The text stays the one written; only the way it is drawn changes:
 * the marks that only say how words look ("**", "# ", a link's address) are out of sight, and some are drawn as what
 * they mean (a bullet's "•", a to-do's box, a quote's bar). On the revealed lines, where the cursor is, every mark is
 * there, faint, so that what is being written can be seen and changed.
 *
 * [shown] is the text that is drawn; [toShown] and [toWritten] take a place in one to the same place in the other.
 * [spans] and [lines] say, in places of the written text, how stretches and lines look: the UI turns them into styles
 * and drawings. [embeds] are the parts drawn whole (code, diagrams, formulas, tables, pictures, tasks), each on the room the UI keeps for
 * it ([of]'s room), and changed in an editor of their own; one the UI keeps no room for stays as it is written.
 */
class LiveMarkdown private constructor(
    val text: String,
    val shown: String,
    val spans: List<Span>,
    val lines: List<Line>,
    val embeds: List<Embed>,
    private val swaps: List<Swap>,
    /** Lines out of sight, with their line break: a list's [DONE_LAST], which its button says instead. */
    private val hidden: List<IntRange> = emptyList(),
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
        /** The kind of the callout a quote's line is of ("TIP"), and whether it is its first, with the title. */
        val callout: String? = null, val calloutTitle: Boolean = false,
    )

    enum class EmbedKind { Code, Diagram, Math, Table, Formula, Task, Picture }

    /**
     * A part of the text drawn whole: a code block, a diagram (a code block in "mermaid"), a formula on lines of its own
     * ([EmbedKind.Math]), a table, or a formula in a line. It is from [start] to [end] (not included) of the written text,
     * what it holds ([source]: the code, the LaTeX, the table's lines) from [innerStart] to [innerEnd]; [info] is a code
     * block's language. [drawn]: out of sight, on the room kept for it, which a place inside it can't be in. A task
     * ([TaskRef]) is its whole line: [info] its id, [source] the title the line keeps. A picture alone on its line is too: [info] its
     * path, [source] its caption as it is written, [width] how wide it is shown, in percent.
     */
    data class Embed(
        val kind: EmbedKind, val start: Int, val end: Int, val innerStart: Int, val innerEnd: Int, val source: String,
        val info: String = "", val drawn: Boolean = false, val width: Int = 100,
    ) {
        /** Whether it is a block, on lines of its own, and not a formula in a line. */
        val block: Boolean get() = kind != EmbedKind.Formula
    }

    /**
     * From [start] to [end] (not included) the written text is drawn as [with]: "" puts it out of sight. [whole]: a part
     * drawn whole, which a place inside goes before or after.
     */
    private class Swap(val start: Int, val end: Int, val with: String, val whole: Boolean = false)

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
        if (s.whole && written < s.end) return shownStarts[k] + if (written == s.start) 0 else s.with.length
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
            s.whole && inside < s.with.length -> s.end
            inside < s.with.length -> s.start + minOf(inside, s.end - s.start)
            else -> s.end + (inside - s.with.length)
        }
    }

    /** Where [embed] is drawn: the room kept for it, from its first place to its last (not included). */
    fun shownRange(embed: Embed): IntRange = toShown(embed.start) until toShown(embed.end)

    /**
     * What a key that took one character away, [before] becoming [after] with the cursor at [cursor], does to what is
     * drawn whole: a formula in a line goes all of it, and the line break around a block stays, as the block would
     * break. The text and the cursor then; null when it touched nothing drawn whole.
     */
    fun keptWhole(before: String, after: String, cursor: Int): Pair<String, Int>? {
        if (before == text && after.length > before.length) return typedByTask(before, after, cursor)
        if (before != text || before.length - after.length != 1 || cursor !in 0..after.length) return null
        // the character at [cursor] of [before] went, by Backspace or Delete
        if (!before.regionMatches(0, after, 0, cursor) || !before.regionMatches(cursor + 1, after, cursor, after.length - cursor)) return null
        // a line out of sight, or the line break before it: the two lines seen join, as if it weren't there, and it goes
        hidden.firstOrNull { cursor in it.first - 1..it.last }?.let { h ->
            return if (h.first == 0) before to h.last + 1 else before.removeRange(h.first - 1, h.last + 1) to h.first - 1
        }
        // a task's block goes whole, with its line, by Backspace right after it too (from the line under it): the task stays
        embeds.firstOrNull { it.drawn && it.kind == EmbedKind.Task && cursor in it.start..it.end }?.let { t ->
            return when {
                t.end < before.length -> before.removeRange(t.start, t.end + 1) to t.start
                t.start > 0 -> before.removeRange(t.start - 1, t.end) to t.start - 1
                else -> before.removeRange(t.start, t.end) to t.start
            }
        }
        val e = embeds.firstOrNull { e ->
            e.drawn && if (e.block) cursor in e.start - 1..e.end else cursor in e.start until e.end
        } ?: return null
        return if (e.block) before to (if (cursor == e.end) cursor + 1 else cursor)
        else before.removeRange(e.start, e.end) to e.start
    }

    /** The picture drawn whole that place [at], on its line or right by it, is at. */
    fun pictureBy(at: Int): Embed? = embeds.firstOrNull { it.drawn && it.kind == EmbedKind.Picture && at in it.start - 1..it.end + 1 }

    /**
     * Words typed right after a task's block (or a picture), or right before it, on its line: they would break its line, so they go
     * on a line of their own, under it or over it. A line break there is only a line break. The text and the cursor
     * then; null for anything else.
     */
    private fun typedByTask(before: String, after: String, cursor: Int): Pair<String, Int>? {
        val d = after.length - before.length
        val at = cursor - d
        if (at < 0 || cursor > after.length) return null
        if (!after.regionMatches(0, before, 0, at) || !after.regionMatches(cursor, before, at, before.length - at)) return null
        val typed = after.substring(at, cursor)
        val tasks = embeds.filter { it.drawn && (it.kind == EmbedKind.Task || it.kind == EmbedKind.Picture) }
        tasks.firstOrNull { it.end == at }?.let {
            if (typed.startsWith('\n')) return null
            return before.substring(0, at) + "\n" + typed + before.substring(at) to at + 1 + typed.length
        }
        tasks.firstOrNull { it.start == at }?.let {
            if (typed.endsWith('\n')) return null
            return before.substring(0, at) + typed + "\n" + before.substring(at) to at + typed.length
        }
        return null
    }

    companion object {
        /**
         * [text] rendered, with the lines [revealed] (their numbers, from 0) as they are written. [room] says how many
         * lines of the text's height to keep for a block drawn whole, any number above 0 for a formula in a line, 0 to
         * leave it as it is written (what it is drawn with isn't ready yet). Without it, nothing is drawn whole. A
         * formula in a line is written out only where [touching] (the selection, places of [text]) takes in some of
         * it: a cursor before or after one, on its line, leaves it drawn, whole, as a tap opens it in its editor.
         */
        fun of(text: String, revealed: IntRange? = null, room: ((Embed) -> Int)? = null, touching: IntRange? = null): LiveMarkdown =
            Reader(text, revealed, room, touching).read()

        /** What keeps a block's room: [lines] lines with a character each, which takes no more than a space. */
        private fun blockRoom(lines: Int) = buildString {
            append(KEPT)
            repeat(lines - 1) { append('\n').append(KEPT) }
        }

        /** A figure space: as wide as a digit, and no line breaks there. */
        const val KEPT = '\u2007'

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
    private class Reader(val text: String, val revealed: IntRange?, val room: ((Embed) -> Int)?, val touching: IntRange?) {
        private val spans = ArrayList<Span>()
        private val lines = ArrayList<Line>()
        private val swaps = ArrayList<Swap>()
        private val embeds = ArrayList<Embed>()
        private val hidden = ArrayList<IntRange>()
        private val md = MarkdownText.of(text)
        private val refs = md.references

        /** Whether the line being read is revealed. */
        private var open = false

        /** The last quote's line read, and the kind of the callout it is of. */
        private var quoteLine = -2
        private var callout: String? = null

        fun read(): LiveMarkdown {
            val ls = md.lines
            val at = IntArray(ls.size + 1)
            for (i in ls.indices) at[i + 1] = at[i] + ls[i].length + 1
            // the lines of the blocks drawn whole, left to them
            val whole = BooleanArray(ls.size)
            // code blocks, one being written too: their lines as they are, in a typewriter font; formulas not being written as
            // they are
            val fenced = arrayOfNulls<Kind>(ls.size)
            val math = HashSet<Int>()
            md.fences(openEnded = true).forEach { f ->
                // one being written (not closed yet) stays as it is written
                if (f.close < ls.size && fence(f, ls, at)) {
                    for (i in f.open..f.close) whole[i] = true
                    return@forEach
                }
                // a formula closed and not drawn, as it is being written or has nothing in it yet, is on a box as code is
                val boxed = f.close < ls.size && (revealedIn(f.open, f.close) || (f.open + 1 until f.close).all { ls[it].isBlank() })
                if (f.math && !boxed) {
                    for (i in f.open..minOf(f.close, ls.lastIndex)) math += i
                    return@forEach
                }
                for (i in f.open..minOf(f.close, ls.lastIndex)) {
                    fenced[i] = if (f.open != f.close && (i == f.open || i == f.close)) Kind.Fence else Kind.Code
                }
            }
            var i = 0
            while (i < ls.size) {
                val l = ls[i]
                val start = at[i]
                open = revealed != null && i in revealed
                val kind = fenced[i]
                if (whole[i]) {
                    // drawn whole
                } else if (kind == null && i in math) {
                    // a formula's lines stay as they are written, like its inline ones
                } else if (kind != null) {
                    lines += Line(i, start, start + l.length, kind, open)
                    if (kind == Kind.Fence) style(start, start + l.length, Look.Mark)
                } else {
                    val last = if ('|' in l) table(i, ls, at) else null
                    if (last != null) {
                        i = last + 1
                        continue
                    }
                    // the line that keeps a list's ticked at the bottom is out of sight, with its line break (the
                    // list's button says it); on the cursor's line, as it is written
                    if (!open && i < ls.lastIndex && '<' in l && isDoneLastLine(l) && isItemLine(ls[i + 1])) {
                        swaps += Swap(start, start + l.length + 1, "")
                        hidden += start..start + l.length
                    } else line(i, l, start)
                }
                i++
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
            // in the order they are written: the code blocks and formulas were found first
            embeds.sortBy { it.start }
            return LiveMarkdown(text, shown.toString(), spans, lines, embeds, kept, hidden)
        }

        /** Whether one of [lines] [from] to [to] is revealed. */
        private fun revealedIn(from: Int, to: Int) = revealed != null && revealed.first <= to && revealed.last >= from

        /**
         * [e] drawn whole if the UI keeps room for it and the cursor isn't on it (a block's lines [from] to [to]; a
         * formula in a line, the formula itself): out of sight, on as many lines as the UI keeps. Whether it is.
         */
        private fun embed(e: Embed, from: Int, to: Int): Boolean {
            val shownAsWritten = if (e.block) revealedIn(from, to) else touching != null && touching.first < e.end && touching.last > e.start
            val lines = if (room == null || shownAsWritten) 0 else room.invoke(e)
            if (lines <= 0) {
                embeds += e
                return false
            }
            embeds += e.copy(drawn = true)
            swaps += Swap(e.start, e.end, if (e.block) blockRoom(lines) else KEPT.toString(), whole = true)
            return true
        }

        /** The task or picture [e], drawn whole wherever the UI keeps room for it, as nothing in it is written in place. */
        private fun wholeLine(e: Embed): Boolean {
            val lines = room?.invoke(e) ?: 0
            if (lines <= 0) {
                embeds += e
                return false
            }
            embeds += e.copy(drawn = true)
            swaps += Swap(e.start, e.end, blockRoom(lines), whole = true)
            return true
        }

        /** The code block, diagram or formula of [f], closed; whether it is drawn whole. */
        private fun fence(f: Fence, ls: List<String>, at: IntArray): Boolean {
            val start = at[f.open]
            val end = at[f.close] + ls[f.close].length
            val kind = when {
                f.math -> EmbedKind.Math
                f.info.equals(DIAGRAM_LANGUAGE, ignoreCase = true) -> EmbedKind.Diagram
                else -> EmbedKind.Code
            }
            val (a, b) = when {
                // "$$ x $$", a formula of one line
                f.open == f.close -> {
                    val l = ls[f.open]
                    start + l.indexOf("$$") + 2 to start + l.lastIndexOf("$$")
                }
                f.close == f.open + 1 -> at[f.close] to at[f.close]
                else -> at[f.open + 1] to at[f.close] - 1
            }
            // a formula with nothing in it yet has nothing to draw
            if (f.math && text.substring(a, b).isBlank()) return false
            return embed(Embed(kind, start, end, a, b, text.substring(a, b), f.info), f.open, f.close)
        }

        /** The table starting at line [i], drawn whole: the number of its last line; else null. */
        private fun table(i: Int, ls: List<String>, at: IntArray): Int? {
            val (_, last) = tableAt(ls, i) ?: return null
            val start = at[i]
            val end = at[last] + ls[last].length
            return if (embed(Embed(EmbedKind.Table, start, end, start, end, text.substring(start, end)), i, last)) last else null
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
            // a task: drawn whole, the cursor on its line too, where the UI keeps room for it
            if (TASK_REF_OPEN in l) taskRefOf(l, i)?.let { r ->
                val e = Embed(EmbedKind.Task, base, base + l.length, base, base + l.length, r.title, r.id.value)
                if (wholeLine(e)) return
            }
            if ("](img/" in l) imageLineRe.matchEntire(l)?.let { m ->
                val words = m.groups[1]!!.range
                val e = Embed(
                    EmbedKind.Picture, base, base + l.length, base + words.first, base + words.last + 1, m.groupValues[1], m.groupValues[2],
                    width = widthIn(m),
                )
                if (wholeLine(e)) return
            }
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
                val rest = m.groups[2]!!.range
                val title = calloutRe.matchEntire(m.groupValues[2])
                // a callout's lines, from its "[!TIP]" on
                callout = title?.groupValues?.get(1)?.uppercase() ?: callout.takeIf { quoteLine == i - 1 }
                quoteLine = i
                lines += Line(i, base, base + l.length, Kind.Quote, open, at = at, callout = callout, calloutTitle = title != null)
                // each ">" leaves room for its bar
                at.forEach { if (open) style(it, it + 1, Look.Mark) else swaps += Swap(it, it + 1, " ") }
                if (title != null) return calloutTitle(title, base + rest.first)
                if (!rest.isEmpty()) {
                    if (callout == null) style(base + rest.first, base + l.length, Look.Quote)
                    content(i, l.substring(rest.first), base + rest.first, base, l.length)
                }
                return
            }
            content(i, l, base, base, l.length)
        }

        /** A callout's first line, [m] of [calloutRe] at [at] of the text: its title, or its kind's name when it has none. */
        private fun calloutTitle(m: MatchResult, at: Int) {
            val words = m.groups[3]!!.range
            if (open) style(at, at + words.first, Look.Mark)
            else swaps += Swap(at, at + words.first, if (words.isEmpty()) calloutName(m.groupValues[1]) else "")
            if (!words.isEmpty()) inline(m.groupValues[3], at + words.first)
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
                    // a formula drawn whole, or as it is written, without styles: thousands of them in a note would
                    // cost seconds of layout at each key (a typewriter font on each one)
                    Inline.Math -> {
                        val marks = if (v.startsWith("$$")) 2 else 1
                        embed(Embed(EmbedKind.Formula, a, b, a + marks, b - marks, v.substring(marks, v.length - marks)), 0, 0)
                    }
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
