package com.gabriele.pallino.ui.capture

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
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.personKey
import com.gabriele.pallino.data.settings.DayPart
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.cap
import com.gabriele.pallino.logic.dateWordFor
import com.gabriele.pallino.logic.dayChoice
import com.gabriele.pallino.logic.formatTime
import com.gabriele.pallino.logic.mentionOf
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
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.reminderLabel
import com.gabriele.pallino.logic.reminderSuggestions
import com.gabriele.pallino.logic.reminderTyped
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.durationSuggestions
import com.gabriele.pallino.logic.timeWordFor
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.LocalToday
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.notes.listStyleIcon
import com.gabriele.pallino.ui.notes.listStyleLabel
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

// compiled once, not at every call
private val SPACES = Regex("\\s+")


/** What a quick toggle for what is typed opens: a sheet from a tile, or its choices above a task's bar; they write it in the text. */
internal enum class Shortcut { Date, Priority, Reminder, Deadline, Duration, Tags, Person, Place, Repeat, InsertDate, Template, ListStyle }

/** What Repeat offers, as it is written. */
private val REPEATS = listOf(
    RepeatUnit.Day to "every day", RepeatUnit.Weekday to "every weekday", RepeatUnit.Week to "every week",
    RepeatUnit.Month to "every month", RepeatUnit.Year to "every year",
)

/** The Markdown a to-do starts with. */
internal const val TODO_MARKER = "- [ ] "


/** The templates whose text can be put in a note, the space's first. */
internal fun usableTemplates(ui: CaptureUiState): List<Note> =
    ui.notes.filter { it.isTemplate && it.body.isNotBlank() }.sortedBy { it.space != ui.space?.id }

/**
 * The quick toggles for what is typed, next to Project. Each writes in the text what would be typed (tomorrow, !!!,
 * #tag, ;evening…), so the text stays the one place what is written is read from. A task has one for each shortcut;
 * a note its #tags, the date, a to-do, the templates and the text of a photo; a list its #tags and the date, in its
 * title. The screen puts them in the order set in Profile.
 */
internal fun shortcutTiles(
    mode: AddMode, parse: TaskParse, state: CaptureState, ui: CaptureUiState, today: LocalDate,
    open: (Shortcut) -> Unit, startTodo: () -> Unit,
    /** Opens the photo picker, to write the photo's text in the note; [readingPhoto] while it is read. */
    readPhoto: () -> Unit = {}, readingPhoto: Boolean = false,
    /** The shortcut whose choices are open above a task's bar: its button shows it. */
    opened: Shortcut? = null,
): Map<QuickToggle, Tile> {
    fun tile(t: QuickToggle, set: Boolean, sub: String, onClick: () -> Unit) = t to Tile(quickToggleLabel(t), quickToggleIcon(t), set, sub, onClick = onClick)
    // a task's: it opens [s], on a sheet from a tile or above the bar
    fun shortcut(t: QuickToggle, s: Shortcut, set: Boolean, sub: String) =
        t to Tile(quickToggleLabel(t), quickToggleIcon(t), set, sub, open = s == opened) { open(s) }
    val date = shortcut(QuickToggle.Date, Shortcut.InsertDate, false, today.format(NOTE_DATE))
    return when (mode) {
        AddMode.Task -> {
            val who = ui.withPerson(parse.toTask(ui.space?.id ?: SpaceId(""))).who
            mapOf(
                shortcut(QuickToggle.Date, Shortcut.Date, parse.dateSet, parse.dateVal.ifEmpty { "None" }),
                shortcut(QuickToggle.Priority, Shortcut.Priority, parse.prio != null, parse.prioVal.ifEmpty { "None" }),
                shortcut(QuickToggle.Reminder, Shortcut.Reminder, parse.reminders.isNotEmpty(), parse.reminders.firstOrNull()?.let { reminderLabel(it, today) } ?: "None"),
                shortcut(QuickToggle.Deadline, Shortcut.Deadline, parse.deadlineSet, parse.deadlineVal.ifEmpty { "None" }),
                shortcut(QuickToggle.Duration, Shortcut.Duration, parse.duration != null, parse.duration?.let(::durationLabel) ?: "None"),
                shortcut(QuickToggle.Tags, Shortcut.Tags, parse.tags.isNotEmpty(), parse.tagVal.ifEmpty { "None" }),
                shortcut(QuickToggle.Person, Shortcut.Person, parse.who != null, if (who.isEmpty()) "None" else whoLabel(who).cap()),
                shortcut(QuickToggle.Place, Shortcut.Place, parse.location != null, parse.locVal.ifEmpty { "None" }),
                shortcut(QuickToggle.Repeat, Shortcut.Repeat, parse.recurrence != null, parse.recurrence?.label ?: "Never"),
            )
        }
        AddMode.Note -> listOfNotNull(
            tagsTile(noteTags(state.body.text), open, opened),
            date,
            tile(QuickToggle.Todo, false, TODO_MARKER.trim(), onClick = startTodo),
            tile(QuickToggle.Photo, readingPhoto, if (readingPhoto) "Reading…" else "Its text") { if (!readingPhoto) readPhoto() },
            usableTemplates(ui).takeIf { it.isNotEmpty() }?.let { t ->
                tile(QuickToggle.Template, false, "${t.size} " + if (t.size == 1) "template" else "templates") { open(Shortcut.Template) }
            },
        ).toMap()
        AddMode.Bookmark -> mapOf(tagsTile(noteTags(state.body.text), open, opened), date)
        AddMode.List -> mapOf(tagsTile(noteTags(state.title.text), open, opened), date)
    }
}

