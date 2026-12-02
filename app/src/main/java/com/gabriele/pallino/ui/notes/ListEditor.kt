package com.gabriele.pallino.ui.notes

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.gabriele.pallino.logic.listNumbers
import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gabriele.pallino.logic.ListItem
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.listBody
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.listStyle
import com.gabriele.pallino.ui.notes.NoteText
import com.gabriele.pallino.ui.AppIcons

/**
 * A list being written: its items, each with an id so that its field keeps the focus while others move, and its
 * [style]. There is always one empty item at the end, where the next one is written. The note keeps the list as
 * Markdown ([body]): "- [ ] milk" or "- milk", two spaces before an item under the one above.
 */
class ListDraft(body: String = "", style: ListStyle = listStyle(body)) {
    inner class Entry(val id: Long, text: String, done: Boolean, level: Int) {
        var text by mutableStateOf(TextFieldValue(text, TextRange(text.length)))
        var done by mutableStateOf(done)
        var level by mutableIntStateOf(level)
        val focus = FocusRequester()
    }

    private var nextId = 0L
    val items = mutableStateListOf<Entry>()
    var style by mutableStateOf(style)

    /** The item that takes the focus as soon as it is on screen. */
    var focusId by mutableStateOf<Long?>(null)

    /** The item with the cursor, which the indent buttons move. */
    var focusedId by mutableStateOf<Long?>(null)

    /** While an item is dragged: the rows moving (the item and its sub-items), and how far from their place. */
    var dragIds by mutableStateOf<Set<Long>>(emptySet())
        private set
    var dragOffset by mutableFloatStateOf(0f)
        private set
    private var dragged: Entry? = null

    /** Each row's height on screen, to know when a dragged item passes the next one. */
    val heights = mutableMapOf<Long, Int>()

    /** Where each row is in the list, from its top to its bottom: the one with the cursor is kept in sight. */
    val rows = mutableStateMapOf<Long, ClosedFloatingPointRange<Float>>()

    init {
        listItems(body).forEach { items += Entry(nextId++, it.text, it.done, it.level) }
        keepEmptyLast()
    }

    private fun entry(text: String = "", level: Int = 0) = Entry(nextId++, text, false, level)

    private fun keepEmptyLast() {
        if (items.lastOrNull()?.text?.text?.isEmpty() != true) items += entry()
    }

    fun isLast(e: Entry) = items.lastOrNull() === e

    /** Nothing written yet. */
    val isEmpty: Boolean get() = items.all { it.text.text.isBlank() }

    /** The list as note text. */
    fun body(): String = listBody(items.map { ListItem(it.text.text, it.done, it.level) }, style)

    /** The number [e] shows in a numbered list: 1, 2, 3… and again from 1 under each item. */
    fun numberOf(e: Entry): Int {
        val upTo = items.indexOf(e)
        return listNumbers(items.take(upTo + 1).mapIndexed { i, it -> if (i == 0) 0 else it.level }).lastOrNull() ?: 1
    }

    /** Puts the cursor in the empty item at the end. */
    fun focusEnd() {
        focusId = items.last().id
    }

    val focused: Entry? get() = items.firstOrNull { it.id == focusedId }

    /** Where the cursor is: the item with it (from 0) and where in its text; null when no item has it. */
    fun cursor(): Pair<Int, Int>? = focused?.let { e -> items.indexOf(e) to e.text.selection.end }

    /** Puts the cursor back in item [index] at [offset], as far as there are such: it takes the focus once on screen. */
    fun placeCursor(index: Int, offset: Int) {
        val e = items.getOrNull(index.coerceIn(0, items.lastIndex)) ?: return
        e.text = e.text.copy(selection = TextRange(offset.coerceIn(0, e.text.text.length)))
        focusId = e.id
    }

    /** An item can go under the one above it (one level only); the first can't. */
    fun canIndent(e: Entry?) = e != null && e.level == 0 && items.indexOf(e) > 0
    fun canOutdent(e: Entry?) = e != null && e.level == 1

