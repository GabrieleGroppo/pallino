package me.pallino.logic

import me.pallino.data.settings.DayParts
import me.pallino.data.Note
import me.pallino.data.withPlainLineEnds
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.data.NoteType
import me.pallino.data.Task
import me.pallino.data.capTags
import me.pallino.logic.notes.BlockKind
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.LinkedTasks
import me.pallino.logic.notes.TAG
import me.pallino.logic.notes.bulletLineRe
import me.pallino.logic.notes.MarkdownText
import me.pallino.logic.notes.structuredLines
import me.pallino.logic.notes.headingLineRe
import me.pallino.logic.notes.inlinePlainText
import me.pallino.logic.notes.listLevel
import me.pallino.logic.notes.numberedLineRe
import me.pallino.logic.notes.parseBlocks
import me.pallino.logic.notes.proseOnly
import me.pallino.logic.notes.quoteLineRe
import me.pallino.logic.notes.replaceInProse
import me.pallino.logic.notes.todoLineRe

// compiled once, not at every call
private val LINK_MARKER = Regex("\\s*\\^\\d+\\s*$")
private val RUN_OF_BLANKS = Regex("[ \\t]{2,}")
private val BLANK_LINES = Regex("\n{3,}")
private val SPACES = Regex("\\s+")


/** Plain text of a line for a task title: no Markdown marks, a link's words. */
fun plainText(s: String) = inlinePlainText(s).trim()


/** Version 0.5 linked to-dos with a "^12" at the end of the line; this takes those markers out. */
fun stripLinkMarkers(body: String): String = body.split('\n').joinToString("\n") { it.replace(LINK_MARKER, "") }

/** A task "Extract tasks" proposes; [parent] is the index of the proposal it goes under, as a subtask. */
typealias Proposed = me.pallino.data.tasks.Proposed

/**
 * Tasks the note suggests, for "Extract tasks": every open to-do, plus list items and lines that mention a date or a
 * priority ("Call Luca tomorrow", "- book the room !!"). An item under another one becomes
 * its subtask, when that one is proposed too. Runs on the phone with the task language.
 */
fun extractTasks(note: Note, existing: List<Task>, dayParts: DayParts = DayParts(), now: java.time.LocalDateTime = java.time.LocalDateTime.now()): List<Proposed> {
    if (note.isTemplate) return emptyList()
    val linked = LinkedTasks(note, existing) { it.lowercase() }
    val seen = mutableSetOf<String>()
    val out = mutableListOf<Proposed>()
    // the last top item proposed, for the items under it; or the note's task it already is
    var parent: Int? = null
    var under: Task? = null
    val code = structuredLines(note.body)
    note.body.split('\n').forEachIndexed { i, line ->
        // a code block's lines are code, a table's are cells: not things to do
        if (line.isBlank() || i in code) return@forEachIndexed
        val todo = todoLineRe.matchEntire(line)
        val item = todo != null || bulletLineRe.matches(line) || numberedLineRe.matches(line)
        val sub = item && listLevel(line) == 1
        val text = when {
            todo != null -> if (todo.groupValues[1] == " ") todo.groupValues[2] else null
            headingLineRe.matches(line) -> null
            else -> {
                // a quote's words without its ">", an alert's "[!NOTE]" line is none
                val content = bulletLineRe.matchEntire(line)?.groupValues?.get(1)
                    ?: numberedLineRe.matchEntire(line)?.groupValues?.get(3)
                    ?: quoteLineRe.matchEntire(line)?.groupValues?.get(2)?.takeUnless { it.trim().startsWith("[!") }
                    ?: line
                val p = TaskParse(content, now = now, dayParts = dayParts)
                if (p.dateSet || p.prio != null || p.deadlineSet) content else null
            }
        }
        // the line as written is the task's words in the note
        val words = line.trim()
        val parsed = text?.let(::plainText)?.takeIf { it.isNotBlank() }?.let { TaskParse(it, now = now, dayParts = dayParts) }
        val task = parsed?.toTask(note.space)?.copy(noteId = note.id, source = words)
        val match = task?.let { linked.match(it.title, words) }
        if (task == null || match != null || !seen.add(task.title.lowercase())) {
            if (!sub) { parent = null; under = match?.takeIf(linked::canHaveSubtasks) }
            if (task != null && match != null) {
                linked.refreshed(match, task, task.day.takeIf { parsed?.dateWord != null }, words)?.let { out += Proposed(it, replaces = match) }
            }
            return@forEachIndexed
        }
        out += Proposed(task, if (sub) parent else null, under = if (sub) under else null)
        if (!sub) { parent = out.lastIndex; under = null }
    }
    return out
}

