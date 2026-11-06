package com.gabriele.pallino.logic.notes

/**
 * The Markdown notes understand, line by line: # headings (to ######), - or + list, 1. or 1) list, - [ ] to-do,
 * > quote and > [!NOTE] callout, --- rule, ``` code blocks, $$ formulas, | tables |, [^1]: footnotes,
 * and in a line **bold**, *italic*, ***both***, _underline_, ___bold and underlined___, ~~strike~~, ==highlight==, `code`, $formulas$, links, plus #tags anywhere in the
 * title or text. Written by hand, no library: Pallino's syntax differs from Markdown in places (_ underlines), and
 * each line keeps its number, which a tap on a to-do changes. docs/MARKDOWN.md has the plan.
 *
 * H3 is "###" and the smaller ones, down to "######" (its [Block.level] says which: 0 to 3). A Footnote is a "[^id]: …" line: its [Block.marker] is the id,
 * its [Block.level] its number.
 */
enum class BlockKind { H1, H2, H3, Todo, Bullet, Numbered, Quote, Paragraph, Code, Math, Rule, Table, Footnote }

/**
 * [marker] is the number for a numbered item ("3." or "3)"), or a code block's language ("kotlin"). [level] is how far
 * a list item is under the ones above (0 to 3; in a list note 0 or 1), or how deep a quote is (">>" is 1). [line] is
 * where the block starts in the text; a code block's or a quote's [text] is its lines, a formula's its LaTeX, a
 * [table]'s its rows, their cells separated by " · ". A quote that starts with "[!TIP]" is a [callout].
 */
data class Block(
    val kind: BlockKind,
    val text: String,
    val line: Int,
    val done: Boolean = false,
    val marker: String = "",
    val level: Int = 0,
    val table: MarkdownTable? = null,
    val callout: Callout? = null,
)

/**
 * A callout, as GitHub and Obsidian write it ("> [!TIP] Its title"): its [kind] ("TIP", any word), its [title] (empty:
 * the kind's name), and whether a tap folds it: '+' open at first, '-' closed, null not foldable.
 */
data class Callout(val kind: String, val title: String = "", val fold: Char? = null)

internal val todoLineRe = Regex("^\\s*[-*+] \\[( |x|X)]\\s?(.*)$")
internal val headingLineRe = Regex("^ {0,3}(#{1,6})\\s+(.*)$")
internal val bulletLineRe = Regex("^\\s*[-*+]\\s+(.*)$")
internal val numberedLineRe = Regex("^\\s*(\\d+)([.)])\\s+(.*)$")
/** ---, *** or ___ alone on a line (spaces between are fine: "- - -"): a line across. */
internal val ruleLineRe = Regex("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$")
/** ">" once or more (">>", "> >"): a quote, one step deeper for each. */
internal val quoteLineRe = Regex("^ {0,3}((?:>[ \\t]?)+)(.*)$")

private val headingEndRe = Regex("""(?:^|[ \t]+)#+[ \t]*$""")

/** A heading's words, without the "#"s that can close it: "## Title ##". "# C#" and "# See #tag" keep theirs. */
internal fun headingWords(words: String) = words.replace(headingEndRe, "")

/** One level of nesting: a list item with two spaces (or a tab) before it is under the item above. */
internal fun listLevel(line: String): Int {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return if ('\t' in indent || indent.length >= 2) 1 else 0
}

/**
 * A block between two fences: the lines of the fences ([open], [close]), its language, the fence's indent. A formula
 * ([math]) is one too, and "$$ x $$" has its two fences on one line: what leaves code alone leaves formulas alone.
 */
internal class Fence(val open: Int, val close: Int, val info: String, val indent: Int, val math: Boolean = false) {
    operator fun contains(line: Int) = line in open..close
}

/** ``` or ~~~ (three or more), then the language: "```kotlin". A backtick fence has no backtick after it. */
private val fenceOpenRe = Regex("""^([ \t]*)(`{3,}|~{3,})[ \t]*([^\s`]*)[^`]*$""")

/** "$$" alone on its line: a formula starts or ends there. */
private val mathFenceRe = Regex("""^[ \t]*\$\$[ \t]*$""")

/** "$$ x^2 $$", all of its line: a formula of one line. */
private val mathLineRe = Regex("""^[ \t]*\$\$([^$\\]*(?:\\.[^$\\]*)*)\$\$[ \t]*$""")

/**
 * The formula starting at line [i] of [lines], or null. Like a code block's fence, a "$$" that isn't closed opens
 * nothing unless [openEnded]; and one with nothing to show yet, right on another "$$", stays as it is written.
 */
