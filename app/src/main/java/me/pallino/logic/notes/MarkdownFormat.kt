package me.pallino.logic.notes

import kotlin.math.max
import kotlin.math.min

/*
 * What the bar over the keyboard does to a note's text, as the web's does (format.ts): marks around words (bold,
 * highlight…), what starts a line (a heading, a to-do…), blocks of their own (a table, a callout…), a link, the indent.
 * Pallino's Markdown (MarkdownInline): *italic*, _underlined_, **bold**, ~~struck~~, ==highlighted==, `code`. Pure: the
 * text and its selection go in, one change comes out.
 */

/** A style around words, and how it is written on each side of them. */
enum class FormatMark(val sign: String) {
    Bold("**"), Italic("*"), Underline("_"), Strike("~~"), Highlight("=="), Code("`"),
}

/** What a line is, from what starts it. */
enum class LineKind { Text, H1, H2, H3, Todo, Bullet, Number, Quote }

/** A block on lines of its own. */
enum class FormatBlock { Table, Code, Formula, Callout, Rule }

/** What the bar asks for. */
sealed interface FormatCommand {
    data class Mark(val mark: FormatMark) : FormatCommand
    data class Line(val kind: LineKind) : FormatCommand
    data class Block(val block: FormatBlock) : FormatCommand

    /** A line of its own (a picture's), the cursor after it. */
    data class Insert(val body: String) : FormatCommand
    data object Link : FormatCommand

    /** The lines selected further in ([more]) or further out, by two spaces. */
    data class Indent(val more: Boolean) : FormatCommand
}

/** Where the cursor is, for the bar: what its line is, and the marks it is in. */
data class FormatState(val line: LineKind = LineKind.Text, val marks: Set<FormatMark> = emptySet())

/** [from]..[to] of a text replaced by [insert], and what is selected then, [start]..[end], counted in the new text. */
data class FormatEdit(val from: Int, val to: Int, val insert: String, val start: Int, val end: Int)

/** A text after a command, and what is selected in it. */
data class FormattedText(val text: String, val start: Int, val end: Int = start)

// ---- the whole text ----

/**
 * [command] done on [text] where [from]..[to] is selected. Only the lines the selection touches are read: a selection
 * that ends at the start of a line doesn't take that line.
 */
fun formatText(text: String, from: Int, to: Int, command: FormatCommand): FormattedText {
    val a0 = min(from, to).coerceIn(0, text.length)
    val b0 = max(from, to).coerceIn(0, text.length)
    val first = lineStart(text, a0)
    val lastAt = if (b0 > a0 && b0 == lineStart(text, b0)) b0 - 1 else b0
    val lastEnd = lineEnd(text, lastAt)
    val lines = text.substring(first, lastEnd)
    val a = a0 - first
    val b = min(b0, lastEnd) - first
    // the lines around the ones touched, for a block: null at the text's ends
    val before by lazy { if (first > 0) text.substring(lineStart(text, first - 1), first - 1) else null }
    val after by lazy { if (lastEnd < text.length) text.substring(lastEnd + 1, lineEnd(text, lastEnd + 1)) else null }
    val edit = when (command) {
        is FormatCommand.Mark -> toggleMark(lines, a, b, command.mark)
        is FormatCommand.Line -> toggleLines(lines, a, b, command.kind)
        is FormatCommand.Indent -> indentLines(lines, a, b, command.more)
        is FormatCommand.Block -> blockEdit(lines, before, after, command.block)
        is FormatCommand.Insert -> insertBlock(lines, before, after, command.body)
        FormatCommand.Link -> linkEdit(lines, a, b)
    }
    val out = text.substring(0, first + edit.from) + edit.insert + text.substring(first + edit.to)
    return FormattedText(out, first + edit.start, first + edit.end)
}

/** What the line the cursor is on is, and the marks the words selected on it are in. A very long line isn't read. */
fun formatState(text: String, from: Int, to: Int): FormatState {
    val a = min(from, to).coerceIn(0, text.length)
    val b = max(from, to).coerceIn(0, text.length)
    val start = lineStart(text, a)
    val end = lineEnd(text, a)
    val line = text.substring(start, end)
    if (line.length > 4000) return FormatState(lineKind(line.take(40)))
    return FormatState(lineKind(line), marksAt(line, a - start, min(b, end) - start))
}

