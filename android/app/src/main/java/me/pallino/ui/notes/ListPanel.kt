package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.pallino.logic.notes.NoteList
import me.pallino.logic.notes.NoteListItem
import me.pallino.logic.notes.DONE_LAST
import me.pallino.logic.notes.allUnticked
import me.pallino.logic.notes.doneLastOrder
import me.pallino.logic.notes.listMove
import me.pallino.logic.notes.reordered
import me.pallino.ui.AppIcons
import me.pallino.ui.RoundIconButton
import me.pallino.ui.theme.Header

/** A list as its panel leaves it: its [items] now, and whether the ticked ones stay at its bottom. */
internal class ListEdited(val list: NoteList, val items: List<NoteListItem>, val doneLast: Boolean)

/**
 * The [lists] of a note (null: closed) to be put in order, in a panel from the top of the page: the items in a row each, to
 * tick and to move by their handle (with the items under them), and under a list of to-dos Uncheck all and Checked to the
 * bottom, which keeps the ticked ones there from then on (the list's [DONE_LAST] line). Closing it (its tick, Back, a tap
 * under it) gives the lists as they are now ([onDone]).
 */
@Composable
internal fun ListPanel(lists: List<NoteList>?, h: Header, onDone: (List<ListEdited>) -> Unit) {
    // the last ones opened, so that it goes away as it came
    var last by remember { mutableStateOf(lists) }
    if (lists != null) last = lists
    val shown = last ?: return
    val edits = remember(shown) { shown.map(::ListPanelEdit) }
    fun done() {
        if (lists != null) onDone(shown.zip(edits) { list, edit -> ListEdited(list, edit.items(), edit.doneLast) })
    }
    TopPanel(open = lists != null, h, onDismiss = ::done) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Order", color = h.fg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            RoundIconButton(AppIcons.Check, "Done", ::done, size = 40.dp, iconSize = 18.dp, background = h.strong, tint = h.onStrong)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            edits.forEachIndexed { i, edit ->
                key(i) {
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = h.fg.copy(alpha = 0.18f))
                    edit.rows.forEach { row -> key(row.id) { ListPanelRow(edit, row, h) } }
                    if (edit.todos > 0) ListPanelTicked(edit, h)
                }
            }
        }
    }
}

/** What can be done with the ticked items of a list: all left unticked, or kept at the bottom from now on. */
@Composable
private fun ListPanelTicked(edit: ListPanelEdit, h: Header) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val can = edit.done > 0
        Row(
            Modifier
                .widthIn(min = 48.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(h.fill.copy(alpha = h.fill.alpha * if (can) 1f else 0.4f))
                .clickable(enabled = can, role = Role.Button) { edit.untickAll() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val alpha = if (can) 1f else 0.4f
            Icon(AppIcons.Checkbox, null, tint = h.fg.copy(alpha = alpha), modifier = Modifier.size(16.dp))
            Text("Uncheck all", color = h.fg.copy(alpha = alpha), fontSize = 14.sp)
        }
        // the ticked at the bottom, from now on: as a shopping list
        Row(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (edit.doneLast) h.strong else h.fill)
                .toggleable(value = edit.doneLast, role = Role.Switch) { edit.keepDoneLast(it) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val ink = if (edit.doneLast) h.onStrong else h.fg
            Icon(AppIcons.ArrowDown, null, tint = ink, modifier = Modifier.size(16.dp))
            Text("Checked to the bottom", color = ink, fontSize = 14.sp)
        }
    }
}

/** The items of the list being changed in its panel, each with an id that stays as it moves. */
private class ListPanelEdit(list: NoteList) {
    class Row(val id: Int, item: NoteListItem) {
        var item by mutableStateOf(item)
    }

    val rows = list.items.mapIndexed { i, it -> Row(i, it) }.toMutableStateList()

    val todos: Int get() = rows.count { it.item.todo }
    val done: Int get() = rows.count { it.item.done }

    fun items(): List<NoteListItem> = rows.map { it.item }

    /** The ticked items go to the bottom by themselves. */
    var doneLast by mutableStateOf(list.doneLast)
        private set

    fun toggle(row: Row) {
        if (!row.item.todo) return
        row.item = row.item.ticked(!row.item.done)
        if (doneLast) sinkDone()
    }

    fun untickAll() {
        allUnticked(items()).forEachIndexed { i, it -> rows[i].item = it }
    }

    fun keepDoneLast(on: Boolean) {
        doneLast = on
        if (on) sinkDone()
    }

    /** The ticked items at the bottom, the rows keeping their ids. */
    private fun sinkDone() {
        val order = doneLastOrder(items())
        if (order == rows.indices.toList()) return
        val sorted = reordered(items(), order)
        val moved = order.map { rows[it] }
        rows.clear()
        rows.addAll(moved)
        sorted.forEachIndexed { i, it -> rows[i].item = it }
    }

