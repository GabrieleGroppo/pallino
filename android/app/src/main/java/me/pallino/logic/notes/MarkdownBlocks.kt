package me.pallino.logic.notes

/**
 * The Markdown notes understand, line by line: CommonMark's, and nothing past it but what a list of things to do needs.
 * # headings (to ######), - or + list, 1. or 1) list, > quote, --- rule, ``` code blocks, pictures, and in a line
 * **bold**, *italic* or _italic_, ***both***, `code` and links; plus - [ ] to-dos, web addresses as they are and #tags.
 * What other apps add to it (tables, formulas, diagrams, highlights…) is text as it is written. Written by hand, no
 * library: each line keeps its number, which a tap on a to-do changes. docs/MARKDOWN.md has the plan.
 *
 * H3 is "###" and the smaller ones, down to "######" (its [Block.level] says which: 0 to 3).
 */
enum class BlockKind { H1, H2, H3, Todo, Bullet, Numbered, Quote, Paragraph, Code, Rule, Image, Task }

/**
 * [marker] is the number for a numbered item ("3." or "3)"), or a code block's language ("kotlin"). [level] is how far
 * a list item is under the ones above (0 to 3; in a list note 0 or 1), or how deep a quote is (">>" is 1). [line] is
 * where the block starts in the text; a code block's or a quote's [text] is its lines. A picture of the note alone on its line ([imageLineRe]) is an Image: its [text] the caption, its [marker] the path ("img/…").
 */
data class Block(
    val kind: BlockKind,
    val text: String,
    val line: Int,
    val done: Boolean = false,
    val marker: String = "",
    val level: Int = 0,
    /** A task ([TaskRef], kind Task): its id; [text] the title its line keeps. Whether it is done is the task's. */
    val task: String? = null,
    /** How wide a picture is shown, in percent of the page. */
    val width: Int = 100,
)

internal val todoLineRe = Regex("^\\s*[-*+] \\[( |x|X)]\\s?(.*)$")
internal val headingLineRe = Regex("^ {0,3}(#{1,6})\\s+(.*)$")
internal val bulletLineRe = Regex("^\\s*[-*+]\\s+(.*)$")
internal val numberedLineRe = Regex("^\\s*(\\d+)([.)])\\s+(.*)$")
/** ---, *** or ___ alone on a line (spaces between are fine: "- - -"): a line across. */
internal val ruleLineRe = Regex("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$")
/** ">" once or more (">>", "> >"): a quote, one step deeper for each. */
internal val quoteLineRe = Regex("^ {0,3}((?:>[ \\t]?)+)(.*)$")

internal val headingEndRe = Regex("""(?:^|[ \t]+)#+[ \t]*$""")

/** A heading's words, without the "#"s that can close it: "## Title ##". "# C#" and "# See #tag" keep theirs. */
internal fun headingWords(words: String) = words.replace(headingEndRe, "")

/** One level of nesting: a list item with two spaces (or a tab) before it is under the item above. */
internal fun listLevel(line: String): Int {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return if ('\t' in indent || indent.length >= 2) 1 else 0
}

/**
 * A block between two fences: the lines of the fences ([open], [close]), its language, the fence's indent.
 */
internal class Fence(val open: Int, val close: Int, val info: String, val indent: Int) {
    operator fun contains(line: Int) = line in open..close
}

/** ``` or ~~~ (three or more), then the language: "```kotlin". A backtick fence has no backtick after it. */
private val fenceOpenRe = Regex("""^([ \t]*)(`{3,}|~{3,})[ \t]*([^\s`]*)[^`]*$""")

/** Whether [line] closes a fence of [length] or more [mark]s: only them, with spaces or tabs around. */
private fun closesFence(line: String, mark: Char, length: Int): Boolean {
    var i = 0
    while (i < line.length && (line[i] == ' ' || line[i] == '\t')) i++
    val start = i
    while (i < line.length && line[i] == mark) i++
    if (i - start < length) return false
    while (i < line.length && (line[i] == ' ' || line[i] == '\t')) i++
    return i == line.length
}

