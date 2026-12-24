package me.pallino.ui.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.NoteList
import me.pallino.logic.notes.isItemLine
import me.pallino.logic.notes.listMove
import me.pallino.logic.notes.noteLists
import me.pallino.logic.notes.reordered
import me.pallino.logic.notes.withList

/**
 * An item of a list taken by its mark in the text being written, to be put elsewhere in the list with the items under
 * it: [value] is the text with it where it is now, item [index] of [list] there.
 */
internal class MovingItem(val value: TextFieldValue, private val list: NoteList, private val index: Int) {
    /** Where it is in the text, with the items under it; the end not included. */
    val from: Int get() = list.startOf(index)
    val to: Int get() = list.startOf(list.endOfItem(index)) - 1

    /** Where its words start in the text. */
    val wordsAt: Int get() = from + list.items[index].wordsAt

    /** One step [down] or up, past the item beside it; null when there is none that way. */
    fun step(down: Boolean): MovingItem? {
        val move = listMove(list.items.map { it.depth }, index, down) ?: return null
        val text = withList(value.text, list, reordered(list.items, move.order))
        val after = noteLists(text).firstOrNull { it.start == list.start && it.items.size == list.items.size } ?: return null
        val at = move.order.indexOf(index)
        // the cursor stays where it was, or, among the items, goes with this one
        val cursor = if (value.selection.min in list.start..list.end) TextRange(after.startOf(at) + after.items[at].lines.first().length) else value.selection
        return MovingItem(TextFieldValue(text, cursor), after, at)
    }

    /** The step it takes with the finger at [y] of its [layout]: past the middle of what is beside it. Null for none. */
    fun follow(y: Float, live: LiveMarkdown, layout: TextLayoutResult): MovingItem? {
        if (live.text != value.text || layout.layoutInput.text.text != live.shown) return null
        return listOf(false, true).firstNotNullOfOrNull { down ->
            val passed = listMove(list.items.map { it.depth }, index, down)?.passed ?: return@firstNotNullOfOrNull null
            val top = layout.topOf(live, list.startOf(passed.first))
            val bottom = layout.bottomOf(live, list.startOf(passed.last + 1) - 1)
            val middle = (top + bottom) / 2
            if (if (down) y > middle else y < middle) step(down) else null
        }
    }

    companion object {
        /** The item of [value]'s list whose line place [at] is on; null for none, or none it can go past. */
        fun at(value: TextFieldValue, at: Int): MovingItem? {
            val text = value.text
            val start = text.lastIndexOf('\n', at - 1) + 1
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            if (!isItemLine(text.substring(start, end))) return null
            val list = noteLists(text).firstOrNull { start in it.start..it.end } ?: return null
            val index = list.items.indices.firstOrNull { list.startOf(it) == start } ?: return null
            val depths = list.items.map { it.depth }
            if (listMove(depths, index, true) == null && listMove(depths, index, false) == null) return null
            return MovingItem(value, list, index)
        }

        /** The item whose mark (its dot, its number, its box) is at [position] of [layout]. */
        fun markAt(value: TextFieldValue, live: LiveMarkdown, layout: TextLayoutResult, position: Offset, density: Density): MovingItem? {
            if (live.text != value.text || layout.layoutInput.text.text != live.shown || position.y !in 0f..layout.size.height.toFloat()) return null
            val line = layout.getLineForVerticalPosition(position.y)
            // past the marks no line can have, without reading the lists
            if (position.x > layout.getLineRight(line)) return null
            val item = at(value, live.toWritten(layout.getLineStart(line))) ?: return null
            val words = live.toShown(item.wordsAt)
            if (layout.getLineForOffset(words) != line) return null
            return item.takeIf { position.x <= layout.getHorizontalPosition(words, true) + with(density) { 4.dp.toPx() } }
        }
    }
}

/** The top of the line, and the bottom, that place [written] of [live] is on. */
internal fun TextLayoutResult.topOf(live: LiveMarkdown, written: Int) = getLineTop(getLineForOffset(live.toShown(written)))
internal fun TextLayoutResult.bottomOf(live: LiveMarkdown, written: Int) = getLineBottom(getLineForOffset(live.toShown(written)))

/** How a finger that went [down] on something goes on. */
internal enum class Hold { Lifted, Held, Left }

/** Whether [down] is lifted, moved away (a scroll), or, with [holds], stays: as long as Android's long press. */
internal suspend fun AwaitPointerEventScope.holdOf(down: PointerInputChange, holds: Boolean): Hold {
    suspend fun AwaitPointerEventScope.end(): Hold {
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return Hold.Left
            if (!c.pressed) {
                if (c.isConsumed) return Hold.Left
                c.consume()
                return Hold.Lifted
            }
            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return Hold.Left
        }
    }
    return if (holds) withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { end() } ?: Hold.Held else end()
}
