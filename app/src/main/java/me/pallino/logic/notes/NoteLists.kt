package me.pallino.logic.notes

/**
 * A list written in a note: lines one after the other that are its items ("- milk", "1. milk", "- [ ] milk"), each
 * with the items under it and the lines that go on with its words (indented, not items themselves). A blank line, a
 * line that is not an item, or a code block ends it. [items] are in the order they are written; [start] and [end]
 * (not included) are where it is in the text, without the line break after it.
 *
 * [markStart]: where the line right above it starts when that line is [DONE_LAST], which keeps its ticked items at the
 * bottom (null without it). A comment, it isn't seen in the preview, nor by GitHub, Obsidian or older Pallinos.
 */
data class NoteList(
    val start: Int, val end: Int, val firstLine: Int, val items: List<NoteListItem>, val markStart: Int? = null,
) {
    /** Its ticked items go to the bottom by themselves ([DONE_LAST] above it). */
    val doneLast: Boolean get() = markStart != null

    /** The to-dos among its items, at any depth, and how many of them are ticked. */
    val todos: Int get() = items.count { it.todo }
    val done: Int get() = items.count { it.done }

    /** Its lines, as they are written. */
    val lines: List<String> get() = items.flatMap { it.lines }

    /** Where item [index] starts in the text; for the one after the last, where it would. */
    fun startOf(index: Int): Int = start + items.take(index).sumOf { item -> item.lines.sumOf { it.length + 1 } }

    /** The index past item [index] and the items under it. */
    fun endOfItem(index: Int): Int {
        var end = index + 1
        while (end < items.size && items[end].depth > items[index].depth) end++
        return end
    }
}

/**
 * One item of a [NoteList]: its [lines] as they are written (the item's, then those that go on with its words), from
 * line [line] of the note; its [depth], 0 for the list's own items, 1 for one under an item, and so on. [todo]: it
 * has a box, [done] ticked.
 */
data class NoteListItem(val line: Int, val depth: Int, val lines: List<String>) {
    private val match = itemRe.matchEntire(lines.first())

    val todo: Boolean get() = match?.groupValues?.get(TICK)?.isNotEmpty() == true
    val done: Boolean get() = todo && match!!.groupValues[TICK].let { 'x' in it || 'X' in it }

    /** Its number, for a numbered item ("3." is 3), else null. */
    val number: Int? get() = match?.groupValues?.get(MARK)?.takeIf { it.first().isDigit() }?.dropLast(1)?.toIntOrNull()

    /** Where its words start on its line, after its mark and box. */
    val wordsAt: Int get() {
        val words = match?.groups?.get(WORDS) ?: return lines.first().length
        return words.range.first + words.value.takeWhile { it == ' ' || it == '\t' }.length
    }

    /** Its words, without its mark and box: what it says. */
    val words: String get() = match?.groupValues?.get(WORDS)?.trim().orEmpty()

    /** The same item with its box ticked or not; one without a box stays as it is. */
    fun ticked(ticked: Boolean): NoteListItem {
        val m = match ?: return this
        if (!todo) return this
        val box = m.groups[TICK]!!.range
        val first = lines.first().replaceRange(box, if (ticked) "[x]" else "[ ]")
        return copy(lines = listOf(first) + lines.drop(1))
    }

    /** The same item with the number [n] ("3." becomes "n."); one without a number stays as it is. */
    internal fun numbered(n: Int): NoteListItem {
        val m = match ?: return this
        if (number == null) return this
        val mark = m.groups[MARK]!!
        val first = lines.first().replaceRange(mark.range, "$n" + mark.value.last())
        return copy(lines = listOf(first) + lines.drop(1))
    }

    private companion object {
        const val MARK = 2
        const val TICK = 4
        const val WORDS = 5
    }
}

/**
 * An item's line: its indent, its mark ("-", "*", "+", "1." or "1)"), then a space and maybe a box ("[ ]", "[x]"),
 * then its words. A mark alone at the end of the line is an item with nothing written yet.
 */
private val itemRe = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])(?:([ \\t]+)(\\[[ xX]](?=\\s|$))?(.*))?$")

