package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.personKey
import me.pallino.logic.TaskMark
import me.pallino.logic.add.formatTime
import me.pallino.logic.mentionOf
import me.pallino.logic.pool.PoolLine
import me.pallino.logic.pool.PoolTag
import me.pallino.logic.pool.hourAlone
import me.pallino.logic.pool.plainDayWord
import me.pallino.logic.pool.slug
import me.pallino.logic.pool.tagKey
import me.pallino.logic.prioLabel
import me.pallino.logic.reminderLabel
import me.pallino.logic.reminderSuggestions
import me.pallino.logic.reminderTyped
import me.pallino.logic.tasks.durationLabel
import me.pallino.logic.tasks.durationSuggestions
import me.pallino.logic.tasks.durationToken
import me.pallino.logic.timeOf
import me.pallino.logic.timeWordFor
import me.pallino.ui.AppIcons
import me.pallino.ui.DayPickerDialog
import me.pallino.ui.LocalClock
import me.pallino.ui.LocalToday
import me.pallino.ui.capture.hue
import me.pallino.ui.profile.TimeDialog
import me.pallino.ui.theme.Ink

/** What a task can have, in the order of the chips. [mark] is the colour its words have on the line. */
private enum class TaskPart(val label: String, val icon: ImageVector, val mark: TaskMark) {
    Date("Date", AppIcons.Cal, TaskMark.Day), Time("Time", AppIcons.Clock, TaskMark.Time), Priority("Priority", AppIcons.Flag, TaskMark.Priority),
    Project("Project", AppIcons.Folder, TaskMark.Tag), Person("Person", AppIcons.Person, TaskMark.Person), Reminder("Reminder", AppIcons.Bell, TaskMark.Reminder),
    Deadline("Deadline", AppIcons.Deadline, TaskMark.Deadline), Duration("Duration", AppIcons.Hourglass, TaskMark.Duration), Repeat("Repeat", AppIcons.Repeat, TaskMark.Repeat),
}

/** A choice of a part: what it writes, or what it opens to pick from. */
private class PartChoice(val label: String, val on: Boolean = false, val opens: (() -> Unit)? = null, val text: () -> String = { "" })

private val HOURS = listOf("9:00", "13:00", "18:00", "21:00")
private val REPEATS = listOf("every day", "every weekday", "every week", "every month", "every year")

/**
 * All a task can have, on one row right over the keyboard: each chip its name or, once the [line] says it, what it says. A
 * tap opens a small menu on the chip, the keyboard staying up, and a choice writes in the line what could be typed there
 * ([onWrite]). [space] is where the task goes, for the people in it; [lineHeight], of the line over the chips, is what a menu
 * leaves in sight.
 */