private fun mathFenceAt(lines: List<String>, i: Int, openEnded: Boolean): Fence? {
    val line = lines[i]
    if ("$$" !in line) return null
    if (mathLineRe.matchEntire(line)?.groupValues?.get(1)?.isNotBlank() == true) return Fence(i, i, "", 0, math = true)
    if (!mathFenceRe.matches(line)) return null
    val close = (i + 1 until lines.size).firstOrNull { mathFenceRe.matches(lines[it]) }
    return when {
        close == null -> if (openEnded) Fence(i, lines.size, "", 0, math = true) else null
        (i + 1 until close).all { lines[it].isBlank() } -> null
        else -> Fence(i, close, "", 0, math = true)
    }
}

/**
 * The code blocks and formulas of [lines]: from a fence to the next one of the same mark, at least as long. A fence
 * that isn't closed opens nothing (with [openEnded], it runs to the end: while the block is being written): the note
 * is saved at every key, and the #tags and to-dos under a fence just typed don't come and go.
 */
internal fun fencesIn(lines: List<String>, openEnded: Boolean = false): List<Fence> {
    val out = mutableListOf<Fence>()
    var i = 0
    while (i < lines.size) {
        val formula = mathFenceAt(lines, i, openEnded)
        if (formula != null) {
            out += formula
            i = formula.close + 1
            continue
        }
        val open = fenceOpenRe.matchEntire(lines[i])
        if (open == null) {
            i++
            continue
        }
        val mark = open.groupValues[2]
        val closeRe = Regex("^[ \\t]*" + Regex.escape(mark.take(1)) + "{" + mark.length + ",}[ \\t]*$")
        val close = (i + 1 until lines.size).firstOrNull { closeRe.matches(lines[it]) }
        when {
            close != null -> {
                out += Fence(i, close, open.groupValues[3], open.groupValues[1].length)
                i = close + 1
            }
            openEnded -> {
                out += Fence(i, lines.size, open.groupValues[3], open.groupValues[1].length)
                i = lines.size
            }
            else -> i++
        }
    }
    return out
}

/** The lines of code blocks and formulas, their fences too: what reads to-dos, headings and tasks leaves them alone. */
internal fun fencedLines(text: String, openEnded: Boolean = false): Set<Int> =
    fencesIn(text.split('\n'), openEnded).flatMap { it.open..minOf(it.close, text.count { c -> c == '\n' }) }.toSet()

/** "[^note]: words": a footnote. */
internal val footnoteDefRe = Regex("""^ {0,3}\[\^([^\]\s]+)]:[ \t]*(.*)$""")

/** "[id]: https://… "title"": what "[words][id]" opens. Only a web address, so that "[note]: words" stays words. */
private val linkDefRe = Regex("""^ {0,3}\[((?:\\.|[^\]\\^])[^\]\\]*+(?:\\.[^\]\\]*+)*+)]:[ \t]*(<[^<>\n]+>|\S+)(?:[ \t]+(?:"[^"]*"|'[^']*'|\([^)]*\)))?[ \t]*$""")

/** Whether [line] says what "[words][id]" opens: such a line isn't shown. */
internal fun isLinkDefinition(line: String) = linkDefRe.matchEntire(line)?.let { webAddress(it.groupValues[2]) != null } ?: false

/**
 * The links and footnotes [text] defines, outside its code blocks: a footnote's number is the order in which the text
 * first uses it ("see[^b] and[^a]" makes b 1 and a 2), then the order of the ones it never uses.
 */
fun noteReferences(text: String): References {
    if ("]:" !in text) return References.None
    val lines = text.split('\n')
    val code = fencedLines(text)
    val links = mutableMapOf<String, String>()
    val notes = mutableListOf<String>()
    lines.forEachIndexed { i, l ->
        if (i in code) return@forEachIndexed
        linkDefRe.matchEntire(l)?.takeIf { webAddress(it.groupValues[2]) != null }?.let { links.putIfAbsent(referenceKey(it.groupValues[1]), it.groupValues[2].removeSurrounding("<", ">")) }
        footnoteDefRe.matchEntire(l)?.let { notes += referenceKey(it.groupValues[1]) }
    }
    if (links.isEmpty() && notes.isEmpty()) return References.None
    val used = Regex("""\[\^([^\]\s]+)](?!:)""").findAll(lines.filterIndexed { i, _ -> i !in code }.joinToString("\n"))
        .map { referenceKey(it.groupValues[1]) }.filter { it in notes }.distinct().toList()
    val order = used + notes.distinct().filterNot { it in used }
    return References(links, order.withIndex().associate { (n, id) -> id to n + 1 })
}

/**
 * The lines of code blocks, tables and link definitions: Extract tasks doesn't make tasks of them, a merge keeps them
 * whole.
 */
internal fun structuredLines(text: String): Set<Int> {
    val lines = text.split('\n')
    val code = fencedLines(text)
    val out = code.toMutableSet()
    lines.forEachIndexed { i, l -> if (i !in code && isLinkDefinition(l)) out += i }
    var i = 0
    while (i < lines.size) {
        val table = if (i in code) null else tableAt(lines, i)
        if (table != null) {
            out += i..table.second
            i = table.second + 1
        } else i++
    }
    return out
}

