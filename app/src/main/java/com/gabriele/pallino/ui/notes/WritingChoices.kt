package com.gabriele.pallino.ui.notes

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.notes.NOTE_DATE
import com.gabriele.pallino.logic.notes.NOTE_DATE_TIME
import com.gabriele.pallino.logic.notes.TextEdit
import com.gabriele.pallino.logic.notes.fillTemplateDates
import com.gabriele.pallino.logic.notes.hasTag
import com.gabriele.pallino.logic.notes.insertBlock
import com.gabriele.pallino.logic.notes.insertWord
import com.gabriele.pallino.logic.notes.withTagAtEnd
import com.gabriele.pallino.logic.notes.withTagLine
import com.gabriele.pallino.logic.notes.withoutTagWritten
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.LocalToday
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.container
import com.gabriele.pallino.ui.theme.ink
import com.gabriele.pallino.ui.theme.main
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/*
 * The choices a shortcut opens right above a bar, the same on Add and on a note's page: chips in rows that scroll
 * sideways, and the calendar and the clock some of them open, over the page.
 */

/**
 * What a shortcut offers above the bar: its choices, and Remove once something is written (what the choices don't
 * have is typed in the text). It stays open for more ([stayOpen]: a day then a time, tags); [empty] says what to do
 * when it has no choices.
 */
internal class ShortcutContent(
    val title: String,
    val groups: List<ChoiceGroup>,
    val onRemove: (() -> Unit)? = null,
    val stayOpen: Boolean = false,
    val empty: String? = null,
)

/**
 * The choices of the shortcut open on a bar (Add's, a note's page), right above it: a row for each group, scrolled sideways, Remove
 * once something is written and Done when it stays open for more. It goes up and down with the bar, over the
 * keyboard or at the bottom, and the keyboard stays where it is. A choice closes it ([onClose]), unless it stays open.
 */
@Composable
internal fun BarPanel(content: ShortcutContent, cur: Space, onClose: () -> Unit, modifier: Modifier = Modifier) = PanelSurface(modifier) {
    val groups = content.groups.filter { it.choices.isNotEmpty() }
    // the last row ends with Remove and Done
    @Composable
    fun RowScope.Ends() {
        content.onRemove?.let { remove ->
            PanelChip("Remove", AppIcons.Close, false, cur, chip = true) { remove(); if (!content.stayOpen) onClose() }
        }
        if (content.stayOpen) PanelChip("Done", AppIcons.Check, false, cur, chip = true, onClick = onClose)
    }
    if (groups.isEmpty()) {
        ChipRow(content.title) {
            content.empty?.let { Text(it, color = Ink.Faint, fontSize = 13.sp, maxLines = 1) }
            Ends()
        }
    }
    groups.forEachIndexed { i, g ->
        ChipRow(g.title ?: content.title) {
            g.choices.forEach { c ->
                PanelChip(c.label, c.icon, c.selected, cur) {
                    c.onPick()
                    if (c.closes && !content.stayOpen) onClose()
                }
            }
            if (i == groups.lastIndex) Ends()
        }
    }
}

/** What opens above a bar: rounded, the colour of a panel. */
@Composable
internal fun PanelSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.Surface).padding(vertical = 4.dp), content = content)