/**
 * The code block whose fence is line [i] of [lines], or null: up to the next fence of the same mark, at least as long.
 * A fence that isn't closed opens nothing, or with [openEnded] runs to the end.
 * Reads [lines] only from [i] to the fence that closes it.
 */
internal fun fenceAt(lines: List<String>, i: Int, openEnded: Boolean = false): Fence? {
    val open = fenceOpenRe.matchEntire(lines[i]) ?: return null
    val mark = open.groupValues[2]
    val close = (i + 1 until lines.size).firstOrNull { closesFence(lines[it], mark[0], mark.length) }
    return when {
        close != null -> Fence(i, close, open.groupValues[3], open.groupValues[1].length)
        openEnded -> Fence(i, lines.size, open.groupValues[3], open.groupValues[1].length)
        else -> null
    }
}

/**
 * The code blocks of [lines]: from a fence to the next one of the same mark, at least as long. A fence
 * that isn't closed opens nothing (with [openEnded], it runs to the end: while the block is being written): the note
 * is saved at every key, and the #tags and to-dos under a fence just typed don't come and go.
 */
internal fun fencesIn(lines: List<String>, openEnded: Boolean = false): List<Fence> {
    val out = mutableListOf<Fence>()
    var i = 0
    while (i < lines.size) {
        val fence = fenceAt(lines, i, openEnded)
        if (fence == null) i++
        else {
            out += fence
            i = fence.close + 1
        }
    }
    return out
}

/** Which of [lines] are in [fences], their fences too: one look for each line, however many blocks. */
internal fun fencedMask(lines: List<String>, fences: List<Fence>): BooleanArray {
    val mask = BooleanArray(lines.size)
    fences.forEach { f -> for (i in f.open..minOf(f.close, lines.lastIndex)) mask[i] = true }
    return mask
}

/** The lines of code blocks, their fences too: what reads to-dos, headings and tasks leaves them alone. */
internal fun fencedLines(text: String, openEnded: Boolean = false): Set<Int> = MarkdownText.of(text).fencedLineSet(openEnded)

/** "[id]: https://… "title"": what "[words][id]" opens. Only a web address, so that "[note]: words" stays words. */
private val linkDefRe = Regex("""^ {0,3}\[((?:\\.|[^\]\\^])[^\]\\]*+(?:\\.[^\]\\]*+)*+)]:[ \t]*(<[^<>\n]+>|\S+)(?:[ \t]+(?:"[^"]*"|'[^']*'|\([^)]*\)))?[ \t]*$""")

/** Whether [line] says what "[words][id]" opens: such a line isn't shown. */
internal fun isLinkDefinition(line: String) = linkDefRe.matchEntire(line)?.let { webAddress(it.groupValues[2]) != null } ?: false

/** The links [text] defines ("[id]: https://…"), outside its code blocks; written twice, the first one counts. */
fun noteReferences(text: String): References = if ("]:" !in text) References.None else MarkdownText.of(text).references

internal fun referencesOf(t: MarkdownText): References {
    val code = t.fenced
    val links = mutableMapOf<String, String>()
    t.lines.forEachIndexed { i, l ->
        if (code[i]) return@forEachIndexed
        linkDefRe.matchEntire(l)?.takeIf { webAddress(it.groupValues[2]) != null }?.let { links.putIfAbsent(referenceKey(it.groupValues[1]), it.groupValues[2].removeSurrounding("<", ">")) }
    }
    return if (links.isEmpty()) References.None else References(links)
}

/**
 * The lines of code blocks, link definitions and tables ("| a | b |", drawn elsewhere): Extract tasks doesn't make tasks
 * of them, a merge keeps them whole.
 */
internal fun structuredLines(text: String): Set<Int> {
    val t = MarkdownText.of(text)
    val out = t.fencedLineSet().toMutableSet()
    t.lines.forEachIndexed { i, l -> if (l.trimStart().startsWith('|') || isLinkDefinition(l)) out += i }
    return out
}

private const val COMMENT_OPEN = "<!--"
private const val COMMENT_CLOSE = "-->"

/**
 * [body] without its Markdown comments, each line still where it was, for tappable to-dos. In code "<!--"
 * is what it is written; a comment between two spaces leaves one.
 */