private fun lineStart(text: String, at: Int): Int = if (at <= 0) 0 else text.lastIndexOf('\n', at - 1) + 1
private fun lineEnd(text: String, at: Int): Int = text.indexOf('\n', at).let { if (it < 0) text.length else it }

/** [a]..[b] of this text, or nothing when [b] isn't after [a]. */
private fun String.cut(a: Int, b: Int): String {
    val s = a.coerceIn(0, length)
    val e = b.coerceIn(0, length)
    return if (s >= e) "" else substring(s, e)
}

/** A letter or a figure: what words are made of. */
internal fun isWord(c: Char): Boolean = c.isLetter() || c.category.code.startsWith("N")

// ---- marks around words ----

private class Run(val at: Int, val length: Int)

/** Where a mark is in a line: from the first character of its opening to the last of its closing. */
private class Marked(val from: Int, val to: Int)

/** The runs of [char] in [line]: "**" is one of two. What a backslash keeps as it is, and what is in `code`, is no mark. */
private fun runsOf(line: String, char: Char): List<Run> {
    val out = mutableListOf<Run>()
    var i = 0
    while (i < line.length) {
        when {
            line[i] == '\\' -> i += 2
            char != '`' && line[i] == '`' -> {
                val close = line.indexOf('`', i + 1)
                i = if (close < 0) i + 1 else close + 1
            }
            line[i] == char -> {
                var k = i
                while (k < line.length && line[k] == char) k++
                out += Run(i, k - i)
                i = k
            }
            else -> i++
        }
    }
    return out
}

private fun markedIn(line: String, mark: FormatMark): List<Marked> {
    fun of(char: Char, sizes: Set<Int>): List<Marked> {
        val out = mutableListOf<Marked>()
        // a list's "* " starts its line: it opens nothing (a space follows it)
        val runs = runsOf(line, char)
        var i = 0
        while (i < runs.size) {
            val a = runs[i]
            val after = a.at + a.length
            // snake_case is words
            if (a.length !in sizes || after >= line.length || line[after].isWhitespace() || (char == '_' && a.at > 0 && isWord(line[a.at - 1]))) {
                i++
                continue
            }
            val j = (i + 1 until runs.size).firstOrNull { k ->
                val b = runs[k]
                b.length == a.length && b.at > after && !line[b.at - 1].isWhitespace() &&
                    !(char == '_' && b.at + b.length < line.length && isWord(line[b.at + b.length]))
            }
            if (j == null) {
                i++
                continue
            }
            out += Marked(a.at, runs[j].at + runs[j].length)
            i = j + 1
        }
        return out
    }
    return when (mark) {
        FormatMark.Bold -> of('*', setOf(2, 3)) + of('_', setOf(2, 3))
        FormatMark.Italic -> of('*', setOf(1, 3))
        FormatMark.Underline -> of('_', setOf(1, 3))
        FormatMark.Strike -> of('~', setOf(2))
        FormatMark.Highlight -> of('=', setOf(2))
        FormatMark.Code -> of('`', setOf(1))
    }
}

/** The marks the words [from]..[to] of [line] are in. */
fun marksAt(line: String, from: Int, to: Int): Set<FormatMark> = FormatMark.entries.filter { m ->
    markedIn(line, m).any { r -> r.from <= from && to <= r.to && (from < to || (r.from < from && to < r.to)) }
}.toSet()

/** What starts a line and isn't its words: a heading's "#", a quote's ">", a list's dot or number, a to-do's box. */
private val LINE_MARK = Regex("^[ \\t]*(?:>[ \\t]?\\[![\\p{L}][\\p{L}\\p{N}_-]*][+-]?[ \\t]*|#{1,6}[ \\t]+|(?:>[ \\t]?)+|[-*+][ \\t]+\\[[ xX]][ \\t]+|[-*+][ \\t]+|\\d+[.)][ \\t]+)")

/**
 * Where the marks go for the selection [from]..[to] of [text]: one piece for each line it covers, around its words. A
 * style ends at the end of a line; the spaces at a piece's ends stay out of it ("**word **" isn't bold), and so does
 * what starts a line ("- [ ] ", "> ", "## "). Lines with no words are left alone.
 */
internal fun wrapPieces(text: String, from: Int, to: Int): List<Pair<Int, Int>> {
    val pieces = mutableListOf<Pair<Int, Int>>()
    var start0 = lineStart(text, from)
    while (start0 <= to) {
        val nl = text.indexOf('\n', start0)
        val end0 = if (nl < 0) text.length else nl
        var start = max(from, start0)
        var end = min(to, end0)
        LINE_MARK.find(text.substring(start0, end0))?.let { if (start < start0 + it.value.length) start = start0 + it.value.length }
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start < end) pieces += start to end
        if (nl < 0 || nl >= to) break
        start0 = nl + 1
    }
    return pieces
}

