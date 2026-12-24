package me.pallino.ui.pool

import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.projectSlug
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.BlockKind
import me.pallino.logic.notes.cardBlocks

/** A note as a row of the pool: its first line and what follows, made ready off the main thread. */
data class PoolNoteUi(
    val id: NoteId,
    val space: SpaceId,
    /** Markdown, as [text]. */
    val title: String,
    val text: String,
    /** Its projects, as they are called after "#". */
    val names: List<String>,
    /** Its to-dos done and all of them, if it has some. */
    val todos: Pair<Int, Int>?,
)

/** [n] in [projects]. */
internal fun poolNoteUi(n: NoteHeader, projects: List<Project>): PoolNoteUi {
    val (first, rest) = rowLines(cardBlocks(n.preview, titleLine = null))
    return PoolNoteUi(
        n.id, n.space, first.ifBlank { n.title }.ifBlank { "Untitled" }, rest, projects.map { projectSlug(it.name) },
        (n.todoDone to n.todoTotal).takeIf { n.todoTotal > 0 },
    )
}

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
