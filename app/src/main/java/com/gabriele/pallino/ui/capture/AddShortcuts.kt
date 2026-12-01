package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.reminderLabel
import com.gabriele.pallino.logic.reminderSuggestions
import com.gabriele.pallino.logic.reminderTyped
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.durationSuggestions
import com.gabriele.pallino.logic.timeWordFor
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.notes.listStyleChoices
import com.gabriele.pallino.ui.notes.textChoices
import com.gabriele.pallino.ui.notes.TextChoice
import com.gabriele.pallino.ui.notes.ChoiceGroup
import com.gabriele.pallino.ui.notes.BarChoice
import com.gabriele.pallino.ui.notes.ShortcutContent
import com.gabriele.pallino.ui.notes.listStyleIcon
import com.gabriele.pallino.ui.notes.listStyleLabel
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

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
    val days = listOf("Today" to "today", "Tomorrow" to "tomorrow")
    // a note's text and a bookmark's notes, or a list's title: the same choices as on a note's page
    fun textChoice(c: TextChoice): ShortcutContent {
        val list = mode == AddMode.List
        return textChoices(
            c, if (list) state.title else state.body,
            write = { v ->
                if (list) state.title = v else {
                    state.preview = false
                    state.body = v
                }
            },
            atEnd = list, spaceTags = ui.tags, templates = usableTemplates(ui), spaces = ui.spaces, clock = clock,
            pickDay = pickDay, close = close,
        )
    }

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
                        BarChoice(label, AppIcons.Cal, i == on) { task(parse.withDate(word)) }
                    } + BarChoice("Pick a date…", AppIcons.CalSmall, closes = false) { pickDay { d -> task(parse.withDate(dateWordFor(d, today))) } }),
                    ChoiceGroup("Time", DayPart.entries.map { part ->
                        val at = ui.preferences.dayParts.at(part)
                        // labelled as it is written: "at 21:00"
                        BarChoice("${part.name} · ${timeWordFor(at)}", AppIcons.Clock, time == formatTime(timeWordFor(at))) { task(parse.withTime(timeWordFor(at))) }
                    } + BarChoice("Pick a time…", AppIcons.Clock, closes = false) {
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
                        BarChoice(label, AppIcons.Deadline, i == on) { task(parse.withDeadline(word, parse.deadlineAt)) }
                    } + BarChoice("Pick a date…", AppIcons.CalSmall, closes = false) {
                        pickDay { d -> task(parse.withDeadline(dateWordFor(d, today), parse.deadlineAt)) }
                    }),
                    ChoiceGroup("Time", listOf("12:00", "18:00", "23:59").map { t ->
                        BarChoice(t, AppIcons.Clock, time == formatTime(t)) { task(parse.withDeadline(parse.deadlineWord, t)) }
                    } + BarChoice("Pick a time…", AppIcons.Clock, closes = false) {
                        pickTime(LocalTime.NOON) { t -> task(parse.withDeadline(parse.deadlineWord, timeWordFor(t))) }
                    }),
                ),
            )
        }
        Shortcut.Priority -> ShortcutContent(
            "Priority",
            onRemove = if (parse.prio != null) ({ task(parse.withPrio(null)) }) else null,
            groups = listOf(ChoiceGroup(null, (1..3).map { p -> BarChoice(prioLabel(p), AppIcons.FlagFilled, parse.prio == p) { task(parse.withPrio(p)) } })),
        )
        Shortcut.Reminder -> {
            val now = parse.reminders.firstOrNull()
            ShortcutContent(
                "Reminder",
                onRemove = if (now != null) ({ task(parse.withReminder(null)) }) else null,
                groups = listOf(ChoiceGroup(null, reminderSuggestions("", hasDate = parse.dateSet).map { (label, token) ->
                    BarChoice(label, AppIcons.Bell, now != null && reminderTyped(token) == now) { task(parse.withReminder(token)) }
                })),
            )
        }
        Shortcut.Duration -> ShortcutContent(
            "Duration",
            onRemove = if (parse.duration != null) ({ task(parse.withDuration(null)) }) else null,
            groups = listOf(ChoiceGroup(null, durationSuggestions("").map { d ->
                BarChoice(durationLabel(d), AppIcons.Hourglass, parse.duration == d) { task(parse.withDuration(d)) }
            })),
        )
        Shortcut.Repeat -> ShortcutContent(
            "Repeat",
            onRemove = if (parse.recurrence != null) ({ task(parse.withRepeat(null)) }) else null,
            groups = listOf(ChoiceGroup(null, REPEATS.map { (unit, phrase) ->
                val r = parse.recurrence
                BarChoice(phrase.cap(), AppIcons.Repeat, r != null && r.unit == unit && r.interval == 1) { task(parse.withRepeat(phrase)) }
            })),
        )
        Shortcut.Person -> {
            val who = ui.withPerson(parse.toTask(cur.id)).who
            val people = cur.people.map { it.name }
            ShortcutContent(
                "Person",
                onRemove = if (parse.who != null) ({ task(parse.withPerson(null)) }) else null,
                groups = listOf(ChoiceGroup(null, listOf(BarChoice("You", AppIcons.User, who == ME) { task(parse.withPerson("me")) }) +
                    people.map { name -> BarChoice(name, AppIcons.Person, personKey(who) == personKey(name)) { task(parse.withPerson(mentionOf(name, people))) } })),
            )
        }
        Shortcut.Place -> ShortcutContent(
            "Place",
            onRemove = if (parse.location != null) ({ task(parse.withPlace(null)) }) else null,
            groups = listOf(ChoiceGroup(null, ui.placeNames.map { p -> BarChoice(p, AppIcons.Place, parse.locVal.equals(p, ignoreCase = true)) { task(parse.withPlace(p)) } })),
            empty = "None known yet: type where after “at”",
        )
        Shortcut.Tags -> if (mode != AddMode.Task) textChoice(TextChoice.Tags) else {
            // a task's tags are in its text
            val written = parse.tagsWritten
            val has = { t: String -> written.any { it.equals(t, ignoreCase = true) } }
            ShortcutContent(
                "Tags", stayOpen = true,
                groups = listOf(ChoiceGroup(null, (written + ui.tags).distinctBy { it.lowercase() }.map { t ->
                    BarChoice("#$t", AppIcons.Tag, has(t)) { if (has(t)) task(parse.withoutTag(t)) else task(parse.withTag(t)) }
                })),
                empty = "None yet: type one after #",
            )
        }
        // a list's ticks, dots or numbers
        Shortcut.ListStyle -> listStyleChoices(state.list.style) { state.list.style = it }
        Shortcut.InsertDate -> textChoice(TextChoice.Date)
        Shortcut.Template -> textChoice(TextChoice.Template)
    }
}

