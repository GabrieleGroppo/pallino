package com.gabriele.pallino.ui.tasks

import com.gabriele.pallino.ui.projects.ProjectIcons
import com.gabriele.pallino.ui.theme.*
import com.gabriele.pallino.ui.common.HoldPageGestures
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TimeInput
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.MAX_TAGS
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.dayOffset
import com.gabriele.pallino.logic.formatTime
import com.gabriele.pallino.logic.MORNING
import com.gabriele.pallino.logic.reminderLabel
import com.gabriele.pallino.logic.timeOf
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.startedOnItsOwn
import java.time.Instant
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import com.gabriele.pallino.ui.RoundIconButton
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.LocalToday
import com.gabriele.pallino.ui.DayPickerDialog
import com.gabriele.pallino.ui.AppIcons

// compiled once, not at every call
private val TAG_WORD = Regex("[\\p{L}\\p{N}_-]+")


/**
 * Full-screen form to change every field of a task; nothing is saved until "Save". With [now], an open task's status can
 * be changed too (to do or in progress; done is its circle).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TaskEditor(
    task: Task,
    projects: List<Project>,
    places: List<String>,
    onSave: (Task) -> Unit,
    onCancel: () -> Unit,
    spaces: List<Space>,
    now: LocalDateTime? = null,
) {
    var title by remember { mutableStateOf(task.title) }
    var desc by remember { mutableStateOf(task.desc) }
    var space by remember { mutableStateOf(task.space) }
    var projectId by remember { mutableStateOf(task.projectId) }
    var day by remember { mutableStateOf(task.day) }
    var time by remember { mutableStateOf(task.time) }
    var duration by remember { mutableStateOf(task.duration) }
    var deadline by remember { mutableStateOf(task.deadline) }
    var deadlineTime by remember { mutableStateOf(task.deadlineTime) }
    var prio by remember { mutableIntStateOf(task.prio) }
    var started by remember { mutableStateOf(task.started) }
    var who by remember { mutableStateOf(task.who) }
    var tags by remember { mutableStateOf(task.tags.joinToString(" ") { "#$it" }) }
    val tagList = remember(tags) { TAG_WORD.findAll(tags).map { it.value }.distinctBy { it.lowercase() }.toList() }
    var location by remember { mutableStateOf(task.location) }
    var reminders by remember { mutableStateOf(task.reminders) }
    var recurrence by remember { mutableStateOf(task.recurrence) }
    var interval by remember { mutableStateOf((task.recurrence?.interval ?: 1).toString()) }
    val intervalValid = recurrence == null || recurrence?.unit == RepeatUnit.Weekday || interval.toIntOrNull() in 1..999
    // which picker dialog is open: "day", "deadline", "time", "deadlineTime", or "remindDay" then "remindTime" for a reminder
    var picker by remember { mutableStateOf<String?>(null) }
    var remindDate by remember { mutableStateOf(LocalDate.now()) }
    val c = spaces.firstOrNull { it.id == space } ?: spaces.first()

    fun save() {
        if (!intervalValid) return
        onSave(
            task.copy(
                title = title.trim().ifEmpty { task.title },
                desc = desc.trim(),
                space = space,
                day = day,
                time = time,
                duration = duration,
                deadline = deadline,
                deadlineTime = if (deadline == null) "" else deadlineTime,
                prio = prio,
                started = started,
                who = who,
                tags = capTags(tagList),
                location = location.trim(),
                reminders = reminders,
                recurrence = recurrence?.let { it.copy(
                    interval = if (it.unit == RepeatUnit.Weekday) 1 else interval.toInt(),
                    anchorDay = if (day == task.day && it == task.recurrence) it.anchorDay else null,
                ) },
                // a task moved to another space can't keep a note or project from the old one
                noteId = if (space == task.space) task.noteId else null,
                projectId = projectId?.takeIf { id -> projects.any { it.id == id && it.space == space } },
            ),
        )
    }

    BackHandler(onBack = onCancel)
    // nothing is saved until Save
    HoldPageGestures()
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundIconButton(AppIcons.Close, "Cancel", onCancel, background = Color.Transparent, tint = Ink.Text)
            Text("Edit task", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Pill(onClick = { save() }, background = c.main, height = 44.dp, startPad = 20.dp, endPad = 20.dp) {
                Text("Save", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.main, focusedLabelColor = c.main, cursorColor = c.main)
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Title") },
                colors = fieldColors, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = desc, onValueChange = { desc = it }, label = { Text("Description") },
                colors = fieldColors, modifier = Modifier.fillMaxWidth(), minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Field("Space") {
                spaces.forEach { s ->
                    Choice(s.name, space == s.id, s.main, dot = s.main) {
                        if (space != s.id) projectId = null
                        space = s.id
                    }
                }
            }

            val inSpace = projects.filter { it.space == space }
            if (inSpace.isNotEmpty()) {
                Field("Project") {
                    Choice("None", projectId == null, c.main) { projectId = null }
                    inSpace.forEach { p ->
                        Choice(p.name, projectId == p.id, c.main, icon = ProjectIcons.of(p)) { projectId = p.id }
                    }
                }
            }

            Field("When") {
                val today = LocalToday.current
                val weekendOffset = dayOffset("sat", today)
                val weekend = today.plusDays(weekendOffset.toLong())
                val tomorrow = today.plusDays(1)
                val nextWeek = today.plusDays(7)
                Choice("No date", day == null, c.main) { day = null }
                Choice("Today", day == today, c.main) { day = today }
                Choice("Tomorrow", day == tomorrow, c.main) { day = tomorrow }
                Choice("This weekend", day == weekend && weekendOffset > 1, c.main) { day = weekend }
                Choice("Next week", day == nextWeek, c.main) { day = nextWeek }
                // a date other than the ones above
                val custom = day?.takeIf { it !in setOf(today, tomorrow, nextWeek, weekend) }
                Choice(custom?.let(::dateLabel) ?: "Pick a date…", custom != null, c.main, icon = AppIcons.CalSmall) { picker = "day" }
            }

            Field("Repeat") {
                Choice("Never", recurrence == null, c.main) { recurrence = null }
                RepeatUnit.entries.forEach { unit ->
                    val label = when (unit) {
                        RepeatUnit.Day -> "Daily"
                        RepeatUnit.Week -> "Weekly"
                        RepeatUnit.Month -> "Monthly"
                        RepeatUnit.Year -> "Yearly"
                        RepeatUnit.Weekday -> "Weekdays"
                    }
                    Choice(label, recurrence?.unit == unit, c.main, icon = AppIcons.Repeat) {
                        recurrence = Recurrence(unit, fromCompletion = recurrence?.fromCompletion ?: false)
                        if (unit == RepeatUnit.Weekday) interval = "1"
                        if (day == null) day = recurrence!!.first(LocalDate.now())
                    }
                }
            }
            recurrence?.let { repeat ->
                if (repeat.unit != RepeatUnit.Weekday) {
                    OutlinedTextField(
                        value = interval, onValueChange = { interval = it },
                        label = { Text("Repeat every N ${repeat.unit.label}(s)") },
                        supportingText = if (!intervalValid) ({ Text("Choose a number from 1 to 999") }) else null,
                        isError = !intervalValid, singleLine = true, colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    )
                    Field("Repeat based on") {
                        Choice("Scheduled date", !repeat.fromCompletion, c.main) { recurrence = repeat.copy(fromCompletion = false) }
                        Choice("Completion date", repeat.fromCompletion, c.main) { recurrence = repeat.copy(fromCompletion = true) }
                    }
                }
                Text(
                    "Completing this task schedules the next occurrence. Relative reminders repeat; fixed reminders fire once. Turn Repeat off to finish the habit.",
                    color = Ink.Muted, fontSize = 13.sp,
                )
            }

            Field("Time") {
                Choice("None", time.isEmpty(), c.main) { time = "" }
                listOf("9:00 AM", "2:00 PM", "7:00 PM").forEach { t -> Choice(t, time == t, c.main) { time = t } }
                val custom = time.isNotEmpty() && time !in setOf("9:00 AM", "2:00 PM", "7:00 PM")
                Choice(if (custom) time else "Pick a time…", custom, c.main, icon = AppIcons.Clock) { picker = "time" }
            }

            // how long it takes: the usual ones, or hours and minutes up to a day
            Field("Duration") {
                Choice("None", duration == null, c.main) { duration = null }
                USUAL_DURATIONS.forEach { d -> Choice(durationLabel(d), duration == d, c.main) { duration = d } }
                val custom = duration?.takeIf { it !in USUAL_DURATIONS }
                Choice(custom?.let(::durationLabel) ?: "Other…", custom != null, c.main, icon = AppIcons.Hourglass) { picker = "duration" }
            }

            Field("Deadline") {
                Choice("None", deadline == null, c.main) { deadline = null }
                Choice(deadline?.let { "By " + dateLabel(it) } ?: "Pick a date…", deadline != null, c.main, icon = AppIcons.Deadline) { picker = "deadline" }
            }

            // only with a deadline; without a time, it's any time that day
            if (deadline != null) {
                Field("Deadline time") {
                    Choice("Any time", deadlineTime.isEmpty(), c.main) { deadlineTime = "" }
                    DEADLINE_TIMES.forEach { t -> Choice(t, deadlineTime == t, c.main) { deadlineTime = t } }
                    val custom = deadlineTime.isNotEmpty() && deadlineTime !in DEADLINE_TIMES
                    Choice(if (custom) deadlineTime else "Pick a time…", custom, c.main, icon = AppIcons.Clock) { picker = "deadlineTime" }
                }
            }

            Field("Reminders") {
                // the usual ones switch on and off (counting back from the task needs a date); any other is shown
                // chosen, and a tap takes it off
                val usual = if (day == null) emptyList() else listOf(0, 10, 60, 24 * 60).map { Reminder.Before(it) }
                usual.forEach { r ->
                    val on = r in reminders
                    Choice(reminderLabel(r), on, c.main, icon = AppIcons.Bell) { reminders = if (on) reminders - r else reminders + r }
                }
                reminders.filter { it !in usual }.forEach { r ->
                    Choice(reminderLabel(r), true, c.main, icon = AppIcons.Bell) { reminders = reminders - r }
                }
                Choice("Pick a moment…", false, c.main, icon = AppIcons.CalSmall) { picker = "remindDay" }
            }

            // to do or in progress; once its day and time have come it is in progress, until it is moved
            if (now != null && !task.done) {
                val onItsOwn = task.copy(day = day, time = time, started = false).startedOnItsOwn(now)
                Field("Status") {
                    if (!onItsOwn) Choice("To do", !started, c.main, icon = AppIcons.TaskCircle) { started = false }
                    Choice("In progress", started || onItsOwn, c.main, icon = AppIcons.InProgress) { started = true }
                }
            }

            Field("Priority") {
                (1..4).forEach { p ->
                    Choice(if (p == 4) "None" else prioLabel(p), prio == p, c.main, icon = if (p < 4) AppIcons.FlagFilled else null) { prio = p }
                }
            }

            // you, and the people of the task's space (added in its settings, or with @name); someone from another
            // space stays on the list while chosen
            Field("Assigned to") {
                Choice("Nobody", who.isEmpty(), c.main) { who = "" }
                Choice("You", who == ME, c.main, icon = AppIcons.Person) { who = ME }
                val names = c.people.map { it.name }
                (names + listOf(who).filter { it.isNotEmpty() && it != ME && it !in names }).forEach { name ->
                    Choice(name, who == name, c.main, icon = AppIcons.Person) { who = name }
                }
            }

            // more than three: only the first ones are kept
            val tooManyTags = tagList.size > MAX_TAGS
            OutlinedTextField(
                value = tags, onValueChange = { tags = it }, label = { Text("Tags") }, placeholder = { Text("#exam #thesis") },
                colors = fieldColors, modifier = Modifier.fillMaxWidth(), singleLine = true, isError = tooManyTags,
                supportingText = if (tooManyTags) ({ Text("$MAX_TAGS tags at most: the first ones are kept") }) else null,
            )
            OutlinedTextField(
                value = location, onValueChange = { location = it }, label = { Text("Location") },
                colors = fieldColors, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            if (places.isNotEmpty()) {
                Field("Known locations") {
                    places.forEach { p ->
                        val on = location.trim().equals(p, true)
                        Choice(p, on, c.main, icon = AppIcons.Place) { location = if (on) "" else p }
                    }
                }
            }
        }
    }

    when (picker) {
        "day", "deadline" -> {
            // the picker opens on the date already set (today when there is none)
            val isDay = picker == "day"
            DayPickerDialog(
                initial = if (isDay) day else (deadline ?: day),
                onPick = { if (isDay) day = it else deadline = it },
                onDismiss = { picker = null },
            )
        }
        "remindDay" -> {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { picker = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms -> remindDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate() }
                        picker = "remindTime"
                    }) { Text("Next") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } },
            ) {
                DatePicker(state = state)
            }
        }
        "remindTime" -> {
            val state = rememberTimePickerState(initialHour = MORNING.hour, initialMinute = MORNING.minute)
            AlertDialog(
                onDismissRequest = { picker = null },
                confirmButton = {
                    TextButton(onClick = {
                        val r = Reminder.At(remindDate.atTime(state.hour, state.minute))
                        if (r !in reminders) reminders = reminders + r
                        picker = null
                    }) { Text("Set") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } },
                text = { TimePicker(state = state) },
            )
        }
        "duration" -> {
            // hours and minutes, typed: 45 minutes when there is none
            val d = duration ?: Duration.ofMinutes(45)
            val state = rememberTimePickerState(initialHour = d.toHours().toInt(), initialMinute = (d.toMinutes() % 60).toInt(), is24Hour = true)
            AlertDialog(
                onDismissRequest = { picker = null },
                title = { Text("How long it takes") },
                confirmButton = {
                    TextButton(onClick = {
                        val minutes = state.hour * 60L + state.minute
                        if (minutes > 0) duration = Duration.ofMinutes(minutes)
                        picker = null
                    }) { Text("Set") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } },
                text = { TimeInput(state = state) },
            )
        }
        "time", "deadlineTime" -> {
            // the picker opens on the time already set, 9:00 when there is none (noon for a deadline)
            val isTime = picker == "time"
            val set = timeOf(if (isTime) time else deadlineTime) ?: if (isTime) MORNING else LocalTime.NOON
            val state = rememberTimePickerState(initialHour = set.hour, initialMinute = set.minute)
            AlertDialog(
                onDismissRequest = { picker = null },
                confirmButton = {
                    TextButton(onClick = {
                        val picked = formatTime("%d:%02d".format(state.hour, state.minute))
                        if (isTime) time = picked else deadlineTime = picked
                        picker = null
                    }) { Text("Set") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } },
                text = { TimePicker(state = state) },
            )
        }
    }
}

/** The durations offered as they are: a quarter of an hour, half an hour, an hour, two. */
private val USUAL_DURATIONS = listOf(15L, 30L, 60L, 120L).map(Duration::ofMinutes)

/** The deadline times offered as they are: noon, the end of the afternoon, the last minute of the day. */
private val DEADLINE_TIMES = listOf("12:00 PM", "6:00 PM", "11:59 PM")

/** "5:30 PM" → 17 to 30. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Choice(
    label: String,
    on: Boolean,
    accent: Color,
    dot: Color? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .height(40.dp)
            .clip(shape)
            .background(if (on) accent else Color.Transparent)
            .border(1.dp, if (on) accent else Ink.Handle, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = if (on) "$label, selected" else label }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val fg = if (on) Color.White else Ink.Text
        if (dot != null) Box(Modifier.size(10.dp).background(if (on) Color.White else dot, CircleShape))
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
