package com.gabriele.pallino.logic

import com.gabriele.pallino.data.settings.DayParts
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.logic.notes.LinkedTasks
import com.gabriele.pallino.logic.notes.hasAutoTitle
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown

/**
 * The Markdown subset notes understand: # heading, - list, 1. list, - [ ] to-do, > quote,
 * **bold**, *italic*, _underline_, ==highlight==, plus #tags anywhere in the title or text.
 * Written by hand, no library: it is small and Pallino's syntax differs from Markdown in places (_ underlines).
 */
enum class BlockKind { H1, H2, Todo, Bullet, Numbered, Quote, Paragraph }

/** [marker] is the number for a numbered item ("3."); [level] is 1 for a list item indented under the one above. */
data class Block(val kind: BlockKind, val text: String, val line: Int, val done: Boolean = false, val marker: String = "", val level: Int = 0)

/** Plain text of a line for a task title: no Markdown marks. */
fun plainText(s: String) = s.replace("**", "").replace("==", "")
    .replace(italicRe) { it.value.substring(1, it.value.length - 1) }
    .replace(underlineRe) { it.value.substring(1, it.value.length - 1) }
    .trim()

/** *italic*: only around words, so "2*3*4" and "**" stay as they are. */
internal const val ITALIC = """(?<![\p{L}\p{N}*])\*(?![\s*])[^*\n]+(?<![\s*])\*(?![\p{L}\p{N}*])"""

/** _underline_: only around words, so snake_case stays as it is. */
internal const val UNDERLINE = """(?<![\p{L}\p{N}_])_(?![\s_])[^_\n]+(?<![\s_])_(?![\p{L}\p{N}_])"""

private val italicRe = Regex(ITALIC)
private val underlineRe = Regex(UNDERLINE)

/** Version 0.5 linked to-dos with a "^12" at the end of the line; this takes those markers out. */
fun stripLinkMarkers(body: String): String = body.split('\n').joinToString("\n") { it.replace(Regex("\\s*\\^\\d+\\s*$"), "") }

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
    note.body.split('\n').forEach { line ->
        if (line.isBlank()) return@forEach
        val todo = todoRe.matchEntire(line)
        val item = todo != null || bulletRe.matches(line) || numberedRe.matches(line)
        val sub = item && levelOf(line) == 1
        val text = when {
            todo != null -> if (todo.groupValues[1] == " ") todo.groupValues[2] else null
            headingRe.matches(line) -> null
            else -> {
                val content = bulletRe.matchEntire(line)?.groupValues?.get(1)
                    ?: numberedRe.matchEntire(line)?.groupValues?.get(2)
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
            return@forEach
        }
        out += Proposed(task, if (sub) parent else null, under = if (sub) under else null)
        if (!sub) { parent = out.lastIndex; under = null }
    }
    return out
}

private val todoRe = Regex("^\\s*[-*] \\[( |x|X)]\\s?(.*)$")
private val headingRe = Regex("^(#{1,3})\\s+(.*)$")
private val bulletRe = Regex("^\\s*[-*]\\s+(.*)$")
private val numberedRe = Regex("^\\s*(\\d+)\\.\\s+(.*)$")
private val quoteRe = Regex("^>\\s?(.*)$")

/** One level of nesting: a list item with two spaces (or a tab) before it is under the item above. */
private fun levelOf(line: String): Int {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return if ('\t' in indent || indent.length >= 2) 1 else 0
}

/** Hide Markdown comments while keeping line numbers stable for tappable to-dos. */
fun withoutMarkdownComments(body: String): String = Regex("<!--[\\s\\S]*?-->").replace(body) { match ->
    match.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
}

