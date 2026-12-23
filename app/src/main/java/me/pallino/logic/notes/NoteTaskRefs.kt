package me.pallino.logic.notes

import me.pallino.data.TaskId

/*
 * A task in a note: a block of its own, never part of a list, written as a line that holds the task's id and nothing
 * else, "[[ts:<id>|Call Marco]]", and
 * drawn as the task itself (its box, title, date). The task is what it shows: done or not, its title, its day are the
 * task's. The title after "|" is a copy the task keeps up to date when it is renamed, never read back: it is there so
 * that the note reads well where the task isn't (an older Pallino, Obsidian, a search) and keeps its words if the task
 * goes. The same task can be in several notes. What leaves Pallino as Markdown (an export, a copy pasted in another app)
 * is the to-do it stands for, "- [ ] Call Marco" ([withRefsAsTodos]).
 */

/** What the line of a task in a note starts its link with: "[[ts:". */
const val TASK_REF_OPEN = "[[ts:"

/** A line that is a task: the task's [id], its [title] as the line holds it. */
data class TaskRef(val line: Int, val id: TaskId, val title: String)

/**
 * "[[ts:<id>|title]]" alone on its line, at its start: no list's mark, no indent. The title goes on to the last "]]"
 * ([refTitle] keeps that out of it).
 */
internal val taskRefLineRe = Regex("""^\[\[ts:([0-9A-Za-z_-]+)\|(.*)]][ \t]*$""")

/** [line] as a task's line, or null. */
fun taskRefOf(line: String, index: Int = 0): TaskRef? {
    if (TASK_REF_OPEN !in line) return null
    val m = taskRefLineRe.matchEntire(line) ?: return null
    return TaskRef(index, TaskId(m.groupValues[1]), m.groupValues[2])
}

/** The task lines of [body], in order; code blocks and tables hold none (what is written there stays as it is). */
fun taskRefs(body: String): List<TaskRef> {
    if (TASK_REF_OPEN !in body) return emptyList()
    val skip = structuredLines(body)
    return body.split('\n').mapIndexedNotNull { i, l -> if (i in skip) null else taskRefOf(l, i) }
}

/** A title as a task's line can hold it: on one line, without the "]]" that would end its link. */
fun refTitle(title: String): String =
    title.replace('\n', ' ').replace('\r', ' ').replace("]]", "] ]").trim().ifEmpty { "Untitled task" }

/** The line of task [id], titled [title]. */
fun taskRefLine(id: TaskId, title: String): String = "$TASK_REF_OPEN${id.value}|${refTitle(title)}]]"

/** [body] with [line] replaced by [with]. */
private fun replaceLine(body: String, line: Int, with: String): String {
    val lines = body.split('\n').toMutableList()
    if (line !in lines.indices) return body
    lines[line] = with
    return lines.joinToString("\n")
}

/** The to-do task line [ref] stands for: "- [ ] title", ticked when [done]. */
fun todoLine(ref: TaskRef, done: Boolean): String = "- [${if (done) "x" else " "}] ${ref.title}"

/**
 * [body] with each task line as the to-do it stands for, ticked when its task is done ([done]; null, a task not here:
 * unticked). What a note is outside Pallino: copied, exported as Markdown.
 */
fun withRefsAsTodos(body: String, done: (TaskId) -> Boolean?): String {
    val refs = taskRefs(body)
    if (refs.isEmpty()) return body
    val lines = body.split('\n').toMutableList()
    refs.forEach { lines[it.line] = todoLine(it, done(it.id) == true) }
    return lines.joinToString("\n")
}

/** [body] with the lines of task [id] titled [title]; as it was when it has none, or they say that already. */
fun withRefRetitled(body: String, id: TaskId, title: String): String {
    val refs = taskRefs(body).filter { it.id == id && it.title != refTitle(title) }
    if (refs.isEmpty()) return body
    val lines = body.split('\n').toMutableList()
    refs.forEach { lines[it.line] = taskRefLine(id, title) }
    return lines.joinToString("\n")
}

/** [body] without the lines of task [id]: its blocks taken off the note, the task staying. */
fun withoutRef(body: String, id: TaskId): String {
    val gone = taskRefs(body).filter { it.id == id }.map { it.line }.toSet()
    if (gone.isEmpty()) return body
    return body.split('\n').filterIndexed { i, _ -> i !in gone }.joinToString("\n")
}

/** [body] with the lines of task [id] as plain to-dos again (the task is gone), ticked when it was [done]. */
fun withRefUnlinked(body: String, id: TaskId, done: Boolean): String {
    val refs = taskRefs(body).filter { it.id == id }
    if (refs.isEmpty()) return body
    val lines = body.split('\n').toMutableList()
    refs.forEach { lines[it.line] = todoLine(it, done) }
    return lines.joinToString("\n")
}

/**
 * A line a task can be made from: its number, its [indent], its [words] without a list's mark or box, and whether it
 * was ticked ([done]).
 */
data class TaskLine(val line: Int, val indent: String, val words: String, val done: Boolean)

private val emptyItemRe = Regex("""^[ \t]*(?:[-*+]|\d{1,9}[.)])(?:[ \t]+\[[ xX]])?[ \t]*$""")