/**
 * A mark typed over selected words goes around them instead of in their place, and they stay selected: "*" makes
 * *words*, again **words**, "=" ==words==, "[" [words]. What each puts before and after.
 */
val WRAP_MARKS: Map<String, Pair<String, String>> = mapOf(
    "*" to ("*" to "*"), "_" to ("_" to "_"), "=" to ("==" to "=="), "~" to ("~~" to "~~"), "`" to ("`" to "`"),
    "$" to ("$" to "$"), "[" to ("[" to "]"), "(" to ("(" to ")"),
)

/** The words selected with marks around, and where they are, from the first to the last, counted from the selection's start. */
data class Wrapped(val replacement: String, val start: Int, val end: Int)

/** [text] from [from] to [to] with [open] and [close] around the words of each line; null when there are no words. */
fun wrapSelection(text: String, from: Int, to: Int, open: String, close: String): Wrapped? {
    val pieces = wrapPieces(text, from, to)
    if (pieces.isEmpty()) return null
    val out = StringBuilder()
    var at = from
    pieces.forEach { (a, b) ->
        out.append(text, at, a).append(open).append(text, a, b).append(close)
        at = b
    }
    out.append(text, at, to)
    val end = pieces.last().second - from + open.length + (pieces.size - 1) * (open.length + close.length)
    return Wrapped(out.toString(), pieces.first().first - from + open.length, end)
}

/**
 * [mark] around the words selected in [text], or taken off when they all have it. With nothing selected it is the word
 * the cursor is in, or a pair of marks to write in. A style ends with its line, so each line has its own.
 */
fun toggleMark(text: String, from: Int, to: Int, mark: FormatMark): FormatEdit {
    val sign = mark.sign
    val n = sign.length

    /** The marked piece of the line around [a]..[b], in the text's own places. */
    fun around(a: Int, b: Int): Marked? {
        val start = lineStart(text, a)
        val r = markedIn(text.substring(start, lineEnd(text, a)), mark)
            .firstOrNull { x -> start + x.from <= a && b <= start + x.to && (a < b || (start + x.from < a && b < start + x.to)) }
        return r?.let { Marked(start + it.from, start + it.to) }
    }

    if (from == to) {
        around(from, to)?.let { r ->
            val inner = text.cut(r.from + n, r.to - n)
            val at = min(max(from - n, r.from), r.from + inner.length)
            return FormatEdit(r.from, r.to, inner, at, at)
        }
        var a = from
        var b = to
        while (a > 0 && isWord(text[a - 1])) a--
        while (b < text.length && isWord(text[b])) b++
        // the pair just put, with nothing in it yet, goes
        val pairHere = a == b && from >= n && text.cut(from - n, from) == sign && text.cut(to, to + n) == sign &&
            (from - n - 1 < 0 || text[from - n - 1] != sign[0]) && (to + n >= text.length || text[to + n] != sign[0])
        if (pairHere) return FormatEdit(from - n, to + n, "", from - n, from - n)
        return FormatEdit(a, b, sign + text.cut(a, b) + sign, from + n, from + n)
    }

    val pieces = wrapPieces(text, from, to)
    if (pieces.isEmpty()) return FormatEdit(from, to, text.cut(from, to), from, to)
    val marked = pieces.map { (a, b) -> around(a, b) }
    // each piece as it becomes: one that has the mark already loses it, when they all have it
    val off = marked.all { it != null }
    val insert = StringBuilder()
    var start = -1
    var end = -1
    val first = min(from, marked.minOf { it?.from ?: from })
    var at = first
    pieces.forEachIndexed { i, (a, b) ->
        val r = marked[i]
        if (off && r != null) {
            insert.append(text.cut(at, r.from))
            val inner = text.cut(r.from + n, r.to - n)
            // the words that were selected, not a mark of theirs that stays
            fun inside(p: Int) = first + insert.length + min(max(p - r.from - n, 0), inner.length)
            if (start < 0) start = inside(a)
            end = inside(b)
            insert.append(inner)
            at = r.to
        } else if (r != null) {
            insert.append(text.cut(at, b))
            if (start < 0) start = first + insert.length - (b - a)
            end = first + insert.length
            at = b
        } else {
            insert.append(text.cut(at, a)).append(sign)
            if (start < 0) start = first + insert.length
            insert.append(text.cut(a, b))
            end = first + insert.length
            insert.append(sign)
            at = b
        }
    }
    val last = max(to, at)
    insert.append(text.cut(at, last))
    return FormatEdit(first, last, insert.toString(), start, end)
}

