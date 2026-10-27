package com.gabriele.taskapp.logic

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Task

/**
 * The Markdown subset notes understand: # heading, - list, 1. list, - [ ] to-do, > quote,
 * **bold**, *italic*, _underline_, ==highlight==, plus #tags anywhere in the title or text.
 * Written by hand, no library: it is small and Pallino's syntax differs from Markdown in places (_ underlines).
 */
enum class BlockKind { H1, H2, Todo, Bullet, Numbered, Quote, Paragraph }

/** [marker] is the number for a numbered item ("3."). */
data class Block(val kind: BlockKind, val text: String, val line: Int, val done: Boolean = false, val marker: String = "")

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

/**
 * Tasks the note suggests, for "Extract tasks": every open to-do, plus list items and lines that mention
 * a date or a priority ("Call Luca tomorrow", "- book the room !!"). Runs on the phone with the task
 * language; the remote AI can do a smarter job later behind the same button.
 */
fun extractTasks(note: Note, existing: List<Task>, places: List<String> = emptyList()): List<Task> {
    val known = existing.filter { it.noteId == note.id }.map { it.title.lowercase() }.toSet()
    return note.body.split('\n').mapNotNull { line ->
        val todo = todoRe.matchEntire(line)
        val text = when {
            todo != null -> if (todo.groupValues[1] == " ") todo.groupValues[2] else null
            headingRe.matches(line) -> null
            else -> {
                val content = bulletRe.matchEntire(line)?.groupValues?.get(1)
                    ?: numberedRe.matchEntire(line)?.groupValues?.get(2)
                    ?: line
                val p = TaskParse(content, places)
                if (p.dateSet || p.prio != null || p.deadlineWord != null) content else null
            }
        }
        text?.let(::plainText)?.takeIf { it.isNotBlank() }?.let { TaskParse(it, places).toTask(note.space).copy(noteId = note.id) }
    }.filter { it.title.lowercase() !in known }.distinctBy { it.title.lowercase() }
}

private val todoRe = Regex("^\\s*[-*] \\[( |x|X)]\\s?(.*)$")
private val headingRe = Regex("^(#{1,3})\\s+(.*)$")
private val bulletRe = Regex("^\\s*[-*]\\s+(.*)$")
private val numberedRe = Regex("^\\s*(\\d+)\\.\\s+(.*)$")
private val quoteRe = Regex("^>\\s?(.*)$")

fun parseBlocks(body: String): List<Block> = body.split('\n').mapIndexedNotNull { i, l ->
    if (l.isBlank()) return@mapIndexedNotNull null
    headingRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(if (it.groupValues[1].length == 1) BlockKind.H1 else BlockKind.H2, it.groupValues[2], i)
    }
    todoRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Todo, it.groupValues[2], i, done = it.groupValues[1].lowercase() == "x")
    }
    bulletRe.matchEntire(l)?.let { return@mapIndexedNotNull Block(BlockKind.Bullet, it.groupValues[1], i) }
    numberedRe.matchEntire(l)?.let {
        return@mapIndexedNotNull Block(BlockKind.Numbered, it.groupValues[2], i, marker = it.groupValues[1] + ".")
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

private val projectRe = Regex(TaskParse.PROJECT_RE)

/** The first &project written in a note ("&thesis"), as typed. */
fun noteProjectToken(text: String): String? = projectRe.find(text)?.groupValues?.get(1)

/** The text with its &project words taken out, once the note has moved into the project. */
fun stripProjects(text: String): String = text.split('\n')
    .joinToString("\n") { projectRe.replace(it, "").replace(Regex("[ \\t]{2,}"), " ").trimEnd() }
    .trim()

/** A line made only of tags, which cards show as chips instead of text. */
fun isTagLine(line: String) = tagOnlyLineRe.matches(line)

/**
 * The text with its #tags taken out, for moving tags under the note: lines that were only tags disappear, and so do
 * to-dos (list items) that were only tags.
 */
fun stripTags(text: String): String = text.split('\n')
    .filterNot { isTagLine(it) }
    .mapNotNull { l ->
        val s = tagRe.replace(l, "").replace(Regex("[ \\t]{2,}"), " ").trimEnd()
        s.takeUnless { it != l.trimEnd() && emptyTodoRe.matches(it) }
    }
    .joinToString("\n")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

private val emptyTodoRe = Regex("^\\s*[-*] \\[[ xX]]\\s*$")

// ---------- lists: a note made only of to-dos, written one item per line ----------

/** One item of a list: its text, and whether it is ticked. */
data class ListItem(val text: String, val done: Boolean = false)

/** A note is a list when its text is only to-dos, at least one (lines of #tags aside). */
fun isList(body: String): Boolean {
    val lines = body.split('\n').filter { it.isNotBlank() && !isTagLine(it) }
    return lines.isNotEmpty() && lines.all { todoRe.matches(it) }
}

/** The text as list items: to-dos keep their tick; any other line is an open item, without its Markdown mark. */
fun listItems(body: String): List<ListItem> = parseBlocks(body).map { ListItem(it.text.trim(), it.done) }

/** List items back to text, one "- [ ]" per item; empty items are dropped. */
fun listBody(items: List<ListItem>): String =
    items.filter { it.text.isNotBlank() }.joinToString("\n") { "- [${if (it.done) "x" else " "}] ${it.text.trim()}" }

/** A title for a list left without one: its items, separated by commas, shortened like any title ("milk, bread, eggs"). */
fun listTitleFrom(body: String): String {
    val names = listItems(stripProjects(stripTags(body))).map { plainText(it.text) }.filter { it.isNotBlank() }
    return if (names.isEmpty()) "New list" else shortTitle(names.joinToString(", "))
}

/** The title a note takes when none is written: a list's items, or the first line of other notes. */
fun autoTitle(body: String): String = if (isList(body)) listTitleFrom(body) else noteTitleFrom(body)

private fun isDoneTodo(line: String) = todoRe.matchEntire(line)?.groupValues?.get(1)?.let { it != " " } ?: false

/** A list with its ticked items moved to the bottom, each group in the order it had. */
fun sinkDone(body: String): String {
    val (done, rest) = body.split('\n').partition(::isDoneTodo)
    return (rest + done).joinToString("\n")
}

/** A list without its ticked items. */
fun clearDone(body: String): String = body.split('\n').filterNot(::isDoneTodo).joinToString("\n")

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
 * A title for a note whose title was left empty: its first line, without Markdown, #tags or &project, shortened
 * by [shortTitle]; "New note" when there is no text.
 */
fun noteTitleFrom(body: String): String {
    val first = parseBlocks(stripProjects(stripTags(body)))
        .firstNotNullOfOrNull { b -> plainText(b.text).replace(Regex("\\s+"), " ").trimEnd { it in TITLE_TRIM }.takeIf { it.isNotBlank() } }
    return first?.let(::shortTitle) ?: "New note"
}

/** [s] as it is if it fits in [TITLE_CHARS]; otherwise up to the last word that fits (cut mid-word if one word is longer), and "…". */
fun shortTitle(s: String): String {
    if (s.length <= TITLE_CHARS) return s
    val space = s.lastIndexOf(' ', TITLE_CHARS)
    val head = if (space > 0) s.substring(0, space) else s.substring(0, TITLE_CHARS)
    return head.trimEnd { it in TITLE_TRIM } + "…"
}

/** Turns what was written in the note fields into a note; the store gives it an id and moves its tags. */
fun buildNote(space: Int, title: String, body: String): Note =
    Note("", space, title.trim().ifEmpty { autoTitle(body) }, body.trimEnd())