/** How far in a line starts: a tab takes four spaces. */
private fun indentOf(line: String): Int {
    var n = 0
    for (c in line) {
        when (c) {
            ' ' -> n++
            '\t' -> n += 4
            else -> return n
        }
    }
    return n
}

/** What kind of mark an item's line has: its bullet ('-', '*', '+'), or for a number what follows it ('.', ')'). */
private fun markKind(line: String): Char = itemRe.matchEntire(line)!!.groupValues[2].last()

/** Whether [line] is an item of a list. */
internal fun isItemLine(line: String) = isItem(line)

private fun isItem(line: String) = itemRe.matches(line) && !ruleLineRe.matches(line)

/** The lists written in [text], in the order they come. */
fun noteLists(text: String): List<NoteList> {
    val read = MarkdownText.of(text)
    val lines = read.lines
    val fenced = read.fenced
    val out = mutableListOf<NoteList>()
    // where each line starts in the text
    val starts = IntArray(lines.size)
    for (i in 1 until lines.size) starts[i] = starts[i - 1] + lines[i - 1].length + 1
    var i = 0
    while (i < lines.size) {
        if (fenced[i] || !isItem(lines[i])) {
            i++
            continue
        }
        val first = i
        val items = mutableListOf<NoteListItem>()
        // the indents of the items the next one can be under, the deepest last
        val open = ArrayDeque<Int>()
        while (i < lines.size && !fenced[i]) {
            val line = lines[i]
            if (isItem(line)) {
                val indent = indentOf(line)
                while (open.isNotEmpty() && open.last() >= indent) open.removeLast()
                // under the first item of the list, nothing is less deep than the list itself
                val depth = if (items.isEmpty()) 0 else open.size
                // another mark at the list's own depth ("-" after "*", "1." after "-"): another list, as in CommonMark
                if (depth == 0 && items.isNotEmpty() && markKind(line) != markKind(items.first().lines.first())) break
                open.addLast(indent)
                items.add(NoteListItem(i, depth, listOf(line)))
                i++
            } else if (line.isNotBlank() && items.isNotEmpty() && indentOf(line) > indentOf(items.last().lines.first())) {
                // the item's words going on, on a line of their own
                items[items.lastIndex] = items.last().let { it.copy(lines = it.lines + line) }
                i++
            } else break
        }
        val last = i - 1
        val mark = (first - 1).takeIf { it >= 0 && !fenced[it] && doneLastRe.matches(lines[it]) }?.let { starts[it] }
        out.add(NoteList(starts[first], starts[last] + lines[last].length, first, items, mark))
    }
    return out
}

/**
 * A step of an item up or down a list: the new [order] (for each place, the index the item there had) and the items
 * it went past ([passed], indices of before), the item beside it with the ones under that one.
 */
data class ListMove(val order: List<Int>, val passed: IntRange)

/**
 * The item at [index] of a list whose items are this deep ([depths]), and the items under it, moved one step [down]
 * or up: past the item beside it under the same item, with the ones under that one. Null when there is none that way.
 */
fun listMove(depths: List<Int>, index: Int, down: Boolean): ListMove? {
    if (index !in depths.indices) return null
    fun blockEnd(i: Int): Int {
        var e = i + 1
        while (e < depths.size && depths[e] > depths[i]) e++
        return e
    }
    val depth = depths[index]
    val end = blockEnd(index)
    val passed = if (down) {
        // the next one beside it starts where this one's items end
        if (end >= depths.size || depths[end] != depth) return null
        end until blockEnd(end)
    } else {
        var p = index - 1
        while (p >= 0 && depths[p] > depth) p--
        if (p < 0 || depths[p] != depth) return null
        p until index
    }
    val moving = (index until end).toList()
    val swapped = if (down) passed.toList() + moving else moving + passed.toList()
    val from = minOf(index, passed.first)
    val to = maxOf(end, passed.last + 1)
    return ListMove((0 until from).toList() + swapped + (to until depths.size).toList(), passed)
}

/**
 * [items] with the one at [index] (and the items under it) moved one step [down] or up ([listMove]); null when it
 * can't go that way. The numbers stay where they were ([reordered]).
 */