    fun indent(e: Entry) {
        if (canIndent(e)) e.level = 1
    }

    fun outdent(e: Entry) {
        if (canOutdent(e)) e.level = 0
    }

    /** Text typed in [e]; lines pasted at once become one item each, at its level. */
    fun edit(e: Entry, v: TextFieldValue) {
        val i = items.indexOf(e)
        if (i < 0) return
        if ('\n' in v.text) {
            val lines = v.text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            e.text = (lines.firstOrNull() ?: "").let { TextFieldValue(it, TextRange(it.length)) }
            val more = lines.drop(1).map { entry(it, e.level) }
            items.addAll(i + 1, more)
            more.lastOrNull()?.let { focusId = it.id }
        } else {
            e.text = v
        }
        keepEmptyLast()
    }

    /**
     * Enter: the cursor goes to a new item right after [e], at its level (or to the empty one already there). On an
     * empty sub-item it comes back out instead; on an empty item it goes on to the next.
     */
    fun next(e: Entry) {
        val i = items.indexOf(e)
        if (i < 0) return
        val below = items.getOrNull(i + 1)
        if (e.text.text.isBlank()) {
            if (e.level == 1) e.level = 0 else below?.let { focusId = it.id }
            return
        }
        focusId = if (below != null && below.text.text.isEmpty() && below.level == e.level) below.id
        else entry(level = e.level).also { items.add(i + 1, it) }.id
    }

    /** Backspace on an empty item: a sub-item comes back out first; then it goes, and the cursor goes up. */
    fun removeEmpty(e: Entry): Boolean {
        val i = items.indexOf(e)
        if (i < 0 || e.text.text.isNotEmpty()) return false
        if (e.level == 1) {
            e.level = 0
            return true
        }
        if (i == 0) return false
        val above = items[i - 1]
        above.text = above.text.copy(selection = TextRange(above.text.text.length))
        if (!isLast(e)) items.removeAt(i)
        focusId = above.id
        return true
    }

    /** An empty item that has been left (not the one at the end) goes away. */
    fun dropIfEmpty(e: Entry): Boolean = !isLast(e) && e.text.text.isBlank() && items.remove(e)

    fun toggle(e: Entry) {
        if (style == ListStyle.Checks && e.text.text.isNotBlank()) e.done = !e.done
    }

    // ---------- moving items: by the handle, or one step at a time (TalkBack) ----------

    /** The rows that move with [e]: itself, and its sub-items when it has some. */
    private fun block(e: Entry): List<Entry> {
        if (e.level == 1) return listOf(e)
        val i = items.indexOf(e)
        return listOf(e) + items.drop(i + 1).takeWhile { it.level == 1 && !isLast(it) }
    }

    /** What [rows] pass going down: the next row for a sub-item, the next group for an item. Never the empty one at the end. */
    private fun unitBelow(rows: List<Entry>): List<Entry>? {
        val start = items.indexOf(rows.last()) + 1
        val first = items.getOrNull(start)?.takeUnless { isLast(it) } ?: return null
        if (rows.first().level == 1) return listOf(first)
        return listOf(first) + items.drop(start + 1).takeWhile { it.level == 1 && !isLast(it) }
    }

    /** What [rows] pass going up: the row above for a sub-item, the whole group above for an item. */
    private fun unitAbove(rows: List<Entry>): List<Entry>? {
        val first = items.indexOf(rows.first())
        if (first <= 0) return null
        if (rows.first().level == 1) return listOf(items[first - 1])
        var s = first - 1
        while (s > 0 && items[s].level == 1) s--
        return items.subList(s, first).toList()
    }

    private fun moveRows(rows: List<Entry>, down: Boolean): List<Entry>? {
        val passed = (if (down) unitBelow(rows) else unitAbove(rows)) ?: return null
        items.removeAll(rows)
        val at = if (down) items.indexOf(passed.last()) + 1 else items.indexOf(passed.first())
        items.addAll(at, rows)
        // the first item can't be a sub-item
        items.firstOrNull()?.let { if (it.level == 1) it.level = 0 }
        return passed
    }

