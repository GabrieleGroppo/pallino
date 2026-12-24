package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.tasks.TaskStatus
import me.pallino.logic.DayFilter
import me.pallino.logic.NO_PRIORITY
import me.pallino.logic.NO_TAG
import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import me.pallino.logic.prioLabel
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/** What opens the filters, always at the right of the chips over a list: full while some are on. */
@Composable
internal fun FilterButton(on: Boolean, onClick: () -> Unit) = TopButton(AppIcons.Filter, "Filters", onClick, on = on, state = if (on) "On" else "Off")

/** One of the filters the user kept; [on]: the list has it now. */
internal class KeptFilter(val id: String, val name: String, val on: Boolean)

/** Tasks can be narrowed by when they are, how much they matter, how far on they are and who they are for. */
@Composable
internal fun TaskFilterSheet(state: PoolUiState, onAction: (PoolAction) -> Unit, onDismiss: () -> Unit) {
    val f = state.filters
    fun put(change: (TaskFilters) -> TaskFilters) = onAction(PoolAction.Filtered(change))
    FilterSheet(
        state.savedFilters.map { KeptFilter(it.id, it.name, it.filters == f) }, on = f.any, suggested = f.suggestedName(),
        show = "Show " + tasksSaid(state.here.toDo),
        onPick = { k -> put { if (k.on) TaskFilters() else state.savedFilters.first { it.id == k.id }.filters } }, onReset = { put { TaskFilters() } },
        onKeep = { onAction(PoolAction.FilterKept(it)) }, onRename = { id, name -> onAction(PoolAction.FilterRenamed(id, name)) }, onDelete = { onAction(PoolAction.FilterDeleted(it)) }, onDismiss,
    ) {
        Choices("When") {
            (DayFilter.entries - DayFilter.Any).forEach { d -> Choice(d.label, f.day == d) { put { it.copy(day = if (it.day == d) DayFilter.Any else d) } } }
        }
        Choices("Priority") {
            (1..NO_PRIORITY).forEach { p -> Choice(prioName(p), f.prio == p) { put { it.copy(prio = if (it.prio == p) 0 else p) } } }
        }
        Choices("Status") {
            STATUSES.forEach { (s, label) -> Choice(label, f.status == s) { put { it.copy(status = if (it.status == s) null else s) } } }
        }
        // with nobody else in the spaces, every task is yours
        if (state.people.isNotEmpty()) Choices("Who") {
            (listOf(ME) + state.people + "").forEach { p -> Choice(whoName(p), f.who == p) { put { it.copy(who = if (it.who == p) null else p) } } }
        }
    }
}

/** Notes, by what is to do in them. A tag is only there while a filter kept in earlier versions has one. */
@Composable
internal fun NoteFilterSheet(state: PoolNotesUiState, onAction: (PoolNotesAction) -> Unit, onDismiss: () -> Unit) {
    val f = state.filters
    fun put(change: (NoteFilters) -> NoteFilters) = onAction(PoolNotesAction.FiltersPut(change))
    FilterSheet(
        state.savedFilters.map { KeptFilter(it.id, it.name, it.filters == f) }, on = f.any, suggested = f.suggestedName(), show = if (state.count == 0) "Show 0 notes" else "Show " + notesSaid(state.count),
        onPick = { k -> put { if (k.on) NoteFilters() else state.savedFilters.first { it.id == k.id }.filters } }, onReset = { put { NoteFilters() } },
        onKeep = { onAction(PoolNotesAction.FilterKept(it)) }, onRename = { id, name -> onAction(PoolNotesAction.FilterRenamed(id, name)) }, onDelete = { onAction(PoolNotesAction.FilterDeleted(it)) }, onDismiss,
    ) {
        Choices("What is in them") {
            (NoteContent.entries - NoteContent.Any).forEach { c -> Choice(c.label, f.content == c) { put { it.copy(content = if (it.content == c) NoteContent.Any else c) } } }
        }
        f.tag?.let { tag -> Choices("Tag") { Choice(if (tag == NO_TAG) "No tags" else "#$tag", true) { put { it.copy(tag = null) } } } }
    }
}

private val STATUSES = listOf(TaskStatus.Todo to "To do", TaskStatus.InProgress to "In progress")

private fun prioName(priority: Int) = if (priority == NO_PRIORITY) "No priority" else prioLabel(priority)

private fun whoName(who: String) = when (who) {
    ME -> "Me"
    "" -> "Nobody"
    else -> who
}

/** What a filter could be called, from what it lets through: "#shopping · With unchecked items". */
internal fun NoteFilters.suggestedName(): String = listOfNotNull(
    tag?.let { if (it == NO_TAG) "No tags" else "#$it" }, content.label.takeIf { content != NoteContent.Any },
).joinToString(" · ")

