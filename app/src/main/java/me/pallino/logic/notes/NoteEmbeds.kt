package me.pallino.logic.notes

/** The table [source] (a table's lines, as an embed holds them) reads as, or null. */
fun tableOf(source: String): MarkdownTable? = tableAt(source.split('\n'), 0)?.first

/**
 * Whether place [at] of [text] is in a code block or a formula on lines of its own, one being written too (its fence
 * not closed yet): where a keyboard shouldn't correct what is written. Reads the text only up to [at]'s line.
 */
fun inPlainBlock(text: String, at: Int): Boolean {
    val a = at.coerceIn(0, text.length)
    val lineEnd = text.indexOf('\n', a).let { if (it < 0) text.length else it }
    val before = text.substring(0, lineEnd)
    if ("```" !in before && "~~~" !in before && "$$" !in before) return false
    val lines = before.split('\n')
    val line = lines.lastIndex
    return fencesIn(lines, openEnded = true).any { line in it.open..it.close }
}
