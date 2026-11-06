package com.gabriele.pallino.logic

import com.gabriele.pallino.data.settings.DayParts
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
import com.gabriele.pallino.logic.notes.fencedLines
import com.gabriele.pallino.logic.notes.footnoteDefRe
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
import com.gabriele.pallino.logic.notes.hasAutoTitle
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown

/** Plain text of a line for a task title: no Markdown marks, a link's words. */
fun plainText(s: String) = inlinePlainText(s).trim()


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
                    ?: footnoteDefRe.matchEntire(line)?.groupValues?.get(2)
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
fun noteProjectToken(text: String): String? = projectRe.find(proseOnly(text))?.groupValues?.get(1)

/** Spaces left by a word taken out of [line] collapse, but not the indent of a list item. */
private fun tidy(line: String): String {
    val indent = line.takeWhile { it == ' ' || it == '\t' }
    return indent + line.drop(indent.length).replace(Regex("[ \\t]{2,}"), " ").trimEnd()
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
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/** A list item with nothing in it: "- ", "- [ ]". */
private val emptyItemRe = Regex("^\\s*[-*+]( \\[[ xX]])?\\s*$")

/** What the note uses, for the feedback chips. */
class NoteStats(body: String) {
    // a "- [ ]" or a "# " in a code block is code
    private val lines = fencedLines(body).let { code -> body.split('\n').filterIndexed { i, _ -> i !in code } }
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

private val todoPrefixRe = Regex("^(\\s*)([-*+]) \\[[ xX]]\\s?(.*)$")
private val quotePrefixRe = Regex("^(\\s*(?:>[ \\t]?)+)(.*)$")
private val bulletPrefixRe = Regex("^(\\s*)([-*+]) (.*)$")
private val numberPrefixRe = Regex("^(\\s*)(\\d+)([.)]) (.*)$")

/**
 * Keeps lists and quotes going: when Enter is pressed at the end of a to-do, bullet, numbered or quote line that has
 * text, the new line starts with the same marker ("> " in a callout too). Enter on an empty item removes the marker
 * and ends the list; an empty quote line ends the quote with an empty line after it.
 */
fun continueLists(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val o = old.text
    val n = new.text
    if (n.length != o.length + 1 || !new.selection.collapsed) return new
    val c = new.selection.start
    if (c == 0 || n[c - 1] != '\n' || n.removeRange(c - 1, c) != o) return new
    val lineStart = if (c < 2) 0 else n.lastIndexOf('\n', c - 2) + 1
    // in a code block, being written too, Enter is only a new line
    if (n.substring(0, lineStart).count { it == '\n' } in fencedLines(n, openEnded = true)) return new
    val line = n.substring(lineStart, c - 1)
    val (prefix, content) = todoPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[3] }
        ?: bulletPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3] }
        ?: numberPrefixRe.matchEntire(line)?.let { "${it.groupValues[1]}${(it.groupValues[2].toIntOrNull() ?: 0) + 1}${it.groupValues[3]} " to it.groupValues[4] }
        // a quote, a callout too, goes on with its ">"
        ?: quotePrefixRe.matchEntire(line)?.let { it.groupValues[1].trimEnd().let { marks -> "$marks " } to it.groupValues[2] }
        ?: return new
    return if (content.isBlank()) {
        // a quote ends with an empty line: the words written next, right under it, would still be part of it
        val gap = if (quotePrefixRe.matches(line) && !bulletPrefixRe.matches(line)) "\n" else ""
        val out = n.substring(0, lineStart) + gap + n.substring(c)
        TextFieldValue(out, TextRange(lineStart + gap.length))
    } else {
        val out = n.substring(0, c) + prefix + n.substring(c)
        TextFieldValue(out, TextRange(c + prefix.length))
    }
}

/** [new] with the line ends pasted from Windows made plain, its selection where it was. */
private fun plainLineEnds(new: TextFieldValue): TextFieldValue {
    if ('\r' !in new.text) return new
    fun place(i: Int) = new.text.take(i).withPlainLineEnds().length
    return TextFieldValue(new.text.withPlainLineEnds(), TextRange(place(new.selection.start), place(new.selection.end)))
}

/** What a note's text field keeps of a change: plain line ends, [linkPasted] and [continueLists]. */
fun noteTextTyped(old: TextFieldValue, new: TextFieldValue): TextFieldValue = continueLists(old, linkPasted(old, plainLineEnds(new)))

/**
 * A web address pasted over selected words links them: "the docs" selected, "https://…" pasted, and the text has
 * "[the docs](https://…)", with the cursor after it. Anything else typed or pasted stays as it is.
 */
fun linkPasted(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    if (old.selection.collapsed || !new.selection.collapsed) return new
    val before = old.text.substring(0, old.selection.min)
    val after = old.text.substring(old.selection.max)
    val n = new.text
    if (n.length <= before.length + after.length || !n.startsWith(before) || !n.endsWith(after)) return new
    val pasted = n.substring(before.length, n.length - after.length).trim()
    val words = old.text.substring(old.selection.min, old.selection.max)
    if (!pastedAddressRe.matches(pasted) || words.isBlank() || '\n' in words) return new
    val link = "[" + words.replace("[", "\\[").replace("]", "\\]") + "](" + pasted + ")"
    return TextFieldValue(before + link + after, TextRange(before.length + link.length))
}

private val pastedAddressRe = Regex("""(?i)(?:https?://|www\.)[^\s()<>]+""")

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
    fun words(b: Block) = plainText(b.text).replace(Regex("\\s+"), " ").trimEnd { it in TITLE_TRIM }.takeIf { it.isNotBlank() }
    blocks.filter { it.kind == BlockKind.H1 }.firstNotNullOfOrNull(::words)?.let { return it }
    return blocks.firstNotNullOfOrNull(::words)?.let(::shortTitle) ?: "New note"
}

/** Code, a formula, a table or a footnote isn't what a title is taken from. */
private val notTitles = setOf(BlockKind.Code, BlockKind.Math, BlockKind.Table, BlockKind.Footnote)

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
    if (body.isBlank() || body.split('\n').any { todoLineRe.matches(it) }) ListStyle.Checks else ListStyle.Bullets

/** A list's text as items: every line is one, without its Markdown mark; the first can't be indented. */
fun listItems(body: String): List<ListItem> =
    parseBlocks(body, perLine = true).mapIndexed { i, b -> ListItem(b.text.trim(), b.done, if (i == 0) 0 else b.level) }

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