/** A row of chips under its name, scrolled sideways: a shortcut's choices, or what is being typed could be. */
@Composable
internal fun ChipRow(title: String, modifier: Modifier = Modifier, height: Dp = 52.dp, content: @Composable RowScope.() -> Unit) = Row(
    modifier
        .fillMaxWidth()
        .height(height)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    Text(title, color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
    content()
}

/** A choice in a [ChipRow]: in the space's colours, ticked when it is what is written; [chip] grey (Remove, Done). */
@Composable
internal fun PanelChip(label: String, icon: ImageVector, selected: Boolean, cur: Space, chip: Boolean = false, onClick: () -> Unit) = Pill(
    onClick = onClick,
    background = when {
        selected -> cur.main
        chip -> Ink.Chip
        else -> cur.container
    },
    startPad = 12.dp, endPad = 14.dp,
    modifier = Modifier.semantics { this.selected = selected },
) {
    val fg = when {
        selected -> Color.White
        chip -> Ink.Text
        else -> cur.ink
    }
    Icon(if (selected) AppIcons.Check else icon, null, tint = fg, modifier = Modifier.size(18.dp))
    Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
}

/** One choice of a shortcut; one that opens a picker ([closes] false) leaves the choices open. */
internal class BarChoice(val label: String, val icon: ImageVector, val selected: Boolean = false, val closes: Boolean = true, val onPick: () -> Unit)

/** Choices under a title (none: the shortcut's own). */
internal class ChoiceGroup(val title: String?, val choices: List<BarChoice>)

/**
 * The calendar of a choice above a bar: over the page, as a dialog looks, but in the page's own window. A window of
 * its own, opening, would bring back up for a moment the keyboard just put down for it. Set writes the day picked;
 * Cancel, Back or a tap around it close it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPickerOverlay(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = LocalToday.current
    val state = rememberDatePickerState(initialSelectedDateMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    PickerOverlay("Select date", onDismiss, onSet = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }) {
        DatePicker(state = state, colors = DatePickerDefaults.colors(containerColor = AlertDialogDefaults.containerColor))
    }
}

/** The clock of a choice above a bar, over the page as [DayPickerOverlay] is, starting at [initial]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerOverlay(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
    PickerOverlay("Select time", onDismiss, onSet = { onPick(LocalTime.of(state.hour, state.minute)) }) {
        TimePicker(state = state, modifier = Modifier.padding(top = 24.dp))
    }
}

/** A picker over the page, fading in: the page dimmed around it, and Cancel and Set under it. */
@Composable
private fun PickerOverlay(title: String, onDismiss: () -> Unit, onSet: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(shown, enter = fadeIn(tween(150))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = null, indication = null, onClickLabel = "Close", onClick = onDismiss)
                .semantics { paneTitle = title },
            contentAlignment = Alignment.Center,
        ) {
            Surface(shape = RoundedCornerShape(28.dp), color = AlertDialogDefaults.containerColor, modifier = Modifier.padding(16.dp).widthIn(max = 360.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    content()
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        TextButton(onClick = { onSet(); onDismiss() }) { Text("Set") }
                    }
                }
            }
        }
    }
}

/** What a note's text, a list's title or a bookmark's notes take from the choices above their bar. */
internal enum class TextChoice { Tags, Date, Template }

/**
 * The choices of [choice] for a text that isn't a task ([text], written with [write]): its #tags (on their own line in
 * a note, at the end of a list's title: [atEnd]), today's date or the time now (at the cursor; at the end of a title),
 * or a template's text at the cursor, its "@date" and "@datetime" now. [spaceTags] are the space's, the most used
 * first; [templates] the ones there are, told apart by their [spaces] when two have the same name. The same on Add and
 * on a note's page.
 */
