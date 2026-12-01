package com.gabriele.pallino.logic

import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.withPlainLineEnds
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.notes.Block
import com.gabriele.pallino.logic.notes.LinkedTasks
import com.gabriele.pallino.logic.notes.TAG
import com.gabriele.pallino.logic.notes.bulletLineRe
import com.gabriele.pallino.logic.notes.MarkdownText
import com.gabriele.pallino.logic.notes.structuredLines
import com.gabriele.pallino.logic.notes.headingLineRe
import com.gabriele.pallino.logic.notes.inlinePlainText
import com.gabriele.pallino.logic.notes.listLevel
import com.gabriele.pallino.logic.notes.numberedLineRe
import com.gabriele.pallino.logic.notes.parseBlocks
import com.gabriele.pallino.logic.notes.proseOnly
import com.gabriele.pallino.logic.notes.quoteLineRe
import com.gabriele.pallino.logic.notes.replaceInProse
import com.gabriele.pallino.logic.notes.todoLineRe
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.logic.notes.writtenTitle
import com.gabriele.pallino.logic.notes.writtenText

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
typealias Proposed = com.gabriele.pallino.data.tasks.Proposed

/**
 * Tasks the note suggests, for "Extract tasks": every open to-do, plus list items and lines that mention a date or a
 * priority ("Call Luca tomorrow", "- book the room !!"); in a list, every open item. An item under another one becomes
 * its subtask, when that one is proposed too. Runs on the phone with the task language.
 */
fun extractTasks(note: Note, existing: List<Task>, places: List<String> = emptyList(), dayParts: DayParts = DayParts(), now: java.time.LocalDateTime = java.time.LocalDateTime.now()): List<Proposed> {
    if (note.isTemplate) return emptyList()
    val linked = LinkedTasks(note, existing) { it.lowercase() }
    val seen = mutableSetOf<String>()
    val out = mutableListOf<Proposed>()
    // the last top item proposed, for the items under it; or the note's task it already is
    var parent: Int? = null
    var under: Task? = null
    val code = structuredLines(note.body)
    // a bookmark's first lines are what the site says, not the user's
    val from = if (note.type == NoteType.Bookmark) BookmarkMarkdown.notesLine(note.body) else 0
    note.body.split('\n').forEachIndexed { i, line ->
        // a code block's lines are code, a table's are cells: not things to do
        if (line.isBlank() || i in code || i < from) return@forEachIndexed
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
                val p = TaskParse(content, places, now = now, dayParts = dayParts)
                if (note.type == NoteType.List || p.dateSet || p.prio != null || p.deadlineSet) content else null
            }
        }
        // the line as written is the task's words in the note
        val words = line.trim()
        val parsed = text?.let(::plainText)?.takeIf { it.isNotBlank() }?.let { TaskParse(it, places, now = now, dayParts = dayParts) }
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
 * and kept them apart: the ones its title and text don't mention go back, on a last line of a note's text, or at the
 * end of a list's title (a line of a list would be one more item).
 */