fun parseBlocks(body: String): List<Block> = withoutMarkdownComments(body).split('\n').mapIndexedNotNull { i, l ->
    if (l.isBlank()) return@mapIndexedNotNull null
    headingRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(if (it.groupValues[1].length == 1) BlockKind.H1 else BlockKind.H2, it.groupValues[2], i)
    }
    todoRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x", level = levelOf(l))
    }
    bulletRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Bullet, it.groupValues[1], i, level = levelOf(l)) }
    numberedRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Numbered, it.groupValues[2], i, marker = it.groupValues[1] + ".", level = levelOf(l))
    }
    quoteRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Quote, it.groupValues[1], i) }
    Block(BlockKind.Paragraph, l, i)
}

private const val TAG = "(?<![\\w#&/])#[\\p{L}\\p{N}_-]+"
private val tagRe = Regex(TAG)
private val tagOnlyLineRe = Regex("^\\s*($TAG\\s*)+$")

/** "#thesis #research" → [thesis, research]; "# Heading" is not a tag. */
fun noteTags(text: String): List<String> =
    tagRe.findAll(text).map { it.value.drop(1) }.distinctBy { it.lowercase() }.toList()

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
    val text = if (note.type == NoteType.Bookmark) BookmarkMarkdown.notes(note.body) else note.body
    val title = if (note.type == NoteType.Bookmark && hasAutoTitle(note)) "" else note.title
    val written = noteTags(title + " " + text).map { it.lowercase() }.toSet()
    val missing = note.tags.filter { writable(it) && it.lowercase() !in written }
    if (missing.isEmpty()) return note
    val line = missing.joinToString(" ") { "#$it" }
    return if (note.type == NoteType.List) note.copy(title = (note.title.trimEnd() + " " + line).trim())
    else note.copy(body = if (note.body.isBlank()) line else note.body.trimEnd() + "\n\n" + line)
}

private val projectRe = Regex(TaskParse.PROJECT_RE)

/** The first &project written in a note ("&thesis"), as typed. */
fun noteProjectToken(text: String): String? = projectRe.find(text)?.groupValues?.get(1)

/** Spaces left by a word taken out of [line] collapse, but not the indent of a list item. */
private fun tidy(line: String): String {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return indent + line.drop(indent.length).replace(Regex("[ \\t]{2,}"), " ").trimEnd()
}

/** The text with its &project words taken out, once the note has moved into the project. */
fun stripProjects(text: String): String = text.split('\n')
    .joinToString("\n") { tidy(projectRe.replace(it, "")) }
    .trim()

/** A line made only of tags, which cards show as chips instead of text. */
fun isTagLine(line: String) = tagOnlyLineRe.matches(line)

/**
 * The text with its #tags taken out, for a title taken from it: lines that were only tags disappear, and so do list
 * items that were only tags.
 */
fun stripTags(text: String): String = text.split('\n')
    .filterNot { isTagLine(it) }
    .mapNotNull { l ->
        val s = tidy(tagRe.replace(l, ""))
        s.takeUnless { it != l.trimEnd() && emptyItemRe.matches(it) }
    }
    .joinToString("\n")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/** A list item with nothing in it: "- ", "- [ ]". */
private val emptyItemRe = Regex("^\\s*[-*]( \\[[ xX]])?\\s*$")

/** What the note uses, for the feedback chips. */
class NoteStats(body: String) {
    private val lines = body.split('\n')
    val todos = lines.count { todoRe.matches(it) }
    val todosOpen = lines.count { todoRe.matches(it) && it.contains("[ ]") }
    val hasHeading = lines.any { headingRe.matches(it) }
}

data class Seg(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlight: Boolean = false,
    val tag: Boolean = false,
)

private val inlineRe = Regex("""\*\*[^*]+\*\*|==[^=]+==|$TAG|$ITALIC|$UNDERLINE""")

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    inlineRe.findAll(s).forEach { m ->
        if (m.range.first > last) out += Seg(s.substring(last, m.range.first))
        val v = m.value
        out += when {
            v.startsWith("**") -> Seg(v.substring(2, v.length - 2), bold = true)
            v.startsWith("==") -> Seg(v.substring(2, v.length - 2), highlight = true)
            v.startsWith("#") -> Seg(v, tag = true)
            v.startsWith("*") -> Seg(v.substring(1, v.length - 1), italic = true)
            else -> Seg(v.substring(1, v.length - 1), underline = true)
        }
        last = m.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}