private val anyItemRe = Regex("""^([ \t]*)(?:[-*+]|\d{1,9}[.)])(?:[ \t]+\[([ xX])])?[ \t]+(.*)$""")

/**
 * The lines from [fromLine] to [toLine] of [body] that tasks can be made from: to-dos, list items and lines of
 * words, not headings, quotes, rules, code, tables, pictures or lines that are tasks already.
 */
fun taskLinesIn(body: String, fromLine: Int, toLine: Int): List<TaskLine> {
    val lines = body.split('\n')
    val skip = structuredLines(body)
    return (fromLine.coerceAtLeast(0)..toLine.coerceAtMost(lines.lastIndex)).mapNotNull { i ->
        val l = lines[i]
        if (i in skip || l.isBlank() || taskRefOf(l) != null) return@mapNotNull null
        if (headingLineRe.matches(l) || ruleLineRe.matches(l) || quoteLineRe.matches(l) || imageLineRe.matches(l)) return@mapNotNull null
        val item = anyItemRe.matchEntire(l)
        if (item != null) {
            val words = item.groupValues[3].trim()
            if (words.isEmpty()) null else TaskLine(i, item.groupValues[1], words, item.groupValues[2].isNotBlank())
        } else TaskLine(i, l.takeWhile { it == ' ' || it == '\t' }, l.trim(), false)
    }
}

/**
 * [body] with each line of [made] (a line's number → its task's id and title) as that task's block: a line of its own,
 * out of the list it was in, which goes on around it.
 */
fun withTaskLines(body: String, lines: List<TaskLine>, made: Map<Int, Pair<TaskId, String>>): String {
    var out = body
    lines.forEach { l -> made[l.line]?.let { (id, title) -> out = replaceLine(out, l.line, taskRefLine(id, title)) } }
    return out
}

private val refInLineRe = Regex("""\[\[ts:[0-9A-Za-z_-]+\|(.*?)]]""")
private val refOpenRe = Regex("""\[\[ts:[0-9A-Za-z_-]+\|""")
private val refLineOpenRe = Regex("""^\[\[ts:[0-9A-Za-z_-]+\|""")

/**
 * A piece of a note's text, copied, with its task lines as to-dos ([withRefsAsTodos]) and what is left of one cut in
 * the middle without its id: a line that starts like one, a to-do; a link to a task in a line, its title; a link's
 * opening, nothing.
 */
fun refsAsTodosIn(piece: String, done: (TaskId) -> Boolean?): String {
    if (TASK_REF_OPEN !in piece) return piece
    return piece.split('\n').joinToString("\n") { l ->
        when {
            TASK_REF_OPEN !in l -> l
            taskRefOf(l) != null -> withRefsAsTodos(l, done)
            else -> l.replace(refLineOpenRe, "- [ ] ")
                .replace(refInLineRe) { m -> m.groupValues[1] }
                .replace(refOpenRe, "")
        }
    }
}

/**
 * [body] with the block of task [id], titled [title], on the line of place [at]: that line when it is empty (or a
 * list's item with nothing written), else a line of its own under it. The text, and the place right after the block.
 */
fun withTaskBlockAt(body: String, at: Int, id: TaskId, title: String): Pair<String, Int> {
    val a = at.coerceIn(0, body.length)
    val start = body.lastIndexOf('\n', a - 1) + 1
    val end = body.indexOf('\n', a).let { if (it < 0) body.length else it }
    val line = body.substring(start, end)
    val block = taskRefLine(id, title)
    // an empty line, or a list's item with nothing written yet ("- ", "- [ ] "): the block takes it
    return if (line.isBlank() || emptyItemRe.matches(line)) body.replaceRange(start, end, block) to start + block.length
    else {
        val gap = if (body.isEmpty()) "" else "\n"
        body.substring(0, end) + gap + block + body.substring(end) to end + gap.length + block.length
    }
}

/**
 * Where the cursor goes from place [at] of [text] when that is on a task's line, or a picture's, which is drawn whole
 * and has nothing written in it: to the end of the line over it, when it was at the line's start and that line is words; else to the
 * start of the first line under it that is neither, a new empty one when the text ends there. The text (with that
 * line) and the place; null when [at] isn't on such a line.
 */
fun caretOffTaskLines(text: String, at: Int): Pair<String, Int>? {
    val a = at.coerceIn(0, text.length)
    fun startOf(i: Int) = text.lastIndexOf('\n', i - 1) + 1
    fun endOf(i: Int) = text.indexOf('\n', i).let { if (it < 0) text.length else it }
    fun whole(from: Int, to: Int): Boolean {
        val line = text.substring(from, to)
        // in a code block a picture's line is code
        return taskRefOf(line) != null || imageLineRe.matches(line) && LiveMarkdown.lineOf(text, from) !in fencedLines(text, openEnded = true)
    }
    val start = startOf(a)
    var end = endOf(a)
    if (!whole(start, end)) return null
    if (a == start && start > 0 && !whole(startOf(start - 1), start - 1)) return text to start - 1
    while (true) {
        if (end == text.length) return text + "\n" to text.length + 1
        val next = end + 1
        val nextEnd = endOf(next)
        if (!whole(next, nextEnd)) return text to next
        end = nextEnd
    }
}
