package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.time.Clock
import java.time.LocalDate
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.NOTE_DATE
import me.pallino.logic.notes.Slash
import me.pallino.logic.notes.SlashBlock
import me.pallino.logic.notes.SlashChoice
import me.pallino.logic.notes.inPlainBlock
import me.pallino.logic.notes.slashAt
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/**
 * Something of the page that "/" lists after the blocks (a picture, the date, a task): [insert] takes the place of "/"
 * and of what follows it, then [act] is done.
 */
internal class SlashAction(
    override val label: String, val icon: ImageVector, override val names: String, override val hint: String? = null,
    val insert: () -> String = { "" }, val act: () -> Unit = {},
) : SlashChoice

/** The same on Add and on a note's page: a picture from the phone ([pick]; null: none can be kept), and today's date. */
internal fun slashActions(clock: Clock, pick: (() -> Unit)?): List<SlashAction> = listOfNotNull(
    pick?.let { SlashAction("Picture", AppIcons.Picture, "image photo immagine foto", act = it) },
    SlashAction("Date", AppIcons.CalSmall, "today data oggi", hint = "@date", insert = { LocalDate.now(clock).format(NOTE_DATE) }),
)

private val SlashChoice.icon: ImageVector
    get() = when (this) {
        is SlashAction -> icon
        SlashBlock.Heading1, SlashBlock.Heading2, SlashBlock.Heading3 -> AppIcons.Heading
        SlashBlock.Todo -> AppIcons.Checkbox
        SlashBlock.Bullet -> AppIcons.Bullets
        SlashBlock.Number -> AppIcons.Numbers
        SlashBlock.Formula -> AppIcons.Formula
        SlashBlock.Code -> AppIcons.CodeBlock
        SlashBlock.Table -> AppIcons.Table
        SlashBlock.Callout -> AppIcons.Info
        SlashBlock.Quote -> AppIcons.Quote
        SlashBlock.Rule -> AppIcons.Rule
        else -> AppIcons.NoteDoc
    }

/**
 * The "/" the cursor, at [at] of [text], is after, its place counted in the text: null when there is none, and in code
 * or a formula, where a "/" is only that. [live] is the text rendered.
 */
internal fun slashIn(text: String, at: Int, live: LiveMarkdown?): Slash? {
    if (at !in 0..text.length) return null
    val lineStart = text.lastIndexOf('\n', at - 1) + 1
    val slash = slashAt(text.substring(lineStart, at)) ?: return null
    val start = lineStart + slash.start
    if (live != null) {
        if (live.spans.any { it.look == LiveMarkdown.Look.Code && start in it.start until it.end }) return null
        if (live.embeds.any { !it.block && start in it.start until it.end }) return null
    }
    return if (inPlainBlock(text, at)) null else Slash(start, slash.query)
}

/** Where the list of "/" goes: under the line written, or over it when there is more room there. */
private class BesideLine(private val line: Rect, private val under: Boolean, private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.left + line.left.toInt()).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = if (under) anchorBounds.top + line.bottom.toInt() + gap else anchorBounds.top + line.top.toInt() - gap - popupContentSize.height
        return IntOffset(x, maxOf(0, y))
    }
}

/**
 * The list of "/": [choices], the one that Enter takes ([chosen]) lit, by the [line] with the cursor (in the text's
 * box, which this is in), [under] it or over it, no higher than [room]. The text keeps the keyboard.
 */
@Composable
internal fun SlashMenu(choices: List<SlashChoice>, chosen: Int, line: Rect, under: Boolean, room: Dp, onDismiss: () -> Unit, onChoose: (SlashChoice) -> Unit) {
    val density = LocalDensity.current
    val gap = with(density) { 6.dp.roundToPx() }
    val place = remember(line, under, gap) { BesideLine(line, under, gap) }
    Popup(place, onDismissRequest = onDismiss, properties = PopupProperties(focusable = false)) {
        Surface(shape = RoundedCornerShape(16.dp), color = Ink.Elevated, shadowElevation = 8.dp) {
            val scroll = rememberScrollState()
            val rowHeight = with(density) { RowHeight.toPx() }
            // the one lit kept in sight, as the arrows go down the list
            LaunchedEffect(chosen) {
                val top = (chosen * rowHeight).toInt()
                if (top < scroll.value) scroll.scrollTo(top)
                else if (top + rowHeight > scroll.value + scroll.viewportSize && scroll.viewportSize > 0) scroll.scrollTo((top + rowHeight).toInt() - scroll.viewportSize)
            }
            Column(
                Modifier.width(260.dp).heightIn(max = room).verticalScroll(scroll).padding(vertical = 6.dp).semantics { contentDescription = "Blocks" },
            ) {
                choices.forEachIndexed { i, c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = RowHeight)
                            .background(if (i == chosen) Ink.NeutralContainer else Ink.Elevated)
                            .clickable(role = Role.Button) { onChoose(c) }
                            .semantics { selected = i == chosen }
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(c.icon, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
                        Text(c.label, color = Ink.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        c.hint?.let { Text(it, color = Ink.Faint, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
                    }
                }
            }
        }
    }
}

private val RowHeight = 44.dp
