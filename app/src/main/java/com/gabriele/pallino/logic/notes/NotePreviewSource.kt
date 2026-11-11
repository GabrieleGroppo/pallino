package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.isTagLine

// compiled once, not at every call
private val SPACES = Regex("\\s+")


/** The blocks a card shows at most. */
const val CARD_BLOCKS = 6

/** About how much text the start of a note that a card is made from takes: it grows by this much at a time. */
private const val PREVIEW_STEP = 1000

/** Past this the start is what it is, however few blocks it holds; a block it cuts through is taken whole up to here. */
private const val PREVIEW_MAX = 16_000

/**
 * The blocks a card of a note shows, from [text] (the note's text, or its [previewSource]): no line of only #tags
 * (they are chips), not the heading at [titleLine] the title is taken from, at most [CARD_BLOCKS].
 */
fun cardBlocks(text: String, titleLine: Int?): List<Block> =
    parseBlocks(text).asSequence().filterNot { shownApart(it) || it.line == titleLine }.take(CARD_BLOCKS).toList()

private fun shownApart(b: Block) = b.kind != BlockKind.Code && b.kind != BlockKind.Math && isTagLine(b.text)

/**
 * The start of [body] a card is made from, so that a long note costs its card no more than a short one: its first
 * lines, cut at the end of one, so they keep their numbers, as many as its first [CARD_BLOCKS] blocks take, and the
 * card's blocks are the ones of the whole text ([cardBlocks]). A code block or a formula the cut goes through is taken
 * whole (or closed, if it is very long), so is a comment, and the "[id]: https://…" lines further down that its
 * links stand for are added at the end. A short note is its whole text.
 */
fun previewSource(body: String): String {
    if (body.length <= PREVIEW_STEP * 2) return body
    var end = lineEnd(body, PREVIEW_STEP)
    while (true) {
        if (end >= body.length) return body
        val (cut, closer) = throughFences(body, end)
        if (cut >= body.length) return body
        val source = closingComment(body, cut, body.substring(0, cut) + closer)
        // one block more than shown, and one for the title's heading: the last one shown has ended
        val enough = parseBlocks(source).count { !shownApart(it) } > CARD_BLOCKS + 1
        if (enough || cut >= PREVIEW_MAX) return withDefinitions(source, body, cut)
        end = lineEnd(body, cut + PREVIEW_STEP)
    }
}

/** Where the line that [at] is in ends: the "\n" after it, or the end of [body]. */
private fun lineEnd(body: String, at: Int): Int = if (at >= body.length) body.length else body.indexOf('\n', at).let { if (it < 0) body.length else it }

/**
 * [end], or further if the start up to it ends inside a code block or a formula: to its end when that is not too far,
 * otherwise [end] with the line that closes it, to add. A fence the whole text never closes isn't a block there
 * either, and nothing is done for it.
 */
private fun throughFences(body: String, end: Int): Pair<Int, String> {
    val lines = body.substring(0, end).split('\n')
    var offset = 0
    val starts = IntArray(lines.size) { i -> offset.also { offset += lines[i].length + 1 } }
    var i = 0
    while (i < lines.size) {
        val fence = fenceAt(lines, i, openEnded = true)
        when {
            fence == null -> i++
            fence.close < lines.size -> i = fence.close + 1
            else -> {
                // cut through: what the whole text makes of it, reading only from it to where it closes
                val rest = body.substring(starts[fence.open]).split('\n')
                val whole = fenceAt(rest, 0)
                if (whole == null) {
                    i++
                    continue
                }
                val closeEnd = starts[fence.open] + rest.subList(0, whole.close + 1).sumOf { it.length + 1 } - 1
                return if (closeEnd <= PREVIEW_MAX) closeEnd to "" else end to "\n" + rest[whole.close]
            }
        }
    }
    return end to ""
}

/**
 * [source] with a comment it leaves open closed at its end, as the whole text closes it further down: the lines after
 * "<!--" aren't shown. One that nothing closes stays as it is written, as in the whole text.
 */
private fun closingComment(body: String, cut: Int, source: String): String {
    if ("<!--" !in source || body.indexOf("-->", cut) < 0) return source
    val closed = "$source\n-->"
    return if (withoutMarkdownComments(closed).endsWith('\n')) closed else source
}

/** [source], then the "[id]: https://…" of [body] after [cut] that its links stand for, after an empty line. */
private fun withDefinitions(source: String, body: String, cut: Int): String {
    if ('[' !in source || body.indexOf("]:", cut) < 0) return source
    val own = noteReferences(source).links.keys
    val words = source.lowercase().replace(SPACES, " ")
    val wanted = noteReferences(body).links.filter { (id, _) -> id !in own && id in words }
    if (wanted.isEmpty()) return source
    return source + "\n\n" + wanted.entries.joinToString("\n") { (id, url) -> "[$id]: " + if (' ' in url) "<$url>" else url }
}
