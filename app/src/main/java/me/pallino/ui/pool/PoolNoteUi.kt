package me.pallino.ui.pool

import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.autoTitle
import me.pallino.logic.plainText
import me.pallino.logic.projectSlug
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.BlockKind
import me.pallino.logic.notes.cardBlocks
import java.time.LocalDate
import java.time.ZoneId

/** A note of the pool, as a card and, looked for, as a row: made ready off the main thread. */
data class PoolNoteUi(
    val id: NoteId,
    val space: SpaceId,
    /** The row's: its first line and what follows on one line, Markdown both. */
    val title: String,
    val text: String,
    /** Its project, as it is called after "#"; null when it is in none. */
    val project: String?,
    /** Its to-dos done and all of them, if it has some. */
    val todos: Pair<Int, Int>?,
    /** The card's: what it is called, Markdown (empty when it starts with a list and was given no name), and the [blocks] after it. */
    val head: String,
    val blocks: List<Block>,
    /** When it was last written; null from before it was kept. */
    val day: LocalDate?,
)

/** [n] in [project], as it is where the time is that of [zone]. */
internal fun poolNoteUi(n: NoteHeader, project: Project?, zone: ZoneId): PoolNoteUi {
    val blocks = cardBlocks(n.preview, titleLine = null)
    val (first, rest) = rowLines(blocks)
    val (head, after) = cardOf(n, blocks.filter { it.kind == BlockKind.Image || (it.kind != BlockKind.Rule && it.text.isNotBlank()) })
    return PoolNoteUi(
        n.id, n.space, first.ifBlank { n.title }.ifBlank { "Untitled" }, rest, project?.let { projectSlug(it.name) },
        (n.todoDone to n.todoTotal).takeIf { n.todoTotal > 0 },
        head, after, (n.updatedAt ?: n.createdAt)?.atZone(zone)?.toLocalDate(),
    )
}

/** What [n]'s card is called and what follows: the name it was given, or its first line, when it isn't an item of a list. */
private fun cardOf(n: NoteHeader, blocks: List<Block>): Pair<String, List<Block>> {
    val first = blocks.firstOrNull() ?: return n.title.ifBlank { "Untitled" } to emptyList()
    return when {
        namedByHand(n, blocks) -> n.title to blocks
        first.kind in HEADS -> first.text.replace('\n', ' ') to blocks.drop(1)
        else -> "" to blocks
    }
}

private val HEADS = setOf(BlockKind.H1, BlockKind.H2, BlockKind.H3, BlockKind.Paragraph)

/** Whether [n]'s name says something its text doesn't: most names are taken from the text ([autoTitle]). */
private fun namedByHand(n: NoteHeader, blocks: List<Block>): Boolean =
    n.title.isNotBlank() && n.titleLine == null && blocks.none { plainText(it.text).startsWith(n.title.removeSuffix("…")) } && n.title != autoTitle(n.preview)

/**
 * A note's first [blocks] as two parts, Markdown kept: the line in bold (the first one) and what follows it on one line.
 * Both empty when nothing is written.
 */
internal fun rowLines(blocks: List<Block>): Pair<String, String> {
    val parts = blocks.mapNotNull(::said)
    return (parts.firstOrNull() ?: "") to parts.drop(1).joinToString("  ·  ")
}

/** A block said on one line, Markdown kept: a to-do with its circle or tick, a picture said in a word. */
private fun said(b: Block): String? = when {
    b.kind == BlockKind.Rule -> null
    b.kind == BlockKind.Image -> "Picture"
    b.kind == BlockKind.Code -> b.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let { "`$it`" }
    b.kind == BlockKind.Todo -> (if (b.done) "✓ " else "○ ") + b.text
    b.kind == BlockKind.Quote -> b.text.lines().joinToString(" ") { it.replace(QUOTED_ITEM, "$1• ") }
    else -> b.text.replace('\n', ' ')
}?.takeIf { it.isNotBlank() }

/** An item of a list in a quote ("- milk"): it reads with its dot. */
private val QUOTED_ITEM = Regex("^(\\s*)[-*+] (?!\\[)")