internal fun textChoices(
    choice: TextChoice, text: TextFieldValue, write: (TextFieldValue) -> Unit, atEnd: Boolean,
    spaceTags: List<String>, templates: List<Note>, spaces: List<Space>, clock: Clock,
    pickDay: (onPick: (LocalDate) -> Unit) -> Unit, close: () -> Unit,
): ShortcutContent {
    fun put(e: TextEdit) = write(TextFieldValue(e.text, TextRange(e.cursor)))
    fun putWord(word: String) = put(
        if (atEnd) insertWord(text.text, text.text.length, text.text.length, word) else insertWord(text.text, text.selection.min, text.selection.max, word),
    )
    return when (choice) {
        TextChoice.Tags -> {
            val written = noteTags(text.text)
            val has = { t: String -> written.any { it.equals(t, ignoreCase = true) } }
            fun add(t: String) = (if (atEnd) withTagAtEnd(text.text, t) else withTagLine(text.text, t)).let { put(TextEdit(it, it.length)) }
            fun remove(t: String) {
                if (hasTag(text.text, t)) withoutTagWritten(text.text, t).let { put(TextEdit(it, it.length)) }
            }
            ShortcutContent(
                "Tags", stayOpen = true,
                groups = listOf(ChoiceGroup(null, (written + spaceTags).distinctBy { it.lowercase() }.map { t ->
                    BarChoice("#$t", AppIcons.Tag, has(t)) { if (has(t)) remove(t) else add(t) }
                })),
                empty = "None yet: type one after #",
            )
        }
        TextChoice.Date -> ShortcutContent(
            "Date",
            groups = listOf(ChoiceGroup(null, listOf(
                LocalDate.now(clock).format(NOTE_DATE).let { d -> BarChoice(d, AppIcons.CalSmall) { putWord(d) } },
                LocalDateTime.now(clock).format(NOTE_DATE_TIME).let { d -> BarChoice(d, AppIcons.Clock) { putWord(d) } },
                BarChoice("Pick a date…", AppIcons.Cal, closes = false) { pickDay { d -> putWord(d.format(NOTE_DATE)); close() } },
            ))),
        )
        TextChoice.Template -> ShortcutContent(
            "Template",
            groups = listOf(ChoiceGroup(null, templates.map { n ->
                // two of the same name say which space they are in
                val where = if (templates.count { it.title.equals(n.title, ignoreCase = true) } > 1) spaces.firstOrNull { it.id == n.space }?.name?.let { " · $it" }.orEmpty() else ""
                BarChoice(n.title + where, AppIcons.Template) {
                    put(insertBlock(text.text, text.selection.min, text.selection.max, fillTemplateDates(n.body, LocalDateTime.now(clock))))
                }
            })),
        )
    }
}

/** A list's ticks, dots or numbers, [current] ticked; [set] puts another. The same on Add and on the list's page. */
internal fun listStyleChoices(current: ListStyle, set: (ListStyle) -> Unit): ShortcutContent = ShortcutContent(
    "Style",
    groups = listOf(ChoiceGroup(null, ListStyle.entries.map { st -> BarChoice(listStyleLabel(st), listStyleIcon(st), current == st) { set(st) } })),
)

/** How long the calendar or the clock, asked for while the keyboard is up, waits for it to be down, at most. */
private const val KEYBOARD_DOWN_MS = 600L

/**
 * The calendar and the clock the choices above a bar open ([day], [time], with what to do with what is picked), over
 * the page: [PickerLayer] shows them. Asked for while the keyboard is up ([open]), the keyboard goes down first and the
 * picker comes up after, not under it; [back] brings the writing back once it closes.
 */
@Stable
internal class Pickers {
    var day by mutableStateOf<((LocalDate) -> Unit)?>(null)
    var time by mutableStateOf<Pair<LocalTime, (LocalTime) -> Unit>?>(null)
    internal var waiting by mutableStateOf<(() -> Unit)?>(null)
    internal var back: (() -> Unit)? = null

    /** [show] (the calendar or the clock) at once with the keyboard down; else once it is down, [back] after it closes. */
    fun open(keyboardUp: Boolean, hideKeyboard: () -> Unit, back: (() -> Unit)?, show: () -> Unit) {
        if (!keyboardUp) return show()
        this.back = back
        hideKeyboard()
        waiting = show
    }
}

/** The pickers of [pickers], over the page: in a box as big as it, last in it. */
@Composable
internal fun PickerLayer(pickers: Pickers) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    LaunchedEffect(pickers.waiting) {
        val show = pickers.waiting ?: return@LaunchedEffect
        // the keyboard all the way down: the picker is heavy to make, and made sooner it would stop the keyboard
        // halfway. One plugged in has none on screen to wait for, so not for long
        withTimeoutOrNull(KEYBOARD_DOWN_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
        // the text lets go of the focus, now that the keyboard is down: kept, it brings the keyboard back up for a
        // moment as the picker comes; [Pickers.back] gives it back when the picker closes
        focus.clearFocus()
        pickers.waiting = null
        show()
    }
    fun closed() {
        pickers.back?.invoke()
        pickers.back = null
    }
    pickers.day?.let { pick -> DayPickerOverlay(onPick = pick, onDismiss = { pickers.day = null; closed() }) }
    pickers.time?.let { (initial, pick) -> TimePickerOverlay(initial, onPick = pick, onDismiss = { pickers.time = null; closed() }) }
}