private val tagRe = Regex(TAG)
private val tagOnlyLineRe = Regex("^\\s*($TAG\\s*)+$")

/** "#thesis #research" → [thesis, research]; "# Heading" is not a tag. */
fun noteTags(text: String): List<String> =
    tagRe.findAll(proseOnly(text)).map { it.value.drop(1) }.distinctBy { it.lowercase() }.toList()

private val tagWordRe = Regex("[\\p{L}\\p{N}_-]+")

/** A tag that can be written as "#tag" and read back the same; a backup may hold others ("two words"). */
private fun writable(tag: String) = tagWordRe.matches(tag)

/**
 * A note's tags are the #tags written in its title and text: the ones it [had] that are still written keep their
 * place, then the others in the order they are written, while there is room ([MAX_TAGS]). A tag that can't be
 * written as a #tag stays as it was.
 */
fun writtenTags(had: List<String>, title: String, body: String): List<String> {
    val written = noteTags("$title $body")
    val keys = written.map { it.lowercase() }.toSet()
    return capTags(had.filter { !writable(it) || it.lowercase() in keys } + written)
}

/**
 * [note] with its tags written in it, where they are read and changed. Older versions took the #tags out of the text
 * and kept them apart: the ones its title and text don't mention go back, on a last line of its text.
 */
fun withTagsWritten(note: Note): Note {
    val written = noteTags(note.title + " " + note.body).map { it.lowercase() }.toSet()
    val missing = note.tags.filter { writable(it) && it.lowercase() !in written }
    if (missing.isEmpty()) return note
    val line = missing.joinToString(" ") { "#$it" }
    return note.copy(body = if (note.body.isBlank()) line else note.body.trimEnd() + "\n\n" + line)
}

private val projectRe = Regex(TaskParse.PROJECT_RE)

/** The first &project written in a note ("&thesis"), as typed. */
fun noteProjectToken(text: String): String? = projectRe.find(proseOnly(text))?.groupValues?.get(1)

/** Spaces left by a word taken out of [line] collapse, but not the indent of a list item. */
private fun tidy(line: String): String {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return indent + line.drop(indent.length).replace(RUN_OF_BLANKS, " ").trimEnd()
}

/**
 * The text with its &project words taken out, once the note has moved into the project. Only the lines a word left
 * are tidied: the others keep their spaces (the columns of a code block, of a table).
 */
fun stripProjects(text: String): String = text.split('\n').zip(replaceInProse(text, projectRe) { "" }.split('\n'))
    .joinToString("\n") { (was, now) -> if (now == was) was else tidy(now) }
    .trim()

/** A line made only of tags, which cards show as chips instead of text. */
fun isTagLine(line: String) = tagOnlyLineRe.matches(line)

/**
 * The text with its #tags taken out, for a title taken from it: lines that were only tags disappear, and so do list
 * items that were only tags.
 */
fun stripTags(text: String): String = text.split('\n').zip(replaceInProse(text, tagRe) { "" }.split('\n'))
    .filterNot { (l, _) -> isTagLine(l) }
    .mapNotNull { (l, without) ->
        val s = tidy(without)
        s.takeUnless { it != l.trimEnd() && emptyItemRe.matches(it) }
    }
    .joinToString("\n")
    .replace(BLANK_LINES, "\n\n")
    .trim()

/** A list item with nothing in it: "- ", "- [ ]". */
private val emptyItemRe = Regex("^\\s*[-*+]( \\[[ xX]])?\\s*$")

