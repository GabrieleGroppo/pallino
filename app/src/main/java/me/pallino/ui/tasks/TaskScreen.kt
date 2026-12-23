package me.pallino.ui.tasks

import android.text.format.DateFormat
import androidx.compose.ui.platform.LocalContext
import me.pallino.ui.notes.noteName
import me.pallino.ui.pool.clockLabel
import me.pallino.ui.pool.onThisClock
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.pageSheet
import me.pallino.ui.common.rememberCollapsingHeaderState
import me.pallino.ui.common.collapsible
import androidx.compose.ui.input.nestedscroll.nestedScroll
import me.pallino.ui.*
import me.pallino.ui.theme.*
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
import androidx.compose.foundation.layout.RowScope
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
import me.pallino.data.whoLabel
import me.pallino.data.Reminder
import me.pallino.data.NoteId
import me.pallino.data.Note
import me.pallino.data.Space
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.pallino.logic.focusContextOf
import me.pallino.logic.tasks.*
import me.pallino.data.tasks.TaskStatus
import me.pallino.ui.common.EntryScope
import me.pallino.data.SpaceId
import me.pallino.data.TaskId
import me.pallino.data.Task
import me.pallino.logic.dateLabel
import me.pallino.data.currentStreak
import me.pallino.logic.deadlineLabel
import me.pallino.logic.dayLabel
import me.pallino.logic.daysFrom
import me.pallino.logic.whenLabel
import me.pallino.logic.TaskParse
import me.pallino.logic.prioLabel
import me.pallino.logic.prioMarks
import me.pallino.logic.reminderLabel
import me.pallino.logic.notes.parseBlocks
import me.pallino.logic.plainText
import me.pallino.logic.rank
import kotlin.math.max
import me.pallino.ui.pool.notesAndTags

/** Overview of one task: its details, its subtasks (with the path up to the top-level task) and its note. */
/** A task's page, with its own [TaskViewModel] while it is open ([EntryScope]). */
@Composable
fun TaskRoute(
    factory: ViewModelProvider.Factory,
    taskId: TaskId,
    onBack: () -> Unit,
    onOpenNote: (NoteId) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
) = EntryScope("task:${taskId.value}") {
    val viewModel: TaskViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TaskScreen(state, viewModel::onAction, onBack, onOpenNote, onOpenTask)
}