    /** One step up or down, with its sub-items; false when it can't go further. */
    fun move(e: Entry, down: Boolean): Boolean = moveRows(block(e), down) != null

    fun startDrag(e: Entry) {
        dragged = e
        dragIds = block(e).map { it.id }.toSet()
        dragOffset = 0f
    }

    /** The dragged rows follow the finger; past half of what is next, they take its place. True when they moved. */
    fun dragBy(dy: Float): Boolean {
        val e = dragged ?: return false
        dragOffset += dy
        val rows = block(e)
        val down = dragOffset > 0
        val next = (if (down) unitBelow(rows) else unitAbove(rows)) ?: return false
        val h = next.sumOf { heights[it.id] ?: 0 }
        if (h == 0 || kotlin.math.abs(dragOffset) < h / 2f) return false
        moveRows(rows, down)
        dragOffset += if (down) -h else h
        return true
    }

    fun endDrag() {
        dragged = null
        dragIds = emptySet()
        dragOffset = 0f
    }
}

/**
 * The list editor: a row per item, its mark (a tick or a dot), its text and a handle to drag it. Enter goes to the
 * next item, Backspace on an empty one removes it; the empty row at the end ("Add item") is where the next one is
 * written. [onChange] gets the list as note text after every change.
 */
@Composable
fun ListEditor(
    draft: ListDraft, h: Header, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    /** Where the buttons floating at the bottom of the page start, in the window: the item written in keeps clear of them. */
    floatingTop: () -> Float = { Float.POSITIVE_INFINITY },
) {
    val style = NoteText.body.copy(color = h.fg)
    val latestChange by rememberUpdatedState(onChange)
    val scroll = rememberScrollState()
    var roomBottom by remember { mutableFloatStateOf(0f) }
    val guard = with(LocalDensity.current) { 24.dp.toPx() }
    // the item with the cursor stays comfortable to write in, as in a note's text (comfortableScroll)
    LaunchedEffect(draft) {
        var room = -1
        var focusedBefore: Long? = null
        snapshotFlow { Triple(draft.focusedId?.let { id -> draft.rows[id] }, draft.focusedId, scroll.viewportSize to (roomBottom - floatingTop()).coerceAtLeast(0f)) }
            .collect { (row, id, roomAndCovered) ->
                val (viewport, covered) = roomAndCovered
                if (row == null || id == null) {
                    focusedBefore = id
                    return@collect
                }
                val jump = viewport != room || focusedBefore == null
                room = viewport
                focusedBefore = id
                comfortableScroll(row.start, row.endInclusive, scroll.value, viewport, covered, guard, jump)
                    ?.let { scroll.scrollTo(it.coerceIn(0, scroll.maxValue)) }
            }
    }
    Column(modifier.onGloballyPositioned { roomBottom = it.boundsInWindow().bottom }.verticalScroll(scroll)) {
        draft.items.forEach { e ->
            key(e.id) { ItemRow(draft, e, h, style) { latestChange(draft.body()) } }
        }
    }
}