// ---- what starts a line ----

/** A line as its quote's ">", its indent, its mark and its words. */
private val LINE = Regex("^((?:[ \\t]{0,3}>[ \\t]?)*)([ \\t]*)(#{1,6}[ \\t]+|[-*+][ \\t]+\\[[ xX]][ \\t]+|[-*+][ \\t]+|\\d{1,9}[.)][ \\t]+)?(.*)$")

private class LineParts(val quote: String, val indent: String, val mark: String, val words: String)

private fun partsOf(line: String): LineParts {
    val m = LINE.find(line) ?: return LineParts("", "", "", line)
    return LineParts(m.groupValues[1], m.groupValues[2], m.groups[3]?.value ?: "", m.groupValues[4])
}

private val TODO_MARK = Regex("\\[[ xX]]$")

/** What [line] is: "# a" a heading, "- [ ] a" a to-do, "1. a" a number, "> a" a quote… "#tag" is text. */
fun lineKind(line: String): LineKind {
    val p = partsOf(line)
    val t = p.mark.trim()
    return when {
        t.startsWith('#') -> when (t.length) { 1 -> LineKind.H1; 2 -> LineKind.H2; else -> LineKind.H3 }
        TODO_MARK.containsMatchIn(t) -> LineKind.Todo
        t.firstOrNull()?.isDigit() == true -> LineKind.Number
        t.isNotEmpty() -> LineKind.Bullet
        p.quote.isNotEmpty() -> LineKind.Quote
        else -> LineKind.Text
    }
}

private val START = mapOf(LineKind.H1 to "# ", LineKind.H2 to "## ", LineKind.H3 to "### ", LineKind.Todo to "- [ ] ", LineKind.Bullet to "- ")
private val LIST_MARK = Regex("^[-*+\\d]")

/**
 * The lines of [text] (whole ones) as [kind], or plain again when they all are it already. The empty ones between them
 * stay empty; a line alone takes it even so. The words selected stay selected.
 */
fun toggleLines(text: String, from: Int, to: Int, kind: LineKind): FormatEdit {
    val lines = text.split('\n')
    val full = lines.filter { it.isNotBlank() }
    val each = full.ifEmpty { lines }
    fun isIt(l: String) = if (kind == LineKind.Quote) partsOf(l).quote.isNotEmpty() else lineKind(l) == kind
    val off = kind != LineKind.Text && each.all(::isIt)
    var number = 0
    var start = from
    var end = to
    var oldAt = 0
    var newAt = 0
    val out = lines.map { line ->
        val p = partsOf(line)
        val skip = line.isBlank() && full.isNotEmpty() && kind != LineKind.Quote
        var quote = p.quote
        var indent = p.indent
        var mark = p.mark
        if (!skip) {
            when {
                kind == LineKind.Quote -> quote = if (off) "" else quote.ifEmpty { "> " }
                off || kind == LineKind.Text -> {
                    mark = ""
                    if (kind == LineKind.Text) quote = ""
                    if (!LIST_MARK.containsMatchIn(p.mark)) indent = ""
                }
                kind == LineKind.Number -> mark = "${++number}. "
                else -> {
                    // a box already ticked stays so
                    mark = if (kind == LineKind.Todo && lineKind(line) == LineKind.Todo) p.mark else START[kind] ?: ""
                    if (kind == LineKind.H1 || kind == LineKind.H2 || kind == LineKind.H3) indent = ""
                }
            }
        }
        val before = p.quote.length + p.indent.length + p.mark.length
        val after = quote.length + indent.length + mark.length
        val next = quote + indent + mark + p.words
        fun move(at: Int) = newAt + if (at - oldAt <= before) after else at - oldAt - before + after
        if (from >= oldAt && from <= oldAt + line.length) start = move(from)
        if (to >= oldAt && to <= oldAt + line.length) end = move(to)
        oldAt += line.length + 1
        newAt += next.length + 1
        next
    }
    return FormatEdit(0, text.length, out.joinToString("\n"), start, end)
}