fun withTagsWritten(note: Note): Note {
    val written = noteTags(note.writtenTitle + " " + note.writtenText).map { it.lowercase() }.toSet()
    val missing = note.tags.filter { writable(it) && it.lowercase() !in written }
    if (missing.isEmpty()) return note
    val line = missing.joinToString(" ") { "#$it" }
    return if (note.type == NoteType.List) note.copy(title = (note.title.trimEnd() + " " + line).trim())
    else note.copy(body = if (note.body.isBlank()) line else note.body.trimEnd() + "\n\n" + line)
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
    fun words(b: Block) = plainText(b.text).replace(SPACES, " ").trimEnd { it in TITLE_TRIM }.takeIf { it.isNotBlank() }
    blocks.filter { it.kind == BlockKind.H1 }.firstNotNullOfOrNull(::words)?.let { return it }
    return blocks.firstNotNullOfOrNull(::words)?.let(::shortTitle) ?: "New note"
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
    Note(NoteId.new(), space, title.trim().ifEmpty { autoTitle(type, body) }, body.trimEnd(), type = type)

/** The title a note takes when none is written: a list's items, or the first line of a text. */
fun autoTitle(type: NoteType, body: String): String = when (type) {
    NoteType.List -> listTitleFrom(body)
    NoteType.Bookmark -> BookmarkMarkdown.read(body)?.title ?: "New bookmark"
    else -> noteTitleFrom(body)
}

// ---------- lists: a note of type List, written one item per row ----------

/** A list's items are all ticks ("- [ ] milk"), all dots ("- milk") or all numbered ("1. milk"). */
enum class ListStyle { Checks, Bullets, Numbers }

/** One item of a list: its text, whether it is ticked (ticks only), and its [level] (1: under the item above). */
data class ListItem(val text: String, val done: Boolean = false, val level: Int = 0)

/** A list's style, read from its text: ticks if any item has one, and for an empty list; numbers if its first has one. */
fun listStyle(body: String): ListStyle = when {
    body.isBlank() || body.split('\n').any { todoLineRe.matches(it) } -> ListStyle.Checks
    body.split('\n').firstOrNull { it.isNotBlank() }?.let { numberedLineRe.matches(it) } == true -> ListStyle.Numbers
    else -> ListStyle.Bullets
}

/** A list's text as items: every line is one, without its Markdown mark; the first can't be indented. */
fun listItems(body: String): List<ListItem> =
    parseBlocks(body, perLine = true).mapIndexed { i, b -> ListItem(b.text.trim(), b.done, if (i == 0) 0 else b.level) }

/**
 * Items back to the list's text, in its [style]: "- [ ] milk", "- milk" or "1. milk", two spaces before an indented
 * one (three under a number, as Markdown has it).
 */
fun listBody(items: List<ListItem>, style: ListStyle): String {
    val kept = items.filter { it.text.isNotBlank() }
    val levels = kept.mapIndexed { i, it -> if (i == 0) 0 else it.level.coerceIn(0, 1) }
    val numbers = listNumbers(levels)
    return kept.mapIndexed { i, it ->
        when (style) {
            ListStyle.Checks -> "  ".repeat(levels[i]) + "- [${if (it.done) "x" else " "}] "
            ListStyle.Bullets -> "  ".repeat(levels[i]) + "- "
            ListStyle.Numbers -> "   ".repeat(levels[i]) + "${numbers[i]}. "
        } + it.text.trim()
    }.joinToString("\n")
}

/** The number each item of a numbered list shows, by its level: 1, 2, 3… and again from 1 under each item. */
fun listNumbers(levels: List<Int>): List<Int> {
    var top = 0
    var under = 0
    return levels.map { level ->
        if (level == 0) {
            under = 0
            ++top
        } else ++under
    }
}

/** Items in groups: an item with the sub-items under it. */
private fun groups(items: List<ListItem>): List<List<ListItem>> = buildList<MutableList<ListItem>> {
    items.forEach { if (it.level == 0 || isEmpty()) add(mutableListOf(it)) else last().add(it) }
}

/**
 * A list with its ticked items at the bottom, each in the order it had: an item goes down with its sub-items, a
 * sub-item goes down within its group.
 */
fun sinkDone(body: String): String {
    val sorted = groups(listItems(body))
        .map { g -> listOf(g.first()) + g.drop(1).sortedBy { it.done } }
        .sortedBy { it.first().done }
    return listBody(sorted.flatten(), listStyle(body))
}

/** A list without its ticked items: an item goes with its sub-items. */
fun clearDone(body: String): String {
    val kept = groups(listItems(body)).filterNot { it.first().done }.flatMap { g -> listOf(g.first()) + g.drop(1).filterNot { it.done } }
    return listBody(kept, listStyle(body))
}

/** A title for a list left without one: its top items, separated by commas, shortened like any title ("milk, bread, eggs"). */
fun listTitleFrom(body: String): String {
    val names = listItems(stripProjects(stripTags(body))).filter { it.level == 0 }.map { plainText(it.text) }.filter { it.isNotBlank() }
    return if (names.isEmpty()) "New list" else shortTitle(names.joinToString(", "))
}

/** The tags used in [space] by its tasks and notes (not templates), the most used first, as first written. */
fun tagsIn(space: SpaceId, tasks: List<Task>, notes: List<Note>): List<String> =
    (tasks.filter { it.space == space }.flatMap { it.tags } + notes.filter { it.space == space && !it.isTemplate }.flatMap { it.tags })
        .groupBy { it.lowercase() }.values
        .sortedByDescending { it.size }
        .map { it.first() }
