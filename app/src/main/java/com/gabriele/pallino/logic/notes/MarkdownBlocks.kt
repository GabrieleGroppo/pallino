package com.gabriele.pallino.logic.notes

/**
 * The Markdown subset notes understand: # heading, - list, 1. list, - [ ] to-do, > quote,
 * **bold**, *italic*, _underline_, ==highlight==, plus #tags anywhere in the title or text.
 * Written by hand, no library: it is small and Pallino's syntax differs from Markdown in places (_ underlines).
 */
enum class BlockKind { H1, H2, Todo, Bullet, Numbered, Quote, Paragraph }

/** [marker] is the number for a numbered item ("3."); [level] is 1 for a list item indented under the one above. */
data class Block(val kind: BlockKind, val text: String, val line: Int, val done: Boolean = false, val marker: String = "", val level: Int = 0)

internal val todoLineRe = Regex("^\\s*[-*] \\[( |x|X)]\\s?(.*)$")
internal val headingLineRe = Regex("^(#{1,3})\\s+(.*)$")
internal val bulletLineRe = Regex("^\\s*[-*]\\s+(.*)$")
internal val numberedLineRe = Regex("^\\s*(\\d+)\\.\\s+(.*)$")
internal val quoteLineRe = Regex("^>\\s?(.*)$")

/** One level of nesting: a list item with two spaces (or a tab) before it is under the item above. */
internal fun listLevel(line: String): Int {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return if ('\t' in indent || indent.length >= 2) 1 else 0
}

/** Hide Markdown comments while keeping line numbers stable for tappable to-dos. */
fun withoutMarkdownComments(body: String): String = Regex("<!--[\\s\\S]*?-->").replace(body) { match ->
    match.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
}

fun parseBlocks(body: String): List<Block> = withoutMarkdownComments(body).split('\n').mapIndexedNotNull { i, l ->
    if (l.isBlank()) return@mapIndexedNotNull null
    headingLineRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(if (it.groupValues[1].length == 1) BlockKind.H1 else BlockKind.H2, it.groupValues[2], i)
    }
    todoLineRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x", level = listLevel(l))
    }
    bulletLineRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Bullet, it.groupValues[1], i, level = listLevel(l)) }
    numberedLineRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Numbered, it.groupValues[2], i, marker = it.groupValues[1] + ".", level = listLevel(l))
    }
    quoteLineRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Quote, it.groupValues[1], i) }
    Block(BlockKind.Paragraph, l, i)
}