    /** While an item is dragged: the rows moving (the item and the ones under it), and how far from their place. */
    var dragged by mutableStateOf<Set<Int>>(emptySet())
        private set
    var dragOffset by mutableFloatStateOf(0f)
        private set
    private var draggedId = -1

    /** Each row's height on screen, to know when a dragged item passes the next one. */
    val heights = mutableStateMapOf<Int, Int>()

    private fun indexOf(id: Int) = rows.indexOfFirst { it.id == id }

    /** One step up or down, with the items under it; false when it can't go that way. The rows that went past it. */
    private fun step(index: Int, down: Boolean): List<Row>? {
        val m = listMove(rows.map { it.item.depth }, index, down) ?: return null
        val passed = m.passed.map { rows[it] }
        val numbered = reordered(rows.map { it.item }, m.order)
        val order = m.order.map { rows[it] }
        rows.clear()
        rows.addAll(order)
        numbered.forEachIndexed { i, it -> rows[i].item = it }
        return passed
    }

    fun move(row: Row, down: Boolean): Boolean = step(indexOf(row.id), down) != null

    /** The rows that move with the one at [index]: itself, and the deeper ones right after it. */
    private fun block(index: Int): List<Row> {
        val depth = rows[index].item.depth
        return listOf(rows[index]) + rows.drop(index + 1).takeWhile { it.item.depth > depth }
    }

    fun startDrag(row: Row) {
        draggedId = row.id
        dragged = block(indexOf(row.id)).map { it.id }.toSet()
        dragOffset = 0f
    }

    /** The dragged rows follow the finger; past half of what is beside them, they take its place. True when they moved. */
    fun dragBy(dy: Float): Boolean {
        val i = indexOf(draggedId)
        if (i < 0) return false
        dragOffset += dy
        val down = dragOffset > 0
        val m = listMove(rows.map { it.item.depth }, i, down) ?: return false
        val h = m.passed.sumOf { heights[rows[it].id] ?: 0 }
        if (h == 0 || kotlin.math.abs(dragOffset) < h / 2f) return false
        step(i, down)
        dragOffset += if (down) -h else h
        return true
    }

    fun endDrag() {
        draggedId = -1
        dragged = emptySet()
        dragOffset = 0f
    }
}

/** One item of the list's panel: its box (to tick), number or dot, its words, and a handle to drag it by. */
@Composable
private fun ListPanelRow(edit: ListPanelEdit, row: ListPanelEdit.Row, h: Header) {
    val item = row.item
    val dragging = row.id in edit.dragged
    val haptic = LocalHapticFeedback.current
    val words = remember(item) { item.words + item.lines.drop(1).joinToString("") { " " + it.trim() } }
    Row(
        Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) edit.dragOffset else 0f }
            .background(if (dragging) h.fill else Color.Transparent, RoundedCornerShape(12.dp))
            .onSizeChanged { edit.heights[row.id] = it.height }
            .padding(start = (item.depth * 24).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (item.todo) Modifier
                        .toggleable(value = item.done, role = Role.Checkbox) { edit.toggle(row) }
                        .semantics { contentDescription = words }
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val number = item.number
            when {
                item.todo -> Box(
                    Modifier
                        .size(20.dp)
                        .background(if (item.done) h.fg else Color.Transparent, RoundedCornerShape(6.dp))
                        .border(2.dp, h.fg, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
                }
                number != null -> Text("$number.", color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                else -> ListDot(item.depth, h.fg)
            }
        }
        Text(
            // a ticked item struck through, over what its words' own styles say
            remember(words, item.done) {
                val md = markdownText(words)
                if (!item.done) md else androidx.compose.ui.text.buildAnnotatedString {
                    append(md)
                    addStyle(androidx.compose.ui.text.SpanStyle(textDecoration = TextDecoration.LineThrough), 0, md.length)
                }
            },
            color = if (item.done) h.fg.copy(alpha = 0.8f) else h.fg,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        )
        // the handle: drag it to move the item (with the ones under it); TalkBack has Move up / Move down
        Box(
            Modifier
                .size(44.dp)
                .pointerInput(row.id) {
                    detectDragGestures(
                        onDragStart = { edit.startDrag(row) },
                        onDragEnd = { edit.endDrag() },
                        onDragCancel = { edit.endDrag() },
                    ) { change, amount ->
                        change.consume()
                        if (edit.dragBy(amount.y)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                .semantics {
                    contentDescription = "Move $words"
                    customActions = listOf(
                        CustomAccessibilityAction("Move up") { edit.move(row, down = false) },
                        CustomAccessibilityAction("Move down") { edit.move(row, down = true) },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Grip, null, tint = h.fg.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        }
    }
}
