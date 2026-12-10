package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.notes.LiveMarkdown
import com.gabriele.pallino.logic.notes.NoteList
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Header

/** What a note's page gives its text for the buttons of its lists: their look, on [h], and what a tap on one does. */
internal class ListActions(val h: Header, val open: (NoteList) -> Unit)

/** The button of a list in the text being written: where it is drawn, and what it says ("2/5"; null, a handle). */
internal class ListButton(val list: NoteList, val rect: Rect, val count: String?)

/** Whether [list] has a button: something to move, or to-dos to count. */
internal fun hasButton(list: NoteList) = list.items.size >= 2 || list.todos > 0

private val CountStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
private val ButtonHeight = 24.dp
private val ButtonPad = 8.dp
private val ButtonIcon = 14.dp
private val ButtonGap = 4.dp

/**
 * The buttons of [lists] in [layout] of [live]: at the end of the room the text has, on the first of the list's lines
 * that leaves room for it, the ones being written ([revealed]) left alone; on its first line not being written when
 * none does. A list being written in all of it has none until the cursor leaves it.
 */
internal fun listButtons(
    live: LiveMarkdown, layout: TextLayoutResult, lists: List<NoteList>, revealed: IntRange?, measurer: TextMeasurer, density: Density,
): List<ListButton> {
    if (layout.layoutInput.text.text != live.shown) return emptyList()
    val width = layout.layoutInput.constraints.let { if (it.hasBoundedWidth) it.maxWidth else layout.size.width }.toFloat()
    val n = layout.layoutInput.text.length
    return with(density) {
        val height = ButtonHeight.toPx()
        val gap = 8.dp.toPx()
        lists.filter(::hasButton).mapNotNull { list ->
            val count = if (list.todos > 0) "${list.done}/${list.todos}" else null
            val w = (ButtonPad * 2 + ButtonIcon).toPx() + (count?.let { ButtonGap.toPx() + measurer.measure(it, CountStyle).size.width } ?: 0f)
            val first = layout.getLineForOffset(live.toShown(list.start).coerceIn(0, n))
            val last = layout.getLineForOffset(live.toShown(list.end).coerceIn(0, n))
            // the lines of the text each line drawn is on
            val lines = (first..last).map { v ->
                val at = live.toWritten(layout.getLineStart(v))
                v to list.firstLine + live.text.substring(list.start, at.coerceIn(list.start, list.end)).count { it == '\n' }
            }.filter { (_, line) -> revealed == null || line !in revealed }
            val line = lines.firstOrNull { (v, _) -> layout.getLineRight(v) + gap <= width - w }?.first
                ?: lines.firstOrNull()?.first ?: return@mapNotNull null
            val top = layout.getLineTop(line)
            val middle = (top + layout.getLineBottom(line)) / 2
            ListButton(list, Rect(width - w, middle - height / 2, width, middle + height / 2), count)
        }
    }
}

/** The list button at [position] of the text, a little wider than it is drawn for a finger. */
internal fun listButtonAt(buttons: List<ListButton>, position: androidx.compose.ui.geometry.Offset, density: Density): ListButton? {
    val slop = with(density) { 8.dp.toPx() }
    return buttons.firstOrNull { it.rect.inflate(slop).contains(position) }
}

/**
 * The [buttons] of the lists over the text: a pill with the to-dos ticked out of all of them, or a handle. They take no
 * taps: the text's field hands them on ([listButtonAt]). TalkBack opens a list's panel from its own ([onOpen]).
 */
@Composable
internal fun ListButtonLayer(buttons: List<ListButton>, h: Header, onOpen: (NoteList) -> Unit) {
    val density = LocalDensity.current
    buttons.forEach { b ->
        key(b.list.start, b.list.firstLine) {
            val all = b.list.todos > 0 && b.list.done == b.list.todos
            Row(
                Modifier
                    .offset { IntOffset(b.rect.left.toInt(), b.rect.top.toInt()) }
                    .size(with(density) { b.rect.width.toDp() }, ButtonHeight)
                    .background(if (all) h.strong else h.fill, RoundedCornerShape(12.dp))
                    .padding(horizontal = ButtonPad)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (b.list.todos > 0) "List, ${b.list.done} of ${b.list.todos} done" else "Move the list's items"
                        onClick {
                            onOpen(b.list)
                            true
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ButtonGap),
            ) {
                val ink = if (all) h.onStrong else h.fg.copy(alpha = 0.75f)
                Icon(if (b.count != null) AppIcons.ListCheck else AppIcons.Grip, null, tint = ink, modifier = Modifier.size(ButtonIcon))
                b.count?.let { Text(it, style = CountStyle, color = ink, maxLines = 1, softWrap = false) }
            }
        }
    }
}
