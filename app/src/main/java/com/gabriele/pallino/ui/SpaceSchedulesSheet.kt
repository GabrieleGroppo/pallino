package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

private fun DayOfWeek.shortName() = getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
private fun LocalTime.clockLabel() = "%02d:%02d".format(hour, minute)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpaceSchedulesSheet(
    preferences: SpaceOpeningPreferences, spaces: List<Space>, currentSpace: SpaceId, toaster: Toaster,
    onChange: (SpaceOpeningPreferences) -> Unit, onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<SpaceSchedule?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().heightIn(max = 650.dp).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Space schedule", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text("Only when opening the app. A task notification always opens its task and space. Otherwise the first matching schedule wins, then learned habits, then the last space. Drafts and open details are kept.", color = Ink.Muted, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enable space schedules", color = Ink.Text, modifier = Modifier.weight(1f))
                Switch(preferences.enabled, { onChange(preferences.copy(enabled = it)) }, modifier = Modifier.semantics { contentDescription = "Enable space schedules" })
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                preferences.rules.forEach { rule ->
                    Column(Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(spaces.firstOrNull { it.id == rule.space }?.name ?: "Missing space", color = Ink.Text, fontWeight = FontWeight.Medium)
                                Text(rule.days.sortedBy { it.value }.joinToString(" · ") { it.shortName() }, color = Ink.Muted, fontSize = 12.sp)
                                Text(if (rule.allDay) "All day" else "${rule.start.clockLabel()} – ${rule.end.clockLabel()}" + if (rule.start > rule.end) " (next day)" else "", color = Ink.Muted, fontSize = 13.sp)
                            }
                            Switch(rule.enabled, { enabled -> onChange(preferences.copy(rules = preferences.rules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it })) },
                                modifier = Modifier.semantics { contentDescription = "Schedule for ${spaces.firstOrNull { it.id == rule.space }?.name}" })
                            IconButton(onClick = { editing = rule; editorOpen = true }) { Icon(AppIcons.Edit, "Edit schedule for ${spaces.firstOrNull { it.id == rule.space }?.name}", tint = Ink.Text) }
                            IconButton(onClick = {
                                onChange(preferences.copy(rules = preferences.rules.filterNot { it.id == rule.id }))
                                toaster.show("Schedule deleted", "Undo") { onChange(preferences) }
                            }) { Icon(AppIcons.Trash, "Delete schedule for ${spaces.firstOrNull { it.id == rule.space }?.name}", tint = Ink.Danger) }
                        }
                    }
                }
                TextButton(onClick = { editing = null; editorOpen = true }) { Text("New schedule", color = Ink.Text) }
                HorizontalDivider(color = Ink.Line)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Learn habits on this device", color = Ink.Text, fontWeight = FontWeight.Medium)
                        Text("Learns which space you use by weekday and time, including task notifications you open. Runs on this device and fills gaps between your schedules once a clear pattern emerges.", color = Ink.Muted, fontSize = 12.sp)
                    }
                    Switch(preferences.learnHabits, { onChange(preferences.copy(learnHabits = it)) }, modifier = Modifier.semantics { contentDescription = "Learn habits on this device" })
                }
                Text("Learning from ${preferences.habits.sumOf { it.count.toLong() }} choices · active only while schedules are enabled", color = Ink.Faint, fontSize = 12.sp)
                TextButton(onClick = { onChange(preferences.copy(habits = emptyList())) }, enabled = preferences.habits.isNotEmpty()) { Text("Forget learned habits") }
            }
            Pill(onClick = onDismiss, background = Ink.Accent, modifier = Modifier.fillMaxWidth(), height = 48.dp) {
                Spacer(Modifier.weight(1f)); Text("Done", color = Ink.OnAccent); Spacer(Modifier.weight(1f))
            }
        }
    }
    if (editorOpen) SpaceScheduleEditor(editing, currentSpace, spaces, onSave = { rule ->
        val latest = preferences
        onChange(latest.copy(rules = if (latest.rules.any { it.id == rule.id }) latest.rules.map { if (it.id == rule.id) rule else it } else latest.rules + rule))
        editorOpen = false
    }, onDismiss = { editorOpen = false })
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SpaceScheduleEditor(original: SpaceSchedule?, defaultSpace: SpaceId, spaces: List<Space>, onSave: (SpaceSchedule) -> Unit, onDismiss: () -> Unit) {
    val initial = remember { original ?: SpaceSchedule(space = defaultSpace, days = setOf(LocalDate.now().dayOfWeek)) }
    var space by remember { mutableStateOf(initial.space) }
    var days by remember { mutableStateOf(initial.days) }
    var start by remember { mutableStateOf(initial.start) }
    var end by remember { mutableStateOf(initial.end) }
    var allDay by remember { mutableStateOf(initial.allDay) }
    var picker by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Ink.Elevated,
        title = { Text(if (original == null) "New schedule" else "Edit schedule", color = Ink.Text) },
        text = {
            Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FilterChoices("Space", spaces.map { s -> s.name to s.id }, space, Ink.Accent, Ink.OnAccent) { space = it }
                Text("Days (start day for overnight windows)", color = Ink.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val selected = day in days
                        Pill(onClick = { days = if (selected) days - day else days + day }, background = if (selected) Ink.Accent else Ink.Chip,
                            height = 40.dp, startPad = 10.dp, endPad = 10.dp,
                            modifier = Modifier.semantics { contentDescription = "${day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, ${if (selected) "on" else "off"}" }) {
                            Text(day.shortName(), color = if (selected) Ink.OnAccent else Ink.Text)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("All day", color = Ink.Text, modifier = Modifier.weight(1f))
                    Switch(allDay, { allDay = it }, modifier = Modifier.semantics { contentDescription = "All day" })
                }
                if (!allDay) {
                    TextButton(onClick = { picker = "start" }) { Text("From ${start.clockLabel()}") }
                    TextButton(onClick = { picker = "end" }) { Text("Until ${end.clockLabel()}") }
                    if (start == end) Text("Choose different start and end times, or All day.", color = Ink.Danger)
                }
                if (days.isEmpty()) Text("Choose at least one day.", color = Ink.Danger)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(initial.copy(space = space, days = days, start = start, end = end, allDay = allDay)) }, enabled = days.isNotEmpty() && (allDay || start != end)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
    picker?.let { target ->
        val time = if (target == "start") start else end
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(onDismissRequest = { picker = null }, text = { TimePicker(state) },
            confirmButton = { TextButton(onClick = { val chosen = LocalTime.of(state.hour, state.minute); if (target == "start") start = chosen else end = chosen; picker = null }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } })
    }
}