private const val COMMENT_OPEN = "<!--"
private const val COMMENT_CLOSE = "-->"

/**
 * [body] without its Markdown comments, each line still where it was, for tappable to-dos. In code and formulas
 * "<!--" is what it is written; a comment between two spaces leaves one.
 */
fun withoutMarkdownComments(body: String): String {
    if (COMMENT_OPEN !in body) return body
    val lines = body.split('\n')
    val fenced = fencesIn(lines)
    val search = if (fenced.isEmpty()) body
    else lines.mapIndexed { i, l -> if (fenced.any { i in it }) " ".repeat(l.length) else l }.joinToString("\n")
    // what isn't prose in a line: `code`, a formula, a link, "\<"; read once, a line can hold thousands of comments
    val opaque = mutableMapOf<Int, List<IntRange>>()
    fun isOpaqueAt(at: Int): Boolean {
        val start = search.lastIndexOf('\n', at) + 1
        val ranges = opaque.getOrPut(start) { opaqueRanges(search.substring(start, search.indexOf('\n', at).takeIf { it >= 0 } ?: search.length)) }
        return ranges.binarySearch { r -> if (at - start < r.first) 1 else if (at - start > r.last) -1 else 0 } >= 0
    }
    val out = StringBuilder()
    var kept = 0
    var from = 0
    while (true) {
        val open = search.indexOf(COMMENT_OPEN, from)
        val close = if (open < 0) -1 else search.indexOf(COMMENT_CLOSE, open + COMMENT_OPEN.length)
        if (close < 0) break
        from = open + COMMENT_OPEN.length
        if (isOpaqueAt(open)) continue
        out.append(body, kept, open)
        repeat(body.substring(open, close).count { it == '\n' }) { out.append('\n') }
        from = close + COMMENT_CLOSE.length
        kept = if (out.endsWith(' ') && body.getOrNull(from) == ' ') from + 1 else from
    }
    return out.append(body, kept, body.length).toString()
}