fun withoutMarkdownComments(body: String): String = if (COMMENT_OPEN !in body) body else MarkdownText.of(body).withoutComments

internal fun commentsRemoved(t: MarkdownText): String {
    val body = t.text
    if (COMMENT_OPEN !in body) return body
    val lines = t.lines
    val fenced = t.fences()
    val search = if (fenced.isEmpty()) body
    else t.fenced.let { inFence -> lines.mapIndexed { i, l -> if (inFence[i]) " ".repeat(l.length) else l }.joinToString("\n") }
    // what isn't prose in a line: `code`, a link, "\<"; read once, a line can hold thousands of comments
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
    // a task: a block of its own, never in a list
    taskRefOf(l, i)?.let { return Block(BlockKind.Task, it.title, i, task = it.id.value) }
    todoLineRe.matchEntire(l)?.let { return Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x", level = listLevel(l)) }
    bulletLineRe.matchEntire(l)?.let { return Block(BlockKind.Bullet, it.groupValues[1], i, level = listLevel(l)) }
    numberedLineRe.matchEntire(l)?.let { return Block(BlockKind.Numbered, it.groupValues[3], i, marker = it.groupValues[1] + it.groupValues[2], level = listLevel(l)) }
    quoteLineRe.matchEntire(l)?.let { return Block(BlockKind.Quote, it.groupValues[2], i, level = it.groupValues[1].count { c -> c == '>' } - 1) }
    imageLineRe.matchEntire(l)?.let { return Block(BlockKind.Image, unescapeCaption(it.groupValues[1]), i, marker = it.groupValues[2]) }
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

/**
 * [blocks] with the lines of a quote, one after the other at the same depth, in one block. A line of text right under
 * a quote is part of it, as in any Markdown ("lazy").
 */
private fun quotes(blocks: List<Block>): List<Block> {
    val out = mutableListOf<Block>()
    var lastLine = -2
    for (b in blocks) {
        val prev = out.lastOrNull()
        val next = b.line == lastLine + 1 && prev?.kind == BlockKind.Quote
        if (next && (b.kind == BlockKind.Quote && prev!!.level == b.level || b.kind == BlockKind.Paragraph)) {
            out[out.lastIndex] = prev!!.copy(text = prev.text + "\n" + b.text)
        } else out += b
        lastLine = b.line
    }
    return out
}

/** [line] without the first [indent] spaces, the fence's: code in a list item keeps only its own indent. */
private fun outdent(line: String, indent: Int): String = line.drop(minOf(indent, line.takeWhile { it == ' ' || it == '\t' }.length))

/**
 * The blocks of a note's text, each with the number of its line. With [perLine] every line is a block of its own and
 * an item is at most one step in, as a list reads its items ("```" and each line of a quote are items there).
 */
fun parseBlocks(body: String, perLine: Boolean = false): List<Block> =
    if (perLine) blocksOf(MarkdownText.of(body), perLine = true) else MarkdownText.of(body).blocks

internal fun blocksOf(t: MarkdownText, perLine: Boolean): List<Block> {
    val raw = t.lines
    val lines = if (t.withoutComments === t.text) raw else t.withoutComments.split('\n')
    val fences = if (perLine) emptyMap() else t.fences().associateBy { it.open }
    val out = mutableListOf<Block>()
    var i = 0
    while (i < lines.size) {
        val fence = fences[i]
        if (fence != null) {
            val text = (fence.open + 1 until fence.close).joinToString("\n") { outdent(raw[it], fence.indent) }
            out += Block(BlockKind.Code, text, fence.open, marker = fence.info)
            i = fence.close + 1
            continue
        }
        // what "[words][id]" opens isn't shown
        if (!perLine && isLinkDefinition(lines[i])) {
            i++
            continue
        }
        // a picture's width is in a comment, gone from [lines]
        lineBlock(lines[i], i)?.let { b ->
            out += if (b.kind == BlockKind.Image) b.copy(width = imageLineRe.matchEntire(raw[i])?.let(::widthIn) ?: 100) else b
        }
        i++
    }
    if (perLine) return out.map { if (it.kind == BlockKind.Quote) it.copy(level = 0) else it }
    return quotes(nested(out, raw))
}