/** Flips "- [ ]" ↔ "- [x]" on one line of the body. */
fun toggleTodoLine(body: String, line: Int): String {
    val ls = body.split('\n').toMutableList()
    if (line !in ls.indices) return body
    val m = Regex("\\[( |x|X)]").find(ls[line]) ?: return body
    ls[line] = ls[line].replaceRange(m.range, if (m.groupValues[1] == " ") "[x]" else "[ ]")
    return ls.joinToString("\n")
}

private val todoPrefixRe = Regex("^(\\s*)([-*]) \\[[ xX]]\\s?(.*)$")
private val bulletPrefixRe = Regex("^(\\s*)([-*]) (.*)$")
private val numberPrefixRe = Regex("^(\\s*)(\\d+)\\. (.*)$")

/**
 * Keeps lists going: when Enter is pressed at the end of a to-do, bullet or numbered line that has
 * text, the new line starts with the same marker. Enter on an empty item removes the marker and ends the list.
 */
fun continueLists(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val o = old.text
    val n = new.text
    if (n.length != o.length + 1 || !new.selection.collapsed) return new
    val c = new.selection.start
    if (c == 0 || n[c - 1] != '\n' || n.removeRange(c - 1, c) != o) return new
    val lineStart = if (c < 2) 0 else n.lastIndexOf('\n', c - 2) + 1
    val line = n.substring(lineStart, c - 1)
    val (prefix, content) = todoPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[3] }
        ?: bulletPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3] }
        ?: numberPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2].toInt() + 1}. " to it.groupValues[3] }
        ?: return new
    return if (content.isBlank()) {
        val out = n.substring(0, lineStart) + n.substring(c)
        TextFieldValue(out, TextRange(lineStart))
    } else {
        val out = n.substring(0, c) + prefix + n.substring(c)
        TextFieldValue(out, TextRange(c + prefix.length))
    }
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
    val blocks = parseBlocks(stripProjects(stripTags(body)))
    fun words(b: Block) = plainText(b.text).replace(Regex("\\s+"), " ").trimEnd { it in TITLE_TRIM }.takeIf { it.isNotBlank() }
    blocks.filter { it.kind == BlockKind.H1 }.firstNotNullOfOrNull(::words)?.let { return it }
    return blocks.firstNotNullOfOrNull(::words)?.let(::shortTitle) ?: "New note"
}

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

/** A list's items are all ticks ("- [ ] milk") or all dots ("- milk"). */
enum class ListStyle { Checks, Bullets }

/** One item of a list: its text, whether it is ticked (ticks only), and its [level] (1: under the item above). */
data class ListItem(val text: String, val done: Boolean = false, val level: Int = 0)

/** A list's style, read from its text: ticks if any item has one, and for an empty list. */
fun listStyle(body: String): ListStyle =
    if (body.isBlank() || body.split('\n').any { todoRe.matches(it) }) ListStyle.Checks else ListStyle.Bullets

/** A list's text as items: every line is one, without its Markdown mark; the first can't be indented. */
fun listItems(body: String): List<ListItem> =
    parseBlocks(body).mapIndexed { i, b -> ListItem(b.text.trim(), b.done, if (i == 0) 0 else b.level) }

/** Items back to the list's text, in its [style]: "- [ ] milk" or "- milk", two spaces before an indented one. */
fun listBody(items: List<ListItem>, style: ListStyle): String =
    items.filter { it.text.isNotBlank() }.mapIndexed { i, it ->
        val mark = if (style == ListStyle.Checks) "- [${if (it.done) "x" else " "}] " else "- "
        "  ".repeat(if (i == 0) 0 else it.level.coerceIn(0, 1)) + mark + it.text.trim()
    }.joinToString("\n")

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