/** One line as a block, or null when it is empty. */
private fun lineBlock(l: String, i: Int): Block? {
    if (l.isBlank()) return null
    headingLineRe.matchEntire(l)?.let {
        val depth = it.groupValues[1].length
        val kind = when (depth) { 1 -> BlockKind.H1; 2 -> BlockKind.H2; else -> BlockKind.H3 }
        // "####" and smaller: an H3 a level or more down
        return Block(kind, headingWords(it.groupValues[2]), i, level = (depth - 3).coerceAtLeast(0))
    }
    // before the lists: "- - -" and "* * *" are rules
    if (ruleLineRe.matches(l)) return Block(BlockKind.Rule, "", i)
    todoLineRe.matchEntire(l)?.let { return Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x", level = listLevel(l)) }
    bulletLineRe.matchEntire(l)?.let { return Block(BlockKind.Bullet, it.groupValues[1], i, level = listLevel(l)) }
    numberedLineRe.matchEntire(l)?.let { return Block(BlockKind.Numbered, it.groupValues[3], i, marker = it.groupValues[1] + it.groupValues[2], level = listLevel(l)) }
    quoteLineRe.matchEntire(l)?.let { return Block(BlockKind.Quote, it.groupValues[2], i, level = it.groupValues[1].count { c -> c == '>' } - 1) }
    return Block(BlockKind.Paragraph, l, i)
}

private val listKinds = setOf(BlockKind.Todo, BlockKind.Bullet, BlockKind.Numbered)

/** How wide an indent is: a tab counts as four spaces. */
private fun indentWidth(line: String) = line.takeWhile { it == ' ' || it == '\t' }.fold(0) { w, c -> w + if (c == '\t') 4 else 1 }

/**
 * [blocks] with each list item as far in as its indent puts it under the items above: deeper than the one above is one
 * step in, as deep as an earlier one is that one's step; up to [MAX_LEVEL]. Anything but a list item ends the list.
 */
private fun nested(blocks: List<Block>, lines: List<String>): List<Block> {
    val indents = ArrayDeque<Int>()
    return blocks.map { b ->
        if (b.kind !in listKinds) {
            indents.clear()
            return@map b
        }
        val w = indentWidth(lines[b.line])
        while (indents.isNotEmpty() && indents.last() > w) indents.removeLast()
        if (indents.isEmpty() || indents.last() < w) indents.addLast(w)
        b.copy(level = (indents.size - 1).coerceAtMost(MAX_LEVEL))
    }
}

/** How far in a list item can go in a text note's preview. */
const val MAX_LEVEL = 3

/** "[!NOTE]" on a quote's first line, then "+" or "-" to fold it and a title: GitHub's alerts, Obsidian's callouts. */
private val calloutRe = Regex("""^\[!([\p{L}][\p{L}\p{N}_-]*)]([+-]?)[ \t]*(.*)$""")

/**
 * [blocks] with the lines of a quote, one after the other at the same depth, in one block. A line of text right under
 * a quote is part of it, as in any Markdown ("lazy"): on a phone, after "> [!NOTE]" the words go on the next line
 * without a ">". A quote whose first line is "[!WARNING]" is that callout, without the line; such a line starts a new
 * block wherever it is.
 */
private fun quotes(blocks: List<Block>): List<Block> {
    val out = mutableListOf<Block>()
    var lastLine = -2
    for (b in blocks) {
        val prev = out.lastOrNull()
        val next = b.line == lastLine + 1 && prev?.kind == BlockKind.Quote
        // a "[!TIP]" line starts a callout of its own, even right under another quote
        val opensCallout = b.kind == BlockKind.Quote && calloutRe.matches(b.text.trim())
        if (next && !opensCallout && (b.kind == BlockKind.Quote && prev!!.level == b.level || b.kind == BlockKind.Paragraph)) {
            out[out.lastIndex] = prev!!.copy(text = prev.text + "\n" + b.text)
        } else out += b
        lastLine = b.line
    }
    return out.map { b ->
        val m = if (b.kind == BlockKind.Quote) calloutRe.matchEntire(b.text.substringBefore('\n').trim()) else null
        if (m == null) b
        else b.copy(
            text = b.text.substringAfter('\n', ""),
            callout = Callout(m.groupValues[1].uppercase(), m.groupValues[3].trim(), m.groupValues[2].firstOrNull()),
        )
    }
}

/** [line] without the first [indent] spaces, the fence's: code in a list item keeps only its own indent. */
private fun outdent(line: String, indent: Int): String = line.drop(minOf(indent, line.takeWhile { it == ' ' || it == '\t' }.length))

/** Whether line [i] goes on the footnote above it: words indented like a list item; a to-do or a table there stays one. */
private fun goesOnFootnote(lines: List<String>, i: Int, fences: Map<Int, Fence>): Boolean {
    val l = lines[i]
    return indentWidth(l) >= 2 && i !in fences && !footnoteDefRe.matches(l) && !isLinkDefinition(l) &&
        tableAt(lines, i) == null && lineBlock(l, i)?.kind == BlockKind.Paragraph
}

/**
 * The blocks of a note's text, each with the number of its line. With [perLine] every line is a block of its own and
 * an item is at most one step in, as a list reads its items ("```" and each line of a quote are items there).
 */
fun parseBlocks(body: String, perLine: Boolean = false): List<Block> {
    val raw = body.split('\n')
    val lines = withoutMarkdownComments(body).split('\n')
    val fences = if (perLine) emptyMap() else fencesIn(raw).associateBy { it.open }
    val out = mutableListOf<Block>()
    val footnotes = mutableSetOf<String>()
    var i = 0
    while (i < lines.size) {
        val fence = fences[i]
        if (fence != null) {
            val text = if (fence.open == fence.close) mathLineRe.matchEntire(raw[fence.open])!!.groupValues[1].trim()
            else (fence.open + 1 until fence.close).joinToString("\n") { outdent(raw[it], fence.indent) }
            out += Block(if (fence.math) BlockKind.Math else BlockKind.Code, text, fence.open, marker = fence.info)
            i = fence.close + 1
            continue
        }
        if (!perLine) {
            // what "[words][id]" opens isn't shown; a footnote is, with its number, at the end
            if (isLinkDefinition(lines[i])) {
                i++
                continue
            }
            footnoteDefRe.matchEntire(lines[i])?.let {
                val id = it.groupValues[1]
                val line = i
                val words = mutableListOf(it.groupValues[2])
                while (i + 1 < lines.size && goesOnFootnote(lines, i + 1, fences)) words += lines[++i].trim()
                // written twice, the first one counts, as for what "[id]" opens
                if (footnotes.add(referenceKey(id))) out += Block(BlockKind.Footnote, words.joinToString(" ").trim(), line, marker = id)
                i++
                continue
            }
        }
        val table = if (perLine) null else tableAt(lines, i)
        if (table != null) {
            val (t, end) = table
            out += Block(BlockKind.Table, (listOf(t.header) + t.rows).joinToString("\n") { it.joinToString(" · ") }, i, table = t)
            i = end + 1
            continue
        }
        lineBlock(lines[i], i)?.let { out += it }
        i++
    }
    if (perLine) return out.map { if (it.kind == BlockKind.Quote) it.copy(level = 0) else it }
    val refs = noteReferences(body)
    return quotes(nested(out, raw)).map { if (it.kind == BlockKind.Footnote) it.copy(level = refs.footnote(it.marker) ?: 0) else it }
}