private fun tagsTile(tags: List<String>, open: (Shortcut) -> Unit, opened: Shortcut?) = QuickToggle.Tags to Tile(
    quickToggleLabel(QuickToggle.Tags), quickToggleIcon(QuickToggle.Tags), tags.isNotEmpty(),
    if (tags.isEmpty()) "None" else "#" + tags[0] + if (tags.size > 1) " +${tags.size - 1}" else "",
    open = opened == Shortcut.Tags,
) { open(Shortcut.Tags) }

/** Writes [s] as the task, the cursor at its end: a step of Undo of its own. */
private fun CaptureState.writeTask(s: String) {
    text = TextFieldValue(s, TextRange(s.length))
}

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
 * What [shortcut] offers, writing in what [state] holds (a task's text, a note's text, a list's title). [pickDay] and
 * [pickTime] open the calendar and the clock, with what to do with the day or time picked; [close] closes what it is
 * shown in.
 */
internal fun shortcutContent(
    shortcut: Shortcut, mode: AddMode, parse: TaskParse, state: CaptureState, ui: CaptureUiState, cur: Space,
    today: LocalDate, clock: Clock,
    pickDay: (onPick: (LocalDate) -> Unit) -> Unit,
    pickTime: (initial: LocalTime, onPick: (LocalTime) -> Unit) -> Unit,
    close: () -> Unit,
): ShortcutContent {
    fun task(s: String) = state.writeTask(s)
    fun body(e: TextEdit) {
        state.body = TextFieldValue(e.text, TextRange(e.cursor))
    }
    fun title(s: String) {
        state.title = TextFieldValue(s, TextRange(s.length))
    }
    // what is written at the cursor of a note's text, or at the end of a list's title
    fun putWord(word: String) = if (mode == AddMode.List) title(insertWord(state.title.text, state.title.text.length, state.title.text.length, word).text)
    else body(insertWord(state.body.text, state.body.selection.min, state.body.selection.max, word))
    val days = listOf("Today" to "today", "Tomorrow" to "tomorrow")

    return when (shortcut) {
        Shortcut.Date -> {
            val offered = days + ("This weekend" to "sat") + ("Next week" to "next week")
            val on = dayChoice(parse.dateWord, offered.map { it.second }, today)
            val time = parse.time?.let(::formatTime)
            ShortcutContent(
                "Date", stayOpen = true,
                onRemove = if (parse.dateSet) ({ task(parse.withoutDate()) }) else null,
                groups = listOf(
                    ChoiceGroup("Day", offered.mapIndexed { i, (label, word) ->
                        Choice(label, AppIcons.Cal, i == on) { task(parse.withDate(word)) }
                    } + Choice("Pick a date…", AppIcons.CalSmall, closes = false) { pickDay { d -> task(parse.withDate(dateWordFor(d, today))) } }),
                    ChoiceGroup("Time", DayPart.entries.map { part ->
                        val at = ui.preferences.dayParts.at(part)
                        // labelled as it is written: "at 21:00"
                        Choice("${part.name} · ${timeWordFor(at)}", AppIcons.Clock, time == formatTime(timeWordFor(at))) { task(parse.withTime(timeWordFor(at))) }
                    } + Choice("Pick a time…", AppIcons.Clock, closes = false) {
                        pickTime(ui.preferences.dayParts.morning) { t -> task(parse.withTime(timeWordFor(t))) }
                    }),
                ),
            )
        }
        Shortcut.Deadline -> {
            val offered = days + ("Friday" to "fri") + ("Next week" to "next week")
            val on = dayChoice(parse.deadlineWord, offered.map { it.second }, today)
            val time = parse.deadlineAt?.let(::formatTime)
            ShortcutContent(
                "Deadline", stayOpen = true,
                onRemove = if (parse.deadlineSet) ({ task(parse.withDeadline(null)) }) else null,
                groups = listOf(
                    ChoiceGroup("By", offered.mapIndexed { i, (label, word) ->
                        Choice(label, AppIcons.Deadline, i == on) { task(parse.withDeadline(word, parse.deadlineAt)) }
                    } + Choice("Pick a date…", AppIcons.CalSmall, closes = false) {
                        pickDay { d -> task(parse.withDeadline(dateWordFor(d, today), parse.deadlineAt)) }
                    }),
                    ChoiceGroup("Time", listOf("12:00", "18:00", "23:59").map { t ->
                        Choice(t, AppIcons.Clock, time == formatTime(t)) { task(parse.withDeadline(parse.deadlineWord, t)) }
                    } + Choice("Pick a time…", AppIcons.Clock, closes = false) {
                        pickTime(LocalTime.NOON) { t -> task(parse.withDeadline(parse.deadlineWord, timeWordFor(t))) }
                    }),
                ),
            )
        }
        Shortcut.Priority -> ShortcutContent(
            "Priority",
            onRemove = if (parse.prio != null) ({ task(parse.withPrio(null)) }) else null,
            groups = listOf(ChoiceGroup(null, (1..3).map { p -> Choice(prioLabel(p), AppIcons.FlagFilled, parse.prio == p) { task(parse.withPrio(p)) } })),
        )
        Shortcut.Reminder -> {
            val now = parse.reminders.firstOrNull()
            ShortcutContent(
                "Reminder",
                onRemove = if (now != null) ({ task(parse.withReminder(null)) }) else null,
                groups = listOf(ChoiceGroup(null, reminderSuggestions("", hasDate = parse.dateSet).map { (label, token) ->
                    Choice(label, AppIcons.Bell, now != null && reminderTyped(token) == now) { task(parse.withReminder(token)) }
                })),
            )
        }
        Shortcut.Duration -> ShortcutContent(
            "Duration",
            onRemove = if (parse.duration != null) ({ task(parse.withDuration(null)) }) else null,
            groups = listOf(ChoiceGroup(null, durationSuggestions("").map { d ->
                Choice(durationLabel(d), AppIcons.Hourglass, parse.duration == d) { task(parse.withDuration(d)) }
            })),
        )
        Shortcut.Repeat -> ShortcutContent(
            "Repeat",
            onRemove = if (parse.recurrence != null) ({ task(parse.withRepeat(null)) }) else null,
            groups = listOf(ChoiceGroup(null, REPEATS.map { (unit, phrase) ->
                val r = parse.recurrence
                Choice(phrase.cap(), AppIcons.Repeat, r != null && r.unit == unit && r.interval == 1) { task(parse.withRepeat(phrase)) }
            })),
        )
        Shortcut.Person -> {
            val who = ui.withPerson(parse.toTask(cur.id)).who
            val people = cur.people.map { it.name }
            ShortcutContent(
                "Person",
                onRemove = if (parse.who != null) ({ task(parse.withPerson(null)) }) else null,
                groups = listOf(ChoiceGroup(null, listOf(Choice("You", AppIcons.User, who == ME) { task(parse.withPerson("me")) }) +
                    people.map { name -> Choice(name, AppIcons.Person, personKey(who) == personKey(name)) { task(parse.withPerson(mentionOf(name, people))) } })),
            )
        }
        Shortcut.Place -> ShortcutContent(
            "Place",
            onRemove = if (parse.location != null) ({ task(parse.withPlace(null)) }) else null,
            groups = listOf(ChoiceGroup(null, ui.placeNames.map { p -> Choice(p, AppIcons.Place, parse.locVal.equals(p, ignoreCase = true)) { task(parse.withPlace(p)) } })),
            empty = "None known yet: type where after “at”",
        )
        Shortcut.Tags -> {
            // a task's tags are in its text, a note's in its text, a list's in its title
            val written = when (mode) {
                AddMode.Task -> parse.tagsWritten
                AddMode.Note, AddMode.Bookmark -> noteTags(state.body.text)
                AddMode.List -> noteTags(state.title.text)
            }
            val has = { t: String -> written.any { it.equals(t, ignoreCase = true) } }
            fun add(t: String) {
                when (mode) {
                    AddMode.Task -> task(parse.withTag(t))
                    AddMode.Note, AddMode.Bookmark -> withTagLine(state.body.text, t).let { body(TextEdit(it, it.length)) }
                    AddMode.List -> title(withTagAtEnd(state.title.text, t))
                }
            }
            fun remove(t: String) {
                if (mode == AddMode.Task) {
                    task(parse.withoutTag(t))
                    return
                }
                if (mode == AddMode.List) {
                    if (hasTag(state.title.text, t)) title(withoutTagWritten(state.title.text, t))
                } else if (hasTag(state.body.text, t)) withoutTagWritten(state.body.text, t).let { body(TextEdit(it, it.length)) }
            }
            ShortcutContent(
                "Tags", stayOpen = true,
                groups = listOf(ChoiceGroup(null, (written + ui.tags).distinctBy { it.lowercase() }.map { t ->
                    Choice("#$t", AppIcons.Tag, has(t)) { if (has(t)) remove(t) else add(t) }
                })),
                empty = "None yet: type one after #",
            )
        }
        // a list's ticks, dots or numbers
        Shortcut.ListStyle -> ShortcutContent(
            "Style",
            groups = listOf(ChoiceGroup(null, ListStyle.entries.map { st ->
                Choice(listStyleLabel(st), listStyleIcon(st), state.list.style == st) { state.list.style = st }
            })),
        )
        Shortcut.InsertDate -> ShortcutContent(
            "Date",
            groups = listOf(ChoiceGroup(null, listOf(
                LocalDate.now(clock).format(NOTE_DATE).let { d -> Choice(d, AppIcons.CalSmall) { putWord(d) } },
                LocalDateTime.now(clock).format(NOTE_DATE_TIME).let { d -> Choice(d, AppIcons.Clock) { putWord(d) } },
                Choice("Pick a date…", AppIcons.Cal, closes = false) { pickDay { d -> putWord(d.format(NOTE_DATE)); close() } },
            ))),
        )
        Shortcut.Template -> {
            val templates = usableTemplates(ui)
            ShortcutContent(
                "Template",
                groups = listOf(ChoiceGroup(null, templates.map { n ->
                    // two of the same name say which space they are in
                    val where = if (templates.count { it.title.equals(n.title, ignoreCase = true) } > 1) ui.spaces.firstOrNull { it.id == n.space }?.name?.let { " · $it" }.orEmpty() else ""
                    Choice(n.title + where, AppIcons.Template) {
                        state.preview = false
                        // its "@date" and "@datetime" become today's
                        body(insertBlock(state.body.text, state.body.selection.min, state.body.selection.max, fillTemplateDates(n.body, LocalDateTime.now(clock))))
                    }
                })),
            )
        }
    }
}

/**
 * The choices of the shortcut open on a task's bar, right above it: a row for each group, scrolled sideways, Remove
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

/** What opens above a task's bar: rounded, the colour of the panels of tiles. */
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
internal class Choice(val label: String, val icon: ImageVector, val selected: Boolean = false, val closes: Boolean = true, val onPick: () -> Unit)

/** Choices under a title (none: the shortcut's own). */
internal class ChoiceGroup(val title: String?, val choices: List<Choice>)

/**
 * The calendar of a choice above a task's bar: over Add, as a dialog looks, but in Add's own window. A window of its
 * own, opening, would bring back up for a moment the keyboard just put down for it. Set writes the day picked;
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

/** The clock of a choice above a task's bar, over Add as [DayPickerOverlay] is, starting at [initial]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerOverlay(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
    PickerOverlay("Select time", onDismiss, onSet = { onPick(LocalTime.of(state.hour, state.minute)) }) {
        TimePicker(state = state, modifier = Modifier.padding(top = 24.dp))
    }
}

/** A picker over Add, fading in: the page dimmed around it, and Cancel and Set under it. */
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