/** What the note uses, for the feedback chips. */
class NoteStats(body: String) {
    // a "- [ ]" or a "# " in a code block is code
    private val lines = MarkdownText.of(body).let { t -> t.lines.filterIndexed { i, _ -> !t.fenced[i] } }
    val todos = lines.count { todoLineRe.matches(it) }
    val todosOpen = lines.count { todoLineRe.matches(it) && it.contains("[ ]") }
    val hasHeading = lines.any { headingLineRe.matches(it) }
}

/** Flips "- [ ]" ↔ "- [x]" on one line of the body. */
fun toggleTodoLine(body: String, line: Int): String {
    val ls = body.split('\n').toMutableList()
    if (line !in ls.indices) return body
    val m = Regex("\\[( |x|X)]").find(ls[line]) ?: return body
    ls[line] = ls[line].replaceRange(m.range, if (m.groupValues[1] == " ") "[x]" else "[ ]")
    return ls.joinToString("\n")
}


/** How long a title taken from the note's text can be. */
const val TITLE_CHARS = 25

private const val TITLE_TRIM = ",;:.- "

/**
 * A title for a note whose title was left empty: its first "# heading", whole, which in Markdown is the title;
 * without one, its first line shortened by [shortTitle]. Either without Markdown, #tags or &project; "New note"
 * when there is no text.
 */
fun noteTitleFrom(body: String): String {
    val blocks = parseBlocks(stripProjects(stripTags(body))).filter { it.kind !in notTitles }
    blocks.filter { it.kind == BlockKind.H1 }.firstNotNullOfOrNull(::titleWords)?.let { return it }
    return blocks.firstNotNullOfOrNull(::titleWords)?.let(::shortTitle) ?: UNNAMED
}

/** What a note with nothing written is called. */
internal const val UNNAMED = "New note"

/** The words of [b] as a title has them, null when there are none. */
private fun titleWords(b: Block): String? = plainText(b.text).replace(SPACES, " ").trimEnd { it in TITLE_TRIM }.takeIf { it.isNotBlank() }

/**
 * The title of a "# heading" on the first line of [body] with something on it; null when the note doesn't start with
 * one. A note called by it follows it ([me.pallino.logic.notes.titleFollowingText]).
 */
fun leadingH1Title(body: String): String? {
    // asked at every save: the rest of the note isn't looked at
    val at = body.indexOfFirst { !it.isWhitespace() }
    if (at < 0 || body[at] != '#') return null
    val line = body.substring(body.lastIndexOf('\n', at) + 1, body.indexOf('\n', at).let { if (it < 0) body.length else it })
    return parseBlocks(stripProjects(stripTags(line))).firstOrNull()?.takeIf { it.kind == BlockKind.H1 }?.let(::titleWords)
}

/** Code, a formula or a table isn't what a title is taken from. */
private val notTitles = setOf(BlockKind.Code, BlockKind.Math, BlockKind.Table)

/** [s] as it is if it fits in [TITLE_CHARS]; otherwise up to the last word that fits (cut mid-word if one word is longer), and "…". */
fun shortTitle(s: String): String {
    if (s.length <= TITLE_CHARS) return s
    val space = s.lastIndexOf(' ', TITLE_CHARS)
    val head = if (space > 0) s.substring(0, space) else s.substring(0, TITLE_CHARS)
    return head.trimEnd { it in TITLE_TRIM } + "…"
}

/** Turns what was written in the note fields into a note; the store gives it an id and reads its tags. */
fun buildNote(space: SpaceId, title: String, body: String, type: NoteType = NoteType.Note): Note =
    Note(NoteId.new(), space, title.trim().ifEmpty { autoTitle(body) }, body.trimEnd(), type = type)

/** The title a note takes when none is written: its first heading, or the first line of its text ([noteTitleFrom]). */
fun autoTitle(body: String): String = noteTitleFrom(body)

/** The tags used in [space] by its tasks and notes (not templates), the most used first, as first written. */
fun tagsIn(space: SpaceId, tasks: List<Task>, notes: List<Note>): List<String> =
    (tasks.filter { it.space == space }.flatMap { it.tags } + notes.filter { it.space == space && !it.isTemplate }.flatMap { it.tags })
        .groupBy { it.lowercase() }.values
        .sortedByDescending { it.size }
        .map { it.first() }