fun movedItem(items: List<NoteListItem>, index: Int, down: Boolean): List<NoteListItem>? =
    listMove(items.map { it.depth }, index, down)?.let { m -> reordered(items, m.order) }

/** For each of [items], the index of the item it is under (-1: the list itself). */
private fun parentsOf(items: List<NoteListItem>): IntArray {
    val parents = IntArray(items.size)
    val path = ArrayDeque<Int>()
    items.forEachIndexed { k, it ->
        while (path.isNotEmpty() && items[path.last()].depth >= it.depth) path.removeLast()
        parents[k] = path.lastOrNull() ?: -1
        path.addLast(k)
    }
    return parents
}

/**
 * [items] put in a new [order] (for each place, the index the item there had), the numbers staying where they were:
 * under each item, and in the list itself, the numbered items take the numbers that were written there, in the same
 * order. "1. 2. 3." stays in sequence, "1. 1. 1." stays as it is written; only the words move.
 */
fun reordered(items: List<NoteListItem>, order: List<Int>): List<NoteListItem> {
    val before = parentsOf(items)
    // the numbers written under each item (by its index), in their order
    val numbers = HashMap<Int, ArrayDeque<Int>>()
    items.forEachIndexed { k, it -> it.number?.let { n -> numbers.getOrPut(before[k]) { ArrayDeque() }.addLast(n) } }
    val after = order.map { items[it] }
    val parents = parentsOf(after)
    return after.mapIndexed { k, it ->
        if (it.number == null) it
        else {
            val key = parents[k].let { p -> if (p < 0) -1 else order[p] }
            numbers[key]?.removeFirstOrNull()?.let(it::numbered) ?: it
        }
    }
}

/** [items] with every box left unticked. */
fun allUnticked(items: List<NoteListItem>): List<NoteListItem> = items.map { it.ticked(false) }

/** [text] with [list] written as [items] are now; the rest of the text as it was. */
fun withList(text: String, list: NoteList, items: List<NoteListItem>, doneLast: Boolean = list.doneLast): String =
    text.replaceRange(
        list.markStart ?: list.start, list.end,
        (if (doneLast) DONE_LAST + "\n" else "") + items.flatMap { it.lines }.joinToString("\n"),
    )

/**
 * The line above a list that keeps its ticked items at the bottom, as a shopping list does: a Markdown comment, so the
 * preview, other apps and older versions of Pallino show nothing (they leave the list as it is).
 */
const val DONE_LAST = "<!-- pallino: done-last -->"

/** Whether [line] is [DONE_LAST], however its spaces and capitals are written. */
internal fun isDoneLastLine(line: String) = doneLastRe.matches(line)

private val doneLastRe = Regex("^\\s*<!--\\s*pallino:\\s*done-last\\s*-->\\s*$", RegexOption.IGNORE_CASE)

/**
 * [items] with the ticked ones at the bottom, each in the order it had: under each item, and in the list itself, those
 * not ticked (or without a box) first. An item goes down with the items under it; numbers stay where they were.
 */
fun doneLast(items: List<NoteListItem>): List<NoteListItem> = reordered(items, doneLastOrder(items))

/** The order of [doneLast]: for each place, the index the item there had. */
fun doneLastOrder(items: List<NoteListItem>): List<Int> {
    val parents = parentsOf(items)
    val children = HashMap<Int, MutableList<Int>>()
    items.indices.forEach { children.getOrPut(parents[it]) { mutableListOf() }.add(it) }
    val order = ArrayList<Int>(items.size)
    fun visit(parent: Int) {
        children[parent]?.sortedBy { items[it].done }?.forEach {
            order.add(it)
            visit(it)
        }
    }
    visit(-1)
    return order
}

/**
 * [text] with the box of the to-do on [line] ticked or unticked; in a list that keeps its ticked items at the bottom
 * ([DONE_LAST]), they go there. A line without a box leaves the text as it was.
 */
fun tickedTodo(text: String, line: Int): String {
    val ticked = me.pallino.logic.toggleTodoLine(text, line)
    if (ticked == text) return text
    val list = noteLists(ticked).firstOrNull { it.doneLast && line in it.firstLine until it.firstLine + it.lines.size } ?: return ticked
    return withList(ticked, list, doneLast(list.items))
}
