@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.notes.NumberedItem
import me.pallino.logic.notes.numberedItem
import me.pallino.logic.notes.numberedList
import me.pallino.logic.notes.renumbered

/** JS boundary of the rules on a note's text: strings and arrays; places are UTF-16 offsets, ends exclusive. */

/** [from]..[to] replaced by [insert]; in a line, [line], for the numbers of a list. */
@JsExport
class Patch internal constructor(val from: Int, val to: Int, val insert: String, val line: Int)

@JsExport
fun mergeText(base: String, mine: String, theirs: String): String = me.pallino.logic.notes.mergeText(base, mine, theirs)

@JsExport
fun mergeNoteWords(base: String, mine: String, theirs: String): String = me.pallino.logic.notes.mergeNoteWords(base, mine, theirs)

@JsExport
fun textChanges(current: String, next: String): Array<Patch> =
    me.pallino.logic.notes.textChanges(current, next).map { Patch(it.from, it.to, it.insert, 0) }.toTypedArray()

@JsExport
class NumberedLine internal constructor(item: NumberedItem) {
    val lead = item.lead
    val number = item.number
    val from = item.from
    val to = item.to
    val delimiter = item.delimiter.toString()
}

@JsExport
fun numberedLine(text: String): NumberedLine? = numberedItem(text)?.let(::NumberedLine)

@JsExport
fun numberedItems(line: (Int) -> String, count: Int, at: Int): Array<Int> = numberedList(line, count, at).toTypedArray()

@JsExport
fun numbersFrom(line: (Int) -> String, items: Array<Int>, start: Int): Array<Patch> =
    renumbered(line, items.asList(), start).map { Patch(it.from, it.to, it.insert, it.line) }.toTypedArray()