/** What a filter could be called, from what it lets through: "Overdue · !!! Urgent". */
internal fun TaskFilters.suggestedName(): String = listOfNotNull(
    day.label.takeIf { day != DayFilter.Any }, prioName(prio).takeIf { prio > 0 }, STATUSES.firstOrNull { it.first == status }?.second, who?.let(::whoName),
).joinToString(" · ")

/**
 * The filters of a list, from the bottom: the ones [kept] first, then the [choices], which the list behind follows at once;
 * a tap on what is on takes it off. What is chosen can be kept under a name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    kept: List<KeptFilter>, on: Boolean, suggested: String, show: String, onPick: (KeptFilter) -> Unit, onReset: () -> Unit,
    onKeep: (String) -> Unit, onRename: (id: String, name: String) -> Unit, onDelete: (String) -> Unit, onDismiss: () -> Unit, choices: @Composable () -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() })
                if (on) TextButton(onReset) { Text("Reset", color = Ink.Text, fontSize = 16.sp) }
            }
            if (kept.isNotEmpty()) Choices("Yours") { kept.forEach { k -> KeptChip(k, { onPick(k) }, onRename = { naming = false; renaming = k.id }, onDelete = { onDelete(k.id) }) } }
            choices()
            val renamed = kept.firstOrNull { it.id == renaming }
            if (renamed != null) NameRow(renamed.name, taken = kept.map { it.name } - renamed.name, replaces = false) { renaming = null; if (it != null) onRename(renamed.id, it) }
            else if (naming) NameRow(suggested, taken = kept.map { it.name }, replaces = true) { naming = false; if (it != null) onKeep(it) }
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (on && kept.none { it.on }) TextButton({ naming = true }) {
                    Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
                    Text("Keep this filter", color = Ink.Text, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Box(Modifier.weight(1f))
                TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text(show, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/**
 * The name of a filter, asked at the bottom of its sheet; [onDone] has it, or null when it is left as it was. One of the
 * names [taken] is replaced when it [replaces], and said before; otherwise it can't be used.
 */
@Composable
private fun NameRow(start: String, taken: List<String>, replaces: Boolean, onDone: (String?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // all of it selected, to be written over
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val used = taken.any { it.equals(name.text.trim(), ignoreCase = true) }
    val good = name.text.isNotBlank() && (!used || replaces)
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicTextField(
            name, { name = it }, Modifier.weight(1f).focusRequester(field).semantics { contentDescription = "The filter's name" }.background(Ink.Chip, CircleShape).padding(horizontal = 18.dp, vertical = 13.dp),
            singleLine = true, textStyle = TextStyle(color = Ink.Text, fontSize = 16.sp), cursorBrush = SolidColor(Ink.Text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { if (good) onDone(name.text.trim()) },
        )
        TextButton({ onDone(null) }) { Text("Cancel", color = Ink.Text, fontSize = 16.sp) }
        TextButton({ onDone(name.text.trim()) }, enabled = good) { Text("Keep", color = if (good) Ink.Text else Ink.Faint, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
    if (used) Text(
        if (replaces) "It takes the place of the filter with this name." else "Another filter has this name.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** A filter kept: a tap has it on the list or takes it off, holding it renames or deletes it. */
@Composable
private fun KeptChip(k: KeptFilter, onPick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) = Box {
    var menu by remember { mutableStateOf(false) }
    Chip(
        k.name, onPick, background = if (k.on) Ink.Accent else Ink.Chip, ink = if (k.on) Ink.OnAccent else Ink.Text, said = "Filter ${k.name}", chosen = k.on,
        onHold = { menu = true }, holdSaid = "Rename or delete",
    )
    DropdownMenu(menu, { menu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
        DropdownMenuItem(
            text = { Text("Rename", color = Ink.Text, fontSize = 16.sp) }, leadingIcon = { Icon(AppIcons.Edit, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
            onClick = { menu = false; onRename() },
        )
        DropdownMenuItem(
            text = { Text("Delete", color = Ink.Danger, fontSize = 16.sp) }, leadingIcon = { Icon(AppIcons.Trash, null, tint = Ink.Danger, modifier = Modifier.size(20.dp)) },
            onClick = { menu = false; onDelete() },
        )
    }
}

/** A list with nothing that its filters let through: [said], and the way to see everything again. */
@Composable
internal fun NothingFiltered(said: String, onReset: () -> Unit) = Column {
    Quiet(said)
    Box(Modifier.padding(start = 20.dp)) { Chip("Take the filters off", onReset) }
}
