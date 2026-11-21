package com.gabriele.pallino.logic.notes

/**
 * One text as the Markdown parser reads it, worked out once and only as far as it is asked: its lines, its code blocks
 * and formulas, the lines they take, its link definitions, its prose, its blocks (the Markino.parse of
 * docs/BACKLOG.md). [parseBlocks], [proseOnly], [fencedLines], [noteReferences], [structuredLines] and [NoteStats] read
 * it, so saving a note (its preview, tags, to-dos, title) or opening one splits and searches its text once, not once
 * for each of them.
 *
 * [of] keeps the last few texts read, as one change reads the same text several times in a row; a text is the same
 * by its characters, not only when it is the same string.
 */
internal class MarkdownText private constructor(val text: String) {
    val lines: List<String> by lazy { text.split('\n') }

    private val closedFences: List<Fence> by lazy { fencesIn(lines) }
    private val openFences: List<Fence> by lazy { fencesIn(lines, openEnded = true) }

    /** The code blocks and formulas; with [openEnded], one still being written runs to the end. */
    fun fences(openEnded: Boolean = false): List<Fence> = if (openEnded) openFences else closedFences

    /** Which lines are in a closed code block or formula, their fences too. */
    val fenced: BooleanArray by lazy { fencedMask(lines, closedFences) }

    private val closedLineSet: Set<Int> by lazy { lineSet(closedFences) }
    private val openLineSet: Set<Int> by lazy { lineSet(openFences) }

    /** [fenced] as line numbers. */
    fun fencedLineSet(openEnded: Boolean = false): Set<Int> = if (openEnded) openLineSet else closedLineSet

    private fun lineSet(fences: List<Fence>): Set<Int> = fences.flatMapTo(LinkedHashSet()) { it.open..minOf(it.close, lines.lastIndex) }

    val references: References by lazy { referencesOf(this) }
    val prose: String by lazy { proseOf(this) }
    val withoutComments: String by lazy { commentsRemoved(this) }
    val blocks: List<Block> by lazy { blocksOf(this, perLine = false) }

    companion object {
        private const val KEPT = 4
        private val kept = ArrayDeque<MarkdownText>(KEPT)

        fun of(text: String): MarkdownText = synchronized(kept) {
            kept.firstOrNull { it.text === text } ?: kept.firstOrNull { it.text.length == text.length && it.text == text }
                ?: MarkdownText(text).also {
                    if (kept.size == KEPT) kept.removeLast()
                    kept.addFirst(it)
                }
        }
    }
}