/** The width of a line's indent, a tab going to the next multiple of 4. */
private fun columns(indent: String): Int = indent.fold(0) { col, c -> if (c == '\t') col + 4 - col % 4 else col + 1 }

/**
 * The lines of [text] further in by two spaces ([more]), or further out by as much, as the web's editor does (Tab and
 * Shift Tab). What is selected stays with its words.
 */
fun indentLines(text: String, from: Int, to: Int, more: Boolean): FormatEdit {
    var start = from
    var end = to
    var oldAt = 0
    var newAt = 0
    val out = text.split('\n').map { line ->
        val ws = line.takeWhile { it == ' ' || it == '\t' }
        val next = when {
            more -> "  $line"
            ws.isEmpty() -> line
            else -> " ".repeat(max(0, columns(ws) - 2)) + line.substring(ws.length)
        }
        val grown = next.length - line.length
        fun move(at: Int): Int {
            val i = at - oldAt
            return newAt + when {
                more -> i + 2
                i <= ws.length -> min(i, ws.length + grown)
                else -> i + grown
            }
        }
        if (from >= oldAt && from <= oldAt + line.length) start = move(from)
        if (to >= oldAt && to <= oldAt + line.length) end = move(to)
        oldAt += line.length + 1
        newAt += next.length + 1
        next
    }
    return FormatEdit(0, text.length, out.joinToString("\n"), start, end)
}

// ---- links and blocks ----

private val ADDRESS = Regex("^(?:https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)

/** A link: around the words selected, its address to write; around an address selected, its words. */
fun linkEdit(text: String, from: Int, to: Int): FormatEdit {
    val words = text.cut(from, to)
    if (words.isEmpty() || ADDRESS.matches(words)) {
        val address = words.ifEmpty { "https://" }
        return FormatEdit(from, to, "[]($address)", from + 1, from + 1)
    }
    val start = from + words.length + 3
    return FormatEdit(from, to, "[$words](https://)", start, start + "https://".length)
}

/**
 * A block of its own at [line], with the empty lines it needs from the ones around it ([before] and [after], null at the
 * note's ends). An empty line becomes it; the words of others go in a code block, a formula or a callout, and stay over
 * a table or a line. The change counts from the line's start.
 */
fun blockEdit(line: String, before: String?, after: String?, block: FormatBlock): FormatEdit {
    // a list's item with nothing in it yet is empty too
    val empty = '\n' !in line && partsOf(line).words.isBlank()
    val takes = block == FormatBlock.Code || block == FormatBlock.Formula || block == FormatBlock.Callout
    val words = if (empty) "" else line
    val body: String
    val select: Pair<Int, Int>
    when (block) {
        FormatBlock.Table -> {
            body = "| Column | Column |\n| --- | --- |\n|  |  |"
            select = 2 to 8
        }
        FormatBlock.Rule -> {
            body = "---\n"
            select = body.length to body.length
        }
        FormatBlock.Callout -> {
            body = "> [!NOTE]\n" + words.split('\n').joinToString("\n") { "> $it" }
            select = body.length to body.length
        }
        FormatBlock.Code, FormatBlock.Formula -> {
            val fence = if (block == FormatBlock.Code) "```" else "$$"
            body = "$fence\n$words\n$fence"
            select = fence.length + 1 to fence.length + 1 + words.length
        }
    }
    return around(line, before, after, body, select, empty || takes, block == FormatBlock.Rule)
}

/** [body] (a picture's line) as a block of its own at [line], as [blockEdit] puts its blocks; the cursor after it. */
fun insertBlock(line: String, before: String?, after: String?, body: String): FormatEdit {
    val empty = '\n' !in line && partsOf(line).words.isBlank()
    return around(line, before, after, "$body\n", body.length + 1 to body.length + 1, empty, true)
}

/** [body] in place of [line], or after it, with the empty lines it needs; [select] counts in it. */
private fun around(line: String, before: String?, after: String?, body: String, select: Pair<Int, Int>, replaces: Boolean, ended: Boolean): FormatEdit {
    // a table or a line under the words written: after them, with a line between
    val lead = if (replaces) (if (before != null && before.isNotBlank()) "\n" else "") else "\n\n"
    val tail = if (after == null) (if (ended) "" else "\n") else if (after.isNotBlank()) "\n" else ""
    val from = if (replaces) 0 else line.length
    return FormatEdit(from, line.length, lead + body + tail, from + lead.length + select.first, from + lead.length + select.second)
}
