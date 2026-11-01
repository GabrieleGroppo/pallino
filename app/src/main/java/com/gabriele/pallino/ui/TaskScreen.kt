package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.data.currentStreak
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.reminderLabel
import com.gabriele.pallino.logic.parseBlocks
import com.gabriele.pallino.logic.plainText
import com.gabriele.pallino.logic.rank
import kotlin.math.max

/** Overview of one task: its details, its subtasks (with the path up to the top-level task) and its note. */
@Composable
fun TaskScreen(
    store: AppStore,
    taskId: TaskId,
    toaster: Toaster,
    onBack: () -> Unit,
    onOpenNote: (NoteId) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
) {
    val t = store.tasks.firstOrNull { it.id == taskId }
    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = spaceFor(t.space)
    val note = store.noteForTask(t.id)
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmComplete by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // "parent": choose the task this goes under; "sub": choose a task to put under this one
    var taskPicker by remember(taskId) { mutableStateOf<String?>(null) }
    val reasons = rank(t, store.focusContext()).reasons
    val project = store.project(t.projectId)
    val subtasks = store.children(t.id)
    val openBelow = store.descendants(t.id).count { !it.done }
    val path = store.ancestors(t.id)

    fun complete(all: Boolean = false) {
        val before = listOf(t) + store.descendants(t.id)
        if (all) store.completeTree(t.id) else store.toggleTask(t.id)
        if (!t.done && t.recurrence != null) toaster.show("Done · Next: ${dayLabel(store.task(t.id)?.day, store.today)}", "Undo") { store.restoreTasks(before) }
    }

    // ticking a task with open subtasks asks first
    fun toggleDone() {
        if (!t.done && openBelow > 0) confirmComplete = true else complete()
    }

    Box(Modifier.fillMaxSize()) {
    val h = c.header
    Column(Modifier.fillMaxSize().background(h.bg)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Back, "Back", onBack, background = h.fill, tint = h.fg)
                // space · project; a long name is cut short rather than pushing the buttons off
                Box(Modifier.weight(1f)) {
                    Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                        Box(Modifier.size(8.dp).background(h.accent, CircleShape))
                        Text(
                            c.name + (project?.let { " · ${it.name}" } ?: ""), color = h.title, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                RoundIconButton(AppIcons.Edit, "Edit task", { editing = true }, background = h.fill, tint = h.fg)
                RoundIconButton(AppIcons.Trash, "Delete task", {
                    if (subtasks.isNotEmpty()) {
                        confirmDelete = true
                    } else {
                        toaster.deleted("Task deleted", store, store.deleteTask(t.id))
                        onBack()
                    }
                }, background = h.fill, tint = h.fg)
            }
            // where this subtask sits: tap a step to go up
            if (path.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    path.forEach { p ->
                        Text(
                            p.title, color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(h.fill)
                                .clickable(onClickLabel = "Open parent task") { onOpenTask(p.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                        Icon(AppIcons.ChevronRight, null, tint = h.fg.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (t.done) h.accent else Color.Transparent)
                        .border(2.5.dp, h.accent, CircleShape)
                        .clickable(role = Role.Checkbox) { toggleDone() }
                        .semantics { contentDescription = if (t.done) "Mark as not done" else "Mark as done" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(18.dp))
                }
                Text(
                    t.title, color = h.fg, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
            }
            if (t.desc.isNotEmpty()) Text(t.desc, color = h.fg.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // no date, no "When"
            t.day?.let { day ->
                Detail(AppIcons.Cal, "When", dayLabel(day, LocalToday.current).let { d -> val offset = daysFrom(LocalToday.current, day); if (offset > 1 || offset < 0) "$d · ${dateLabel(day)}" else d } + if (t.time.isNotEmpty()) ", ${t.time}" else "")
            }
            t.recurrence?.let { repeat ->
                Detail(AppIcons.Repeat, "Repeat", repeat.label)
                Detail(AppIcons.TaskCircle, "Habit", "${t.habit.total} completed · Streak ${t.currentStreak(LocalToday.current)} · Best ${t.habit.best}")
            }
            deadlineLabel(t)?.let { Detail(AppIcons.Alarm, "Deadline", it) }
            // the ones set on the task, and the one at its time from Profile
            val reminders = (t.reminders + listOfNotNull(store.reminderLead?.takeIf { t.day != null && t.time.isNotEmpty() }?.let { Reminder.Before(it) })).distinct()
            if (reminders.isNotEmpty()) Detail(AppIcons.Bell, "Reminders", reminders.joinToString(" · ") { reminderLabel(it) })
            if (t.prio < 4) Detail(AppIcons.FlagFilled, "Priority", prioLabel(t.prio))
            project?.let { Detail(AppIcons.Folder, "Project", it.name) }
            if (t.tags.isNotEmpty()) Detail(AppIcons.Tag, "Tags", t.tags.joinToString("  ") { "#$it" })
            if (t.who.isNotEmpty()) Detail(AppIcons.Person, "Assigned to", listOfNotNull(whoLabel(t.who), store.personIn(t.space, t.who)?.role?.ifBlank { null }).joinToString(" · "))
            if (t.location.isNotEmpty()) Detail(AppIcons.Place, "Location", t.location)
            if (reasons.isNotEmpty()) Detail(AppIcons.Sparkle, "Why it ranks where it does", reasons.joinToString(" · "))

            if (store.canHaveSubtasks(t.id)) {
                // subtasks: the direct ones, each opening its own page. Only top-level tasks have them (two levels).
                Spacer(Modifier.height(12.dp))
                val (doneBelow, totalBelow) = store.progress(t.id)
                Text(
                    if (totalBelow > 0) "Subtasks · $doneBelow/$totalBelow" else "Subtasks",
                    color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp),
                )
                if (totalBelow > 0 && openBelow == 0 && !t.done) {
                    Row(
                        Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.container)
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("All subtasks are done", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Pill(onClick = { complete() }, background = c.main, height = 40.dp, startPad = 14.dp, endPad = 14.dp) {
                            Text("Complete it", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                subtasks.forEach { sub ->
                    val (sd, st) = store.progress(sub.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClickLabel = "Open subtask") { onOpenTask(sub.id) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Checkbox) {
                                    store.toggleTask(sub.id)
                                    if (!sub.done && sub.recurrence != null) toaster.show("Done · Next: ${dayLabel(store.task(sub.id)?.day, store.today)}", "Undo") { store.restoreTasks(listOf(sub)) }
                                }
                                .semantics { contentDescription = (if (sub.done) "Mark as not done: " else "Complete: ") + sub.title },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(22.dp).background(if (sub.done) c.main else c.container, CircleShape).border(2.dp, c.main, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sub.done) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                sub.title, color = if (sub.done) Ink.Faint else Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                textDecoration = if (sub.done) TextDecoration.LineThrough else null,
                            )
                            val meta = listOfNotNull(
                                if (sub.day != t.day && sub.day != null) dayLabel(sub.day, LocalToday.current) else null,
                                sub.time.ifEmpty { null },
                                if (sub.prio < 4) prioMarks(sub.prio) else null,
                                if (st > 0) "$sd/$st subtasks" else null,
                            )
                            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = Ink.Muted, fontSize = 13.sp)
                        }
                        Icon(AppIcons.ChevronRight, null, tint = Ink.Faint, modifier = Modifier.size(18.dp))
                    }
                }
                // subtasks are made by association: write the task as usual, then attach it here
                LinkRow(AppIcons.Subtask, "Attach a task as subtask", c.ink) { taskPicker = "sub" }
            }

            // the task above this one, if any: set it, change it or take it away
            Spacer(Modifier.height(12.dp))
            Text("Parent task", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
            val parent = store.task(t.parentId)
            when {
                parent != null -> Row(
                    Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Chip)
                        .clickable(onClickLabel = "Open parent task") { onOpenTask(parent.id) }
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(AppIcons.Subtask, null, tint = c.ink, modifier = Modifier.size(18.dp))
                    Text(parent.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(
                        "Change", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { taskPicker = "parent" }.padding(8.dp),
                    )
                    Text(
                        "Remove", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                store.setParent(t.id, null)
                                toaster.show("Now a task on its own")
                            }
                            .padding(8.dp),
                    )
                }
                subtasks.isEmpty() -> LinkRow(AppIcons.Subtask, "Make it a subtask of…", c.ink) { taskPicker = "parent" }
                else -> Text(
                    "It has subtasks, so it can't be a subtask itself (two levels only).",
                    color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }

            // the note this task belongs to: the link lives on the task only
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Note", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (note != null) {
                    Text(
                        "Change", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { picking = true }.padding(8.dp),
                    )
                    Text(
                        "Remove", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { store.attachTask(t.id, null) }.padding(8.dp),
                    )
                }
            }
            if (note != null) {
                val nc = spaceFor(note.space)
                Row(
                    Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(nc.cardBg)
                        .clickable(onClickLabel = "Open note") { onOpenNote(note.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(40.dp).background(Ink.Surface, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Link, null, tint = nc.ink, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(note.title, color = nc.onCard, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("This task belongs to this note", color = nc.onCard.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    // the back arrow, pointing forward
                    Icon(AppIcons.Back, null, tint = nc.onCard, modifier = Modifier.size(18.dp).graphicsLayer { scaleX = -1f })
                }
            } else {
                Row(
                    Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Ink.Chip)
                        .clickable(role = Role.Button) { picking = true }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Link, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                    Text("Attach to a note", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(
                    onClick = { toggleDone() },
                    background = c.main,
                    height = 52.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Spacer(Modifier.weight(1f))
                    Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text(if (t.done) "Not done" else "Done", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
                if (!t.done) {
                    Pill(
                        onClick = {
                            val next = maxOf(t.day ?: store.today, store.today).plusDays(1)
                            store.updateTask(t.copy(day = next))
                            toaster.show("Moved to " + dayLabel(next, store.today).lowercase())
                        },
                        background = Ink.Chip,
                        height = 52.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Icon(AppIcons.Snooze, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                        Text("Tomorrow", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (confirmComplete) {
        CompleteParentDialog(
            t, openBelow,
            onAll = { complete(all = true); confirmComplete = false },
            onOnlyThis = { complete(); confirmComplete = false },
            onDismiss = { confirmComplete = false },
        )
    }
    if (confirmDelete) {
        val n = store.descendants(t.id).size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${t.title}”?") },
            text = { Text("It has $n " + (if (n == 1) "subtask" else "subtasks") + ". Delete them too, or keep them one level up?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    toaster.deleted("Deleted with its subtasks", store, store.deleteTree(t.id))
                    onBack()
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    toaster.deleted("Deleted; subtasks kept", store, store.deleteKeepingSubtasks(t.id))
                    onBack()
                }) { Text("Keep subtasks") }
            },
        )
    }
    if (editing) {
        TaskEditor(
            task = t,
            projects = store.projects,
            places = store.placeNames,
            onSave = {
                store.updateTask(it)
                editing = false
                toaster.show("Task saved")
            },
            onCancel = { editing = false },
        )
    }
    taskPicker?.let { mode ->
        val asParent = mode == "parent"
        TaskPicker(
            title = if (asParent) "Make it a subtask of…" else "Attach a task as subtask",
            subtitle = if (asParent) "Top-level tasks in ${c.name}" else "Tasks in ${c.name} without subtasks of their own",
            tasks = if (asParent) store.parentCandidates(t.id) else store.subtaskCandidates(t.id),
            current = if (asParent) t.parentId else null,
            space = t.space,
            onPick = { id ->
                taskPicker = null
                val ok = if (asParent) store.setParent(t.id, id) else store.setParent(id, t.id)
                toaster.show(if (ok) (if (asParent) "Now a subtask" else "Subtask attached") else "Can't nest it: two levels only")
            },
            onDismiss = { taskPicker = null },
        )
    }
    if (picking) {
        NotePicker(
            store = store,
            space = t.space,
            current = t.noteId,
            onPick = { id ->
                store.attachTask(t.id, id)
                picking = false
                toaster.show("Attached to “${store.note(id)?.title}”")
            },
            onDismiss = { picking = false },
        )
    }
    }
}

/** Ticking a task that still has open subtasks: all of them too, or just this one? */
@Composable
fun CompleteParentDialog(t: Task, openSubtasks: Int, onAll: () -> Unit, onOnlyThis: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete “${t.title}”?") },
        text = { Text("$openSubtasks " + (if (openSubtasks == 1) "subtask is" else "subtasks are") + " still open.") },
        confirmButton = { TextButton(onClick = onAll) { Text("Complete all") } },
        dismissButton = { TextButton(onClick = onOnlyThis) { Text("Only this") } },
    )
}

/** The notes of the task's space, to attach the task to one; archived ones only if it is attached to it already. */
@Composable
private fun NotePicker(store: AppStore, space: SpaceId, current: NoteId?, onPick: (NoteId) -> Unit, onDismiss: () -> Unit) {
    val c = spaceFor(space)
    val notes = store.notes.filter { !it.isTemplate && it.space == space && (!it.archived || it.id == current) }.sortedByDescending { it.pinned }
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x7314141B))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Ink.Elevated)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
            Text("Attach to a note", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text("Notes in ${c.name}", color = Ink.Muted, fontSize = 14.sp)
            if (notes.isEmpty()) Text("No notes in this space yet.", color = Ink.Text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.forEach { n ->
                    val on = n.id == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) c.container else Ink.Chip)
                            .clickable(role = Role.RadioButton) { onPick(n.id) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(AppIcons.NoteDoc, null, tint = c.ink, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(n.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            val first = parseBlocks(n.body).firstOrNull()?.text?.let(::plainText)
                            if (first != null) Text(first, color = Ink.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (on) Icon(AppIcons.Check, null, tint = c.ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** A row that starts an action: "Attach a task as subtask". */
@Composable
private fun LinkRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Bottom sheet to choose a task, for parent ↔ subtask links. */
@Composable
private fun TaskPicker(title: String, subtitle: String, tasks: List<Task>, current: TaskId?, space: SpaceId, onPick: (TaskId) -> Unit, onDismiss: () -> Unit) {
    val c = spaceFor(space)
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x7314141B))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Ink.Elevated)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
            Text(title, color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Ink.Muted, fontSize = 14.sp)
            if (tasks.isEmpty()) Text("No task fits here yet.", color = Ink.Text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tasks.forEach { task ->
                    val on = task.id == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) c.container else Ink.Chip)
                            .clickable(role = Role.RadioButton) { onPick(task.id) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(AppIcons.TaskCircle, null, tint = c.ink, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(task.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(whenLabel(task, LocalToday.current), prioMarks(task.prio).ifEmpty { null }).joinToString(" · "),
                                color = Ink.Muted, fontSize = 13.sp,
                            )
                        }
                        if (on) Icon(AppIcons.Check, null, tint = c.ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Ink.Muted, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column {
            Text(label, color = Ink.Muted, fontSize = 13.sp)
            Text(value, color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp)
        }
    }
}