@Composable
fun TaskScreen(
    state: TaskUiState,
    onAction: (TaskAction) -> Unit,
    onBack: () -> Unit,
    onOpenNote: (NoteId) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
) {
    if (state.isLoading) return
    val t = state.task
    val c = t?.let { task -> state.spaces.firstOrNull { it.id == task.space } }
    if (t == null || c == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val taskId = t.id
    val tasks = state.tasks
    val byId = remember(tasks) { tasks.associateBy { it.id } }
    val note = state.notes.firstOrNull { it.id == t.noteId }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmComplete by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // "parent": choose the task this goes under; "sub": choose a task to put under this one
    var taskPicker by remember(taskId) { mutableStateOf<String?>(null) }
    val reasons = rank(t, focusContextOf(state.spaces, state.projects)).reasons
    val project = state.projects.firstOrNull { it.id == t.projectId }
    val subtasks = tasks.childrenOf(t.id)
    val openBelow = tasks.descendantsOf(t.id).count { !it.done }
    val path = tasks.ancestorsOf(t.id)

    val status = t.statusAt(state.now)
    val onItsOwn = t.startedOnItsOwn(state.now)

    fun complete(all: Boolean = false) = onAction(TaskAction.Completed(all))

    // ticking a task with open subtasks asks first
    fun toggleDone() {
        if (!t.done && openBelow > 0) confirmComplete = true else complete()
    }

    Box(Modifier.fillMaxSize()) {
    val h = c.header
    val collapsing = rememberCollapsingHeaderState()
    Column(Modifier.fillMaxSize().background(h.bg).nestedScroll(collapsing.connection)) {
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
                        onAction(TaskAction.Deleted)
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
            // the title and the description go up as the page scrolls; Back, Edit and Delete stay
            Column(Modifier.collapsible(collapsing), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                        else if (status == TaskStatus.InProgress) Icon(AppIcons.HalfDisk, null, tint = h.accent, modifier = Modifier.size(30.dp))
                    }
                    Text(
                        t.title, color = h.fg, fontSize = HeaderSizes.taskTitle, lineHeight = HeaderSizes.taskTitleLine, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp,
                        textDecoration = if (t.done) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (t.desc.isNotEmpty()) Text(t.desc, color = h.fg.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp)
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pageSheet()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // no date, no "When"
            val said = t.onThisClock()
            val hours24 = DateFormat.is24HourFormat(LocalContext.current)
            val today = LocalToday.current
            t.day?.let { day ->
                Detail(AppIcons.Cal, "When", dayLabel(day, LocalToday.current).let { d -> if (daysFrom(LocalToday.current, day) < 0) "$d · ${dateLabel(day)}" else d } + if (said.time.isNotEmpty()) ", ${said.time}" else "")
            }
            t.duration?.let { Detail(AppIcons.Hourglass, "Duration", durationLabel(it)) }
            if (status == TaskStatus.InProgress) Detail(AppIcons.InProgress, "Status", if (onItsOwn) "In progress since ${said.time}" else "In progress")
            t.recurrence?.let { repeat ->
                Detail(AppIcons.Repeat, "Repeat", repeat.label)
                Detail(AppIcons.TaskCircle, "Habit", "${t.habit.total} completed · Streak ${t.currentStreak(LocalToday.current)} · Best ${t.habit.best}")
            }
            deadlineLabel(said)?.let { Detail(AppIcons.Deadline, "Deadline", it) }
            // the ones set on the task, and the one at its time from Profile
            val reminders = (t.reminders + listOfNotNull(state.reminderLead?.takeIf { t.day != null && t.time.isNotEmpty() }?.let { Reminder.Before(it) })).distinct()
            if (reminders.isNotEmpty()) Detail(AppIcons.Bell, "Reminders", reminders.joinToString(" · ") { reminderLabel(it, today) { time -> clockLabel(time, hours24) } })
            if (t.prio < 4) Detail(AppIcons.FlagFilled, "Priority", prioLabel(t.prio))
            project?.let { Detail(ProjectIcons.of(it), "Project", it.name) }
            if (t.tags.isNotEmpty() && notesAndTags) Detail(AppIcons.Tag, "Tags", t.tags.joinToString("  ") { "#$it" })
            if (t.who.isNotEmpty()) Detail(AppIcons.Person, "Assigned to", listOfNotNull(whoLabel(t.who), c.people.firstOrNull { it.name == t.who }?.role?.ifBlank { null }).joinToString(" · "))
            if (t.location.isNotEmpty()) Detail(AppIcons.Place, "Location", t.location)
            // what was written on Add, before AI tidied it (a task from a note keeps its words for Extract)
            if (t.noteId == null && t.source.isNotBlank() && t.source != t.title) Detail(AppIcons.Sparkle, "Written as", "“${t.source}”")
            if (reasons.isNotEmpty()) Detail(AppIcons.Sparkle, "Why it ranks where it does", reasons.joinToString(" · "))

            if (tasks.canHaveSubtasks(t.id)) {
                // subtasks: the direct ones, each opening its own page. Only top-level tasks have them (two levels).
                Spacer(Modifier.height(12.dp))
                val (doneBelow, totalBelow) = tasks.progressOf(t.id)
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
                    val (sd, st) = tasks.progressOf(sub.id)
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
                                    onAction(TaskAction.SubtaskToggled(sub.id))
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
                                sub.onThisClock().time.ifEmpty { null },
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
            val parent = byId[t.parentId]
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
                                onAction(TaskAction.Detached)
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
            if (notesAndTags) {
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
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onAction(TaskAction.NoteDetached) }.padding(8.dp),
                        )
                    }
                }
                if (note != null) {
                    val nc = state.spaces.firstOrNull { it.id == note.space } ?: c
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
                            Text(noteName(note.title, LocalToday.current), color = nc.onCard, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(AppIcons.Check, if (t.done) "Not done" else "Done", c.main, Color.White) { toggleDone() }
                // in progress by its time: only moving it puts it back to do
                if (!t.done && !onItsOwn) {
                    ActionPill(if (t.started) AppIcons.TaskCircle else AppIcons.InProgress, if (t.started) "To do" else "Start", Ink.Chip, Ink.Text) {
                        onAction(TaskAction.StartToggled)
                    }
                }
                if (!t.done) ActionPill(AppIcons.Snooze, "Tomorrow", Ink.Chip, Ink.Text) { onAction(TaskAction.Tomorrow) }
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
        val n = tasks.descendantsOf(t.id).size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${t.title}”?") },
            text = { Text("It has $n " + (if (n == 1) "subtask" else "subtasks") + ". Delete them too, or keep them one level up?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onAction(TaskAction.TreeDeleted)
                    onBack()
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onAction(TaskAction.DeletedKeepingSubtasks)
                    onBack()
                }) { Text("Keep subtasks") }
            },
        )
    }
    if (editing) {
        TaskEditor(
            task = t,
            projects = state.projects,
            onSave = {
                onAction(TaskAction.Saved(it))
                editing = false
            },
            onCancel = { editing = false },
            spaces = state.spaces,
            now = state.now,
        )
    }
    taskPicker?.let { mode ->
        val asParent = mode == "parent"
        TaskPicker(
            title = if (asParent) "Make it a subtask of…" else "Attach a task as subtask",
            subtitle = if (asParent) "Top-level tasks in ${c.name}" else "Tasks in ${c.name} without subtasks of their own",
            tasks = if (asParent) tasks.parentCandidates(t.id) else tasks.subtaskCandidates(t.id),
            current = if (asParent) t.parentId else null,
            space = c,
            onPick = { id ->
                taskPicker = null
                onAction(TaskAction.Nested(id, asParent))
            },
            onDismiss = { taskPicker = null },
        )
    }
    if (picking) {
        NotePicker(
            notes = state.notes,
            space = c,
            current = t.noteId,
            onPick = { id ->
                onAction(TaskAction.NotePicked(id))
                picking = false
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
private fun NotePicker(notes: List<Note>, space: Space, current: NoteId?, onPick: (NoteId) -> Unit, onDismiss: () -> Unit) {
    val c = space
    val notes = notes.filter { !it.isTemplate && it.space == space.id && (!it.archived || it.id == current) }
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
                            val first = parseBlocks(n.body).firstOrNull { it.text.isNotBlank() }?.text?.let(::plainText)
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

/**
 * Bottom sheet to choose a task: for parent ↔ subtask links, or one to put in a note. With [searchable], a field over the
 * tasks keeps those whose title has what is written in it.
 */
@Composable
internal fun TaskPicker(
    title: String, subtitle: String, tasks: List<Task>, current: TaskId?, space: Space, onPick: (TaskId) -> Unit, onDismiss: () -> Unit,
    searchable: Boolean = false,
) {
    val c = space
    var query by remember { mutableStateOf("") }
    val shown = remember(tasks, query) { if (query.isBlank()) tasks else tasks.filter { it.title.contains(query.trim(), ignoreCase = true) } }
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
            if (searchable) BasicTextField(
                query, { query = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Ink.Text, fontSize = 16.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.Text),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.Chip).padding(14.dp)
                    .semantics { contentDescription = "Search tasks" },
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("Search tasks", color = Ink.Muted, fontSize = 16.sp)
                        inner()
                    }
                },
            )
            if (shown.isEmpty()) Text("No task fits here yet.", color = Ink.Text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { task ->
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
                                listOfNotNull(whenLabel(task.onThisClock(), LocalToday.current), prioMarks(task.prio).ifEmpty { null }).joinToString(" · "),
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

/** One of the buttons at the bottom of the page: three fit side by side, the icon and word centred on one line. */
@Composable
private fun RowScope.ActionPill(icon: ImageVector, label: String, background: Color, fg: Color, onClick: () -> Unit) {
    Pill(onClick = onClick, background = background, height = 52.dp, startPad = 8.dp, endPad = 8.dp, modifier = Modifier.weight(1f)) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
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
