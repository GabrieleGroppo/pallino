package com.gabriele.pallino.logic

import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.notes.structuredLines
import com.gabriele.pallino.logic.notes.parseBlocks
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import kotlin.math.sqrt

// compiled once, not at every call
private val TODO_MARK = Regex("^\\s*[-*+] \\[( |x|X)]\\s?")
private val ITEM_MARK = Regex("^\\s*([-*+]|\\d+[.)])\\s+")


/**
 * Similar notes, for "merge". Each note becomes a vector of word counts (title words count double) and two
 * notes are compared with the cosine of their vectors, plus a share for the tags they have in common.
 * A stand-in for real embeddings: same idea (distance between vectors), much cheaper and fully offline.
 */
private val STOP = setOf(
    "the", "and", "for", "with", "from", "that", "this", "are", "was", "but", "not", "you", "your", "our", "about",
    "into", "have", "has", "will", "can", "all", "any", "one", "two", "its", "his", "her", "they", "them", "then",
    "una", "uno", "per", "con", "del", "della", "che", "non", "gli", "le", "dei", "nel", "alla",
)

private val WORD = Regex("[\\p{L}\\p{N}]+")

private fun words(s: String): List<String> =
    WORD.findAll(plainText(s).lowercase()).map { it.value }.filter { it.length >= 3 && it !in STOP }.toList()

fun noteVector(n: Note): Map<String, Double> {
    val v = mutableMapOf<String, Double>()
    words(n.title).forEach { v[it] = (v[it] ?: 0.0) + 2.0 }
    words(n.body).forEach { v[it] = (v[it] ?: 0.0) + 1.0 }
    return v
}

fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val dot = a.entries.sumOf { (k, x) -> x * (b[k] ?: 0.0) }
    val na = sqrt(a.values.sumOf { it * it })
    val nb = sqrt(b.values.sumOf { it * it })
    return dot / (na * nb)
}

private fun tagSet(n: Note) = n.tags.map { it.lowercase() }.toSet()

/** What [similarity] reads of a note, worked out once for one compared with many. */
private class Compared(note: Note) {
    val vector = noteVector(note)
    val tags = tagSet(note)
}

private fun similarity(a: Compared, b: Compared): Double {
    val text = cosine(a.vector, b.vector)
    if (a.tags.isEmpty() && b.tags.isEmpty()) return text
    return 0.75 * text + 0.25 * (a.tags intersect b.tags).size.toDouble() / (a.tags union b.tags).size
}

/** 0 = unrelated, 1 = the same: three parts text, one part shared tags (only the text when neither has tags). */
fun similarity(a: Note, b: Note): Double = similarity(Compared(a), Compared(b))

const val SIMILAR_THRESHOLD = 0.3

/** The notes in the same space that look like [note], most similar first. [note]'s text is read once. */
fun similarNotes(note: Note, all: List<Note>, limit: Int = 3): List<Pair<Note, Double>> {
    if (note.isTemplate) return emptyList()
    val compared = Compared(note)
    return all.asSequence()
        .filter { !it.isTemplate && it.id != note.id && it.space == note.space }
        .map { it to similarity(compared, Compared(it)) }
        .filter { it.second >= SIMILAR_THRESHOLD }
        .sortedByDescending { it.second }
        .take(limit)
        .toList()
}

/**
 * [other] folded into [keep]: keep's text, then other's under a heading with its title, minus the lines keep
 * already has (to-dos match whether ticked or not); tags together; pinned if either was. It stays in the archive, or
 * out of it, as [keep] is. A list stays one list under its one title: other's lines become its items, in its style,
 * with no title or heading among them, and the ticked ones go to the bottom.
 */
fun mergeNotes(keep: Note, other: Note): Note {
    fun key(line: String) = plainText(line.replace(TODO_MARK, "").replace(ITEM_MARK, ""))
        .lowercase()
    // a code block's lines and a table's rows go whole: its "}" are not lines keep already has
    val keepCode = structuredLines(keep.body)
    val otherCode = structuredLines(other.body)
    val known = keep.body.split('\n').filterIndexed { i, _ -> i !in keepCode }.map(::key).filter { it.isNotBlank() }.toSet()
    val extra = other.body.split('\n').filterIndexed { i, it -> i in otherCode || it.isBlank() || key(it) !in known }.joinToString("\n").trim()
    val body = when {
        extra.isEmpty() -> keep.body
        keep.type == NoteType.List -> {
            val items = parseBlocks(extra, perLine = true).filterNot { it.kind == BlockKind.H1 || it.kind == BlockKind.H2 || it.kind == BlockKind.H3 || it.kind == BlockKind.Rule }
                // the first of them can't hang under keep's last item
                .mapIndexed { i, b -> ListItem(b.text.trim(), b.done, if (i == 0) 0 else b.level) }
            if (items.isEmpty()) keep.body else sinkDone(listBody(listItems(keep.body) + items, listStyle(keep.body)))
        }
        else -> keep.body.trimEnd() + "\n\n## " + other.title + "\n" + extra
    }
    return keep.copy(
        body = body,
        tags = (keep.tags + other.tags).distinctBy { it.lowercase() },
        pinned = keep.pinned || other.pinned,
    )
}