@Composable
private fun ItemRow(draft: ListDraft, e: ListDraft.Entry, h: Header, style: TextStyle, changed: () -> Unit) {
    val last = draft.isLast(e)
    val dragging = e.id in draft.dragIds
    val checks = draft.style == ListStyle.Checks
    val latestChanged by rememberUpdatedState(changed)
    val haptic = LocalHapticFeedback.current
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(draft.focusId) {
        if (draft.focusId == e.id) {
            draft.focusId = null
            runCatching { e.focus.requestFocus() }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) draft.dragOffset else 0f }
            .background(if (dragging) h.fill else Color.Transparent, RoundedCornerShape(12.dp))
            .onSizeChanged { draft.heights[e.id] = it.height }
            .onPlaced { c -> c.positionInParent().y.let { y -> draft.rows[e.id] = y..(y + c.size.height) } }
            // a sub-item sits one step in
            .padding(start = if (e.level == 1) 28.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the mark: a tick (as in the note's preview) or a dot; the empty row at the end has a +
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    when {
                        last -> Modifier.clickable(onClickLabel = "Add an item") { draft.focusId = e.id }
                        checks -> Modifier
                            .toggleable(value = e.done, role = Role.Checkbox) {
                                draft.toggle(e)
                                latestChanged()
                            }
                            .semantics { contentDescription = e.text.text }
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                last -> Icon(AppIcons.Plus, null, tint = h.fg.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                checks -> Box(
                    Modifier
                        .size(20.dp)
                        .background(if (e.done) h.fg else Color.Transparent, RoundedCornerShape(6.dp))
                        .border(2.dp, h.fg, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (e.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
                }
                draft.style == ListStyle.Numbers -> Text("${draft.numberOf(e)}.", color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                else -> ListDot(e.level, h.fg)
            }
        }
        BasicTextField(
            value = e.text,
            onValueChange = {
                draft.edit(e, it)
                latestChanged()
            },
            singleLine = true,
            textStyle = if (checks && e.done) style.copy(color = h.fg.copy(alpha = 0.8f), textDecoration = TextDecoration.LineThrough) else style,
            cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = {
                draft.next(e)
                latestChanged()
            }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(e.focus)
                .onFocusChanged {
                    if (it.isFocused) {
                        hadFocus = true
                        draft.focusedId = e.id
                    } else if (hadFocus) {
                        hadFocus = false
                        if (draft.focusedId == e.id) draft.focusedId = null
                        if (draft.dropIfEmpty(e)) latestChanged()
                    }
                }
                .onPreviewKeyEvent { ev ->
                    val handled = ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace && draft.removeEmpty(e)
                    if (handled) latestChanged()
                    handled
                },
            // the gap after the mark and the row's height are part of the field: a tap there puts the cursor in it
            decorationBox = { inner ->
                Box(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp)) {
                    if (last && e.text.text.isEmpty()) Text("Add item", style = style.copy(color = h.fg.copy(alpha = 0.7f)))
                    inner()
                }
            },
        )
        // the handle: drag it to move the item (with its sub-items); TalkBack has Move up / Move down
        if (!last) {
            Box(
                Modifier
                    .size(36.dp)
                    .pointerInput(e.id) {
                        detectDragGestures(
                            onDragStart = { draft.startDrag(e) },
                            onDragEnd = {
                                draft.endDrag()
                                latestChanged()
                            },
                            onDragCancel = {
                                draft.endDrag()
                                latestChanged()
                            },
                        ) { change, amount ->
                            change.consume()
                            if (draft.dragBy(amount.y)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                    .semantics {
                        contentDescription = "Move ${e.text.text}"
                        customActions = listOf(
                            CustomAccessibilityAction("Move up") { draft.move(e, down = false).also { if (it) latestChanged() } },
                            CustomAccessibilityAction("Move down") { draft.move(e, down = true).also { if (it) latestChanged() } },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Grip, null, tint = h.fg.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A list's dot: full for an item, an outline for a sub-item, at any depth (in the editor and in the note's preview). */
@Composable
fun ListDot(level: Int, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(if (level >= 1) 7.dp else 6.dp)
            .then(if (level >= 1) Modifier.border(1.5.dp, color, CircleShape) else Modifier.background(color, CircleShape)),
    )
}

/** What a list's style is called, on Add's bar and on the list's page. */
internal fun listStyleLabel(st: ListStyle): String = when (st) {
    ListStyle.Checks -> "Checks"
    ListStyle.Bullets -> "Bullets"
    ListStyle.Numbers -> "Numbers"
}

internal fun listStyleIcon(st: ListStyle): ImageVector = when (st) {
    ListStyle.Checks -> AppIcons.Todo
    ListStyle.Bullets -> AppIcons.Bullets
    ListStyle.Numbers -> AppIcons.Numbers
}
