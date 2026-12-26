package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.NoteId
import me.pallino.logic.mondayOf
import me.pallino.logic.prioLabel
import me.pallino.ui.AppIcons
import me.pallino.ui.DayPickerDialog
import me.pallino.ui.LocalToday
import me.pallino.ui.tasks.CompleteParentDialog
import me.pallino.ui.theme.Ink
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The sheet of the task opened with [PoolAction.Opened], over what one is looking at: the pool, or a note it is in, which
 * can let it go ([onTakeOff]). Nothing while there is none.
 */
@Composable
internal fun OpenedTask(
    state: PoolUiState, edit: TextFieldValue, onAction: (PoolAction) -> Unit, onDetails: (TaskId) -> Unit,
    onTakeOff: ((Task) -> Unit)? = null, onOpenNote: ((NoteId) -> Unit)? = null,
) {
    val toggle = taskToggle(state, onAction)
    val o = state.opened ?: return
    PoolTaskSheet(
        o, edit, state, onAction, toggle, onDetails = { onAction(PoolAction.Closed); onDetails(o.task.id) },
        onOpenNote = if (onOpenNote == null) null else o.task.noteId?.let { id -> { onAction(PoolAction.Closed); onOpenNote(id) } },
        onTakeOff = onTakeOff?.let { { onAction(PoolAction.Closed); it(o.task) } },
    )
}

/** What a tap on a task's box does: it is done, or, with subtasks still to do, it is asked whether they are too. */
@Composable
internal fun taskToggle(state: PoolUiState, onAction: (PoolAction) -> Unit): (Task) -> Unit {
    var asked by remember { mutableStateOf<Task?>(null) }
    asked?.let { t ->
        val (done, all) = state.progress[t.id] ?: (0 to 0)
        CompleteParentDialog(
            t, all - done, onAll = { onAction(PoolAction.TreeCompleted(t.id)); asked = null }, onOnlyThis = { onAction(PoolAction.Toggled(t.id)); asked = null }, onDismiss = { asked = null },
        )
    }
    return { t ->
        val (done, all) = state.progress[t.id] ?: (0 to 0)
        if (!t.done && done < all) asked = t else onAction(PoolAction.Toggled(t.id))
    }
}

/**
 * A task, opened over the page: the line it could have been written in, to change as it was written, and under it what is
 * changed most (the day, who for, the priority) with a tap. Everything else, its space too, is behind Details, on the
 * task's page.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PoolTaskSheet(
    opened: PoolTask, edit: TextFieldValue, state: PoolUiState, onAction: (PoolAction) -> Unit, onToggle: (Task) -> Unit, onDetails: () -> Unit, onTakeOff: (() -> Unit)?,
    onOpenNote: (() -> Unit)?,
) {
    val t = opened.task
    val today = LocalToday.current
    val focus = LocalFocusManager.current
    var picking by remember { mutableStateOf(false) }
    ModalBottomSheet({ onAction(PoolAction.Closed) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.Surface).padding(start = 2.dp, end = 14.dp), verticalAlignment = Alignment.Top) {
                TaskBox(t, opened.space) { onToggle(t) }
                LineField(
                    edit, { onAction(PoolAction.Edited(it.copy(text = it.text.replace('\n', ' ')))) }, { focus.clearFocus(); onAction(PoolAction.EditEntered) },
                    label = "The task, in one line", hint = "What is to be done?", dayParts = state.capture.dayParts, modifier = Modifier.weight(1f).padding(vertical = 12.dp), size = 18.sp, maxLines = 8,
                )
            }
            if (t.desc.isNotBlank()) Text(
                t.desc, color = Ink.Muted, fontSize = 15.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Details", onClick = onDetails).padding(horizontal = 4.dp),
            )
            if (opened.subtasks.isNotEmpty()) Column {
                opened.subtasks.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TaskBox(s, opened.space) { onToggle(s) }
                        Text(s.title, color = if (s.done) Ink.Faint else Ink.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
            Choices("When") {
                daysOffered(today).forEach { (label, day) -> Choice(label, t.day == day) { onAction(PoolAction.DaySet(day)) } }
                val other = t.day != null && daysOffered(today).none { it.second == t.day }
                Choice(if (other) dayOf(t.day, today) else "Pick a day", other) { picking = true }
                Choice("No date", t.day == null) { onAction(PoolAction.DaySet(null)) }
            }
            // with nobody else in the space, every task is yours
            if (opened.space.people.isNotEmpty()) Choices("Who") {
                Choice("Me", t.who == ME) { onAction(PoolAction.PersonSet(ME)) }
                opened.space.people.forEach { p -> Choice(p.name, t.who == p.name) { onAction(PoolAction.PersonSet(p.name)) } }
            }
            Choices("Priority") {
                (1..3).forEach { p -> Choice(prioLabel(p), t.prio == p) { onAction(PoolAction.PrioritySet(p)) } }
                Choice("None", t.prio !in 1..3) { onAction(PoolAction.PrioritySet(4)) }
            }
            if (onOpenNote != null) TextButton(onOpenNote, Modifier.heightIn(min = 48.dp), shape = NoteShape, colors = ButtonDefaults.textButtonColors(containerColor = Ink.Chip)) {
                Icon(AppIcons.NoteDoc, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
                Text("Open note", color = Ink.Text, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
            }
            if (onTakeOff != null) TextButton(onTakeOff) {
                Icon(AppIcons.Minus, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
                Text("Take off this note", color = Ink.Text, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ onAction(PoolAction.Deleted) }) {
                    Icon(AppIcons.Trash, null, tint = Ink.Danger, modifier = Modifier.size(18.dp))
                    Text("Delete", color = Ink.Danger, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Row(Modifier.weight(1f)) {}
                TextButton(onDetails) { Text("Details", color = Ink.Text, fontSize = 16.sp) }
                TextButton({ onAction(PoolAction.Closed) }, Modifier.heightIn(min = 48.dp)) { Text("Close", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (picking) DayPickerDialog(t.day, onPick = { onAction(PoolAction.DaySet(it)) }, onDismiss = { picking = false })
}

/** The days a task is most often moved to; the weekend's and the week's only when they aren't tomorrow already. */
internal fun daysOffered(today: LocalDate): List<Pair<String, LocalDate>> = buildList {
    add("Today" to today)
    add("Tomorrow" to today.plusDays(1))
    val saturday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
    if (saturday > today.plusDays(1)) add("Saturday" to saturday)
    val monday = mondayOf(today).plusWeeks(1)
    if (monday > today.plusDays(1)) add("Monday" to monday)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Choices(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
internal fun Choice(label: String, on: Boolean, onClick: () -> Unit) =
    Chip(label, onClick, background = if (on) Ink.Accent else Ink.Chip, ink = if (on) Ink.OnAccent else Ink.Text, said = if (on) "$label, chosen" else label)