@Composable
internal fun TaskChips(line: PoolLine, tags: List<PoolTag>, space: Space?, lineHeight: () -> Int, onWrite: (String) -> Unit) {
    val today = LocalToday.current
    val clock = LocalClock.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val t = remember(line) { line.task(SpaceId("")) }
    var open by remember { mutableStateOf<TaskPart?>(null) }
    // the part a day, or an hour, is being picked for
    var pickingDay by remember { mutableStateOf<TaskPart?>(null) }
    var pickingTime by remember { mutableStateOf(false) }
    val people = space?.people.orEmpty().map { it.name }
    val parts = TaskPart.entries.filter { (it != TaskPart.Project || tags.isNotEmpty()) && (it != TaskPart.Person || people.isNotEmpty()) }

    fun hour(time: String) = clockLabel(time, hours24)
    fun said(part: TaskPart): String? = when (part) {
        TaskPart.Date -> t.day?.let { dayOf(it, today) }
        TaskPart.Time -> t.time.takeIf { it.isNotEmpty() }?.let(::hour)
        TaskPart.Priority -> t.prio.takeIf { it in 1..3 }?.let(::prioLabel)
        TaskPart.Project -> line.name?.let { "#$it" }
        TaskPart.Person -> line.who?.let { who -> people.firstOrNull { personKey(mentionOf(it, people)) == personKey(who) } ?: "@$who" }
        TaskPart.Reminder -> t.reminders.firstOrNull()?.let { reminderLabel(it, today, ::hour) }
        TaskPart.Deadline -> t.deadline?.let { dayOf(it, today) + if (t.deadlineTime.isEmpty()) "" else " " + hour(t.deadlineTime) }
        TaskPart.Duration -> t.duration?.let { durationLabel(it) }
        TaskPart.Repeat -> t.recurrence?.label
    }
    fun writtenDay(part: TaskPart, day: LocalDate) = if (part == TaskPart.Deadline) line.put(deadline = plainDayWord(day, today) to null) else line.put { withDay(plainDayWord(day, today)) }
    fun days(part: TaskPart, now: LocalDate?) = daysOffered(today).let { offered ->
        offered.map { (label, day) -> PartChoice(label, now == day) { writtenDay(part, day) } } +
            PartChoice(if (now != null && offered.none { it.second == now }) dayOf(now, today) else "Pick a day…", now != null && offered.none { it.second == now }, opens = { pickingDay = part })
    }
    fun choices(part: TaskPart): List<PartChoice> = when (part) {
        TaskPart.Date -> days(part, t.day)
        TaskPart.Deadline -> days(part, t.deadline)
        TaskPart.Time -> timeOf(t.time)?.let(::timeWordFor).let { at ->
            HOURS.map { h -> PartChoice(hour(formatTime(h)), at == h) { line.put { withTime(h).hourAlone() } } } +
                PartChoice(if (at != null && at !in HOURS) hour(t.time) else "Pick a time…", at != null && at !in HOURS, opens = { pickingTime = true })
        }
        TaskPart.Priority -> (1..3).map { p -> PartChoice(prioLabel(p), t.prio == p) { line.put { withPriority(p) } } }
        TaskPart.Project -> tags.map { p -> PartChoice("#" + p.slug, line.name?.let(::tagKey) == p.key) { line.put { inProject(p.slug) } } }
        TaskPart.Person -> people.map { name -> mentionOf(name, people).let { m -> PartChoice(name, line.who?.let(::personKey) == personKey(m)) { line.put { withPerson(m) } } } }
        TaskPart.Reminder -> LocalDateTime.now(clock).let { now ->
            reminderSuggestions("", hasDate = line.hasDay, now = now.toLocalTime()).map { (label, token) -> PartChoice(label, t.reminders.isNotEmpty() && reminderTyped(token, now) == t.reminders.first()) { line.put(reminder = token) } }
        }
        TaskPart.Duration -> durationSuggestions("").map { d -> PartChoice(durationLabel(d), t.duration == d) { line.put { withDuration(durationToken(d)) } } }
        TaskPart.Repeat -> REPEATS.map { r -> PartChoice(r.replaceFirstChar(Char::uppercase), t.recurrence?.label.equals(r, ignoreCase = true)) { line.put { withRepeat(r) } } }
    }
    fun without(part: TaskPart): String = when (part) {
        TaskPart.Date -> line.put { withDay(null) }
        TaskPart.Time -> line.put { withTime(null) }
        TaskPart.Priority -> line.put { withPriority(null) }
        TaskPart.Project -> line.put { inProject(null) }
        TaskPart.Person -> line.put { withPerson(null) }
        TaskPart.Reminder -> line.put(reminder = null)
        TaskPart.Deadline -> line.put(deadline = null)
        TaskPart.Duration -> line.put { withoutDuration() }
        TaskPart.Repeat -> line.put { withRepeat(null) }
    }
    LazyRow(Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics { contentDescription = "All a task can have" }, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(parts, key = { it.name }) { part ->
            val now = said(part)
            val hue = part.mark.hue()
            val ink = if (now != null) lerp(hue, Ink.Text, 0.38f) else Ink.Text
            Box {
                Chip(
                    now ?: part.label, { open = part.takeIf { it != open } }, background = if (now != null) hue.copy(alpha = 0.18f) else Ink.Chip, ink = ink, on = open == part,
                    said = "${part.label}: ${now ?: "none"}",
                ) { Icon(part.icon, null, tint = if (now != null) ink else Ink.Muted, modifier = Modifier.size(16.dp)) }
                if (open == part) ChipMenu(lineHeight, onDismiss = { open = null }) {
                    choices(part).forEach { c -> MenuChoice(c.label, c.on) { open = null; c.opens?.invoke() ?: onWrite(c.text()) } }
                    if (now != null) MenuChoice("None", false, Ink.Muted) { open = null; onWrite(without(part)) }
                }
            }
        }
    }
    BackHandler(open != null) { open = null }
    pickingDay?.let { part -> DayPickerDialog(if (part == TaskPart.Deadline) t.deadline else t.day, onPick = { pickingDay = null; onWrite(writtenDay(part, it)) }, onDismiss = { pickingDay = null }) }
    if (pickingTime) TimeDialog(timeOf(t.time) ?: LocalTime.of(9, 0), onSet = { pickingTime = false; onWrite(line.put { withTime(timeWordFor(it)).hourAlone() }) }, onDismiss = { pickingTime = false })
}

@Composable
internal fun MenuChoice(label: String, on: Boolean, ink: Color = Ink.Text, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label, color = ink, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else null, maxLines = 1) }, onClick = onClick,
    trailingIcon = if (on) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null, modifier = Modifier.semantics { selected = on },
)

/** The menu of a chip, over the line and not on it, so what a choice writes is seen; or, with no keyboard, [under] it when there is room. Not focusable: it would take the line's focus, and the keyboard with it. */
@Composable
internal fun ChipMenu(lineHeight: () -> Int, onDismiss: () -> Unit, under: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val place = remember(lineHeight, under) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset(
                anchorBounds.left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                if (under && anchorBounds.bottom + popupContentSize.height <= windowSize.height) anchorBounds.bottom else (anchorBounds.top - lineHeight() - popupContentSize.height).coerceAtLeast(0),
            )
        }
    }
    Popup(place, onDismiss, PopupProperties(focusable = false)) {
        Surface(Modifier.padding(horizontal = 8.dp), shape = RoundedCornerShape(16.dp), color = Ink.Elevated, shadowElevation = 6.dp) {
            Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 160.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp), content = content)
        }
    }
}
