package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.personInitials
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.data.spaceOf
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.NO_PRIORITY
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.prioMarks
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    store: AppStore,
    toaster: Toaster,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    /** Show only the tasks attached to this note (from the note's "tasks" button). */
    noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
) {
    // the space and the filters stay as they were left, also after closing the app
    val sp = spaceOf(store.tasksSpace)
    val scope = sp?.id // null: all spaces
    val spaceProjects = if (scope != null) store.projectsIn(scope) else emptyList()
    // a project or a person saved and no longer there counts as any
    val filters = store.taskFilters.keeping(spaceProjects.map { it.id.value }, sp?.people.orEmpty().map { it.name })
    var sheet by remember { mutableStateOf(false) }
    fun pickScope(id: SpaceId?) {
        if (store.sharedSpaceNavigation) { store.selectSpaceScope(id); return }
        if (id != scope) store.taskFilters = filters.forOtherSpace()
        store.tasksSpace = id
    }

    val h = sp?.header ?: NeutralHeader
    val main by animateColorAsState(h.bg, tween(300), label = "scope")

    val filterNote = store.note(noteFilter)
    val visible = store.tasks.filter { t ->
        (scope == null || t.space == scope) && (filterNote == null || t.noteId == filterNote.id) && filters.matches(t, store.today)
    }
    val openCount = visible.count { !it.done }
    // subtasks sit indented under their parent; one whose parent is filtered out shows at the top level
    val visibleIds = visible.map { it.id }.toSet()
    val roots = visible.filter { it.parentId == null || it.parentId !in visibleIds }
    // tasks with no date first, as the Inbox (the nearest deadline at the top); then by day
    val groups = roots.groupBy { it.day }.toSortedMap(nullsFirst())
        .mapValues { (day, list) -> if (day == null) list.sortedWith(compareBy(nullsLast()) { it.deadline }) else list }
    var collapsed by remember { mutableStateOf(setOf<TaskId>()) }
    var confirmComplete by remember { mutableStateOf<Task?>(null) }
    fun tree(t: Task, level: Int, seen: MutableSet<TaskId> = mutableSetOf()): List<Pair<Task, Int>> {
        if (!seen.add(t.id)) return emptyList()
        val kids = if (t.id in collapsed) emptyList() else visible.filter { it.parentId == t.id }
        return listOf(t to level) + kids.flatMap { tree(it, level + 1, seen) }
    }
    /** Ticks [t] (or unticks it) with [tickAll]; with completed tasks hidden it leaves the list, so the toast has Undo for [ids]. */
    fun tick(t: Task, ids: List<TaskId>, tickAll: () -> Unit) {
        val before = (ids + store.descendants(t.id).map { it.id }).distinct().mapNotNull(store::task)
        tickAll()
        if (!t.done && (filters.hideDone || t.recurrence != null)) {
            val message = if (t.recurrence != null) "“${t.title}” done · Next: ${dayLabel(store.task(t.id)?.day, store.today)}" else "“${t.title}” done"
            toaster.show(message, "Undo") { store.restoreTasks(before) }
        }
    }
    fun toggle(t: Task) {
        if (!t.done && store.descendants(t.id).any { !it.done }) confirmComplete = t else tick(t, listOf(t.id)) { store.toggleTask(t.id) }
    }

    // a swipe on a task (Profile → Swipe on a task); a day or a deadline is picked on the calendar first
    var picking by remember { mutableStateOf<Pair<Task, SwipeAction>?>(null) }
    fun swiped(t: Task, a: SwipeAction) {
        when (a) {
            SwipeAction.Off -> Unit
            SwipeAction.Complete -> toggle(t)
            SwipeAction.Snooze -> {
                store.moveToTomorrow(t.id)
                toaster.show("“${t.title}”: " + dayLabel(store.task(t.id)?.day, store.today).lowercase(), "Undo") { store.updateTask(t) }
            }
            SwipeAction.RemindLater -> {
                val at = LocalDateTime.now().plusHours(1).truncatedTo(ChronoUnit.MINUTES)
                store.remindAgain(t.id, at)
                toaster.show("Reminder at %d:%02d".format(at.hour, at.minute), "Undo") { store.updateTask(t) }
            }
            SwipeAction.Day, SwipeAction.Deadline -> picking = t to a
        }
    }
    val filtersOn = filters.any

    Box(Modifier.fillMaxSize().background(main)) {
        Column(Modifier.fillMaxSize()) {
            // header
            Column(Modifier.statusBarsPadding()) {
                Row(
                    Modifier.padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = if (store.sharedSpaceNavigation) 24.dp else 0.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(sp?.name ?: "All tasks", color = h.title, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                        Text("$openCount open", color = h.fg, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                        if (filterNote != null) {
                            Pill(
                                onClick = onClearNoteFilter,
                                background = Ink.Elevated,
                                height = 36.dp,
                                startPad = 12.dp,
                                endPad = 10.dp,
                                modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = "Showing tasks of “${filterNote.title}”. Tap to show all" },
                            ) {
                                Icon(AppIcons.NoteDoc, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                Text(filterNote.title, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Icon(AppIcons.Close, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Box {
                        RoundIconButton(
                            AppIcons.Filter,
                            if (filtersOn) "Filters (active)" else "Filters",
                            { sheet = true },
                            iconSize = 24.dp,
                            // a little lighter than the other buttons on a header, as before low colour
                            background = if (Appearance.lowColour) h.fill else Color.White.copy(alpha = 0.2f),
                            tint = h.fg,
                        )
                        if (filtersOn) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-8).dp, y = 8.dp)
                                    .size(10.dp)
                                    .background(h.accent, CircleShape)
                                    .border(2.dp, if (Appearance.lowColour) h.bg else Color.Black.copy(alpha = 0.35f), CircleShape),
                            )
                        }
                    }
                }
                if (!store.sharedSpaceNavigation) Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (spaceProjects.isEmpty()) 24.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScopeChip("All", scope == null, null, NeutralHeader.strong, NeutralHeader.onStrong, h) { pickScope(null) }
                    Spaces.forEach { s ->
                        SpaceScopeChip(s, scope == s.id, h) { pickScope(s.id) }
                    }
                }
                // the projects of the chosen space
                if (spaceProjects.isNotEmpty() && sp != null) {
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (listOf("All projects" to null, "No project" to NO_PROJECT) + spaceProjects.map { it.name to it.id.value }).forEach { (name, id) ->
                            ScopeChip(name, filters.project == id, null, h.strong, h.onStrong, h, height = 36.dp) { store.taskFilters = filters.copy(project = id) }
                        }
                    }
                }
            }

            // task list
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Ink.Surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
            ) {
                if (groups.isEmpty()) {
                    item {
                        Text(
                            "Nothing here. Try changing the filters.",
                            color = Ink.Muted, fontSize = 16.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                        )
                    }
                }
                groups.forEach { (day, tasks) ->
                    item(key = "h$day") {
                        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (day == null) "Inbox" else dayLabel(day, LocalToday.current), color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (day == null) Text("no date", color = Ink.Muted, fontSize = 14.sp)
                            else if (daysFrom(LocalToday.current, day) <= 1) Text(dateLabel(day), color = Ink.Muted, fontSize = 14.sp)
                        }
                    }
                    items(tasks.flatMap { tree(it, 0) }, key = { it.first.id.value }) { (t, level) ->
                        val (subDone, subTotal) = store.progress(t.id)
                        // a subtask under its parent only says where it is when that differs from the parent
                        val parent = if (level > 0) store.task(t.parentId) else null
                        SwipeRow(store.swipeRight, store.swipeLeft, spaceFor(t.space).main, onSwipe = { swiped(t, it) }) {
                            TaskRow(
                                t,
                                showSpace = scope == null && parent?.space != t.space,
                                project = if (filters.project == null && (parent == null || parent.projectId != t.projectId)) store.project(t.projectId)?.name else null,
                                level = level,
                                parentTitle = if (level == 0) store.task(t.parentId)?.title else null,
                                showDay = level > 0 && t.day != day && t.day != null,
                                progress = if (subTotal > 0) subDone to subTotal else null,
                                expanded = t.id !in collapsed,
                                onExpand = { collapsed = if (t.id in collapsed) collapsed - t.id else collapsed + t.id },
                                onOpen = { onOpenTask(t.id) },
                                myInitials = store.initials,
                            ) { toggle(t) }
                        }
                    }
                }
            }

            // navigation
            BottomNav(
                preferences = store.navigation,
                selected = NavTab.Tasks,
                activeBg = sp?.container ?: Ink.NeutralContainer,
                activeFg = sp?.ink ?: Ink.Text,
                onSelect = onNav,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (store.sharedSpaceNavigation) SpaceNavigationRail(scope, ::pickScope, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))

        // filter sheet
        AnimatedVisibility(sheet, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x7314141B))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close filters",
                    ) { sheet = false },
            )
        }
        AnimatedVisibility(
            sheet,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // the space's colour, or a neutral one that shows on the page in both themes
            val accent = sp?.main ?: Ink.Accent
            val onAccent = if (sp != null) Color.White else Ink.OnAccent
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .background(Ink.Elevated, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Filters", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Pill(onClick = { store.taskFilters = TaskFilters() }, background = Color.Transparent, startPad = 8.dp, endPad = 8.dp) {
                        Text("Reset", color = if (Appearance.dark) sp?.ink ?: Ink.Text else accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
                // the choices scroll when they don't fit; the button stays below them
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    FilterChoices(
                        "Priority", listOf("Any" to 0, "!!! Urgent" to 1, "!! High" to 2, "! Medium" to 3, "No priority" to NO_PRIORITY),
                        filters.prio, accent, onAccent,
                    ) { store.taskFilters = filters.copy(prio = it) }
                    FilterChoices("When", DayFilter.entries.map { it.label to it }, filters.day, accent, onAccent) { store.taskFilters = filters.copy(day = it) }
                    // a space's own projects once one is chosen; "no project" across all of them too
                    FilterChoices(
                        "Project", listOf("Any" to null, "No project" to NO_PROJECT) + spaceProjects.map { it.name to it.id.value },
                        filters.project, accent, onAccent,
                    ) { store.taskFilters = filters.copy(project = it) }
                    FilterChoices(
                        "Assigned to", listOf("Anyone" to null, "Me" to ME, "Nobody" to "") + sp?.people.orEmpty().map { it.name to it.name },
                        filters.who, accent, onAccent,
                    ) { store.taskFilters = filters.copy(who = it) }
                    SwitchRow("Hide completed", filters.hideDone, accent, onAccent) { store.taskFilters = filters.copy(hideDone = !filters.hideDone) }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(accent)
                        .clickable(role = Role.Button) { sheet = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Show ${visible.size} tasks", color = onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    BackHandler(enabled = sheet) { sheet = false }

    picking?.let { (t, a) ->
        val isDay = a == SwipeAction.Day
        DayPickerDialog(
            initial = if (isDay) t.day else (t.deadline ?: t.day),
            onPick = { offset ->
                val before = store.task(t.id) ?: return@DayPickerDialog
                // a new deadline day keeps its time
                val after = if (isDay) before.copy(day = offset) else before.copy(deadline = offset)
                store.updateTask(after)
                toaster.show(if (isDay) "“${t.title}”: " + dayLabel(offset, store.today).lowercase() else "Deadline " + deadlineLabel(after), "Undo") { store.updateTask(before) }
            },
            onDismiss = { picking = null },
        )
    }

    confirmComplete?.let { t ->
        CompleteParentDialog(
            t, store.descendants(t.id).count { !it.done },
            onAll = {
                val open = (store.descendants(t.id) + t).filter { !it.done }.map { it.id }
                tick(t, open) { store.completeTree(t.id) }
                confirmComplete = null
            },
            onOnlyThis = { tick(t, listOf(t.id)) { store.toggleTask(t.id) }; confirmComplete = null },
            onDismiss = { confirmComplete = null },
        )
    }
}

@Composable
fun ScopeChip(name: String, on: Boolean, dot: Color?, strong: Color, onStrong: Color, h: Header, height: Dp = 44.dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .height(height)
            .clip(shape)
            .background(if (on) strong else Color.Transparent)
            .border(1.dp, if (on) strong else h.line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (on) "$name, selected" else name }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(name, color = if (on) onStrong else h.fg, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

/** A space's chip on header [h]: chosen, it takes the space's own colours, so it shows them on any header. */
@Composable
fun SpaceScopeChip(s: Space, on: Boolean, h: Header, onClick: () -> Unit) {
    val dot = when {
        !Appearance.lowColour -> if (on) s.main else s.pale
        on -> Color.White
        else -> s.main
    }
    ScopeChip(s.name, on, dot, s.header.strong, s.header.onStrong, h, onClick = onClick)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(
    t: Task,
    showSpace: Boolean,
    project: String?,
    level: Int,
    parentTitle: String?,
    showDay: Boolean,
    progress: Pair<Int, Int>?,
    expanded: Boolean,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    /** Your initials, for the badge of a task assigned to you. */
    myInitials: String,
    onToggle: () -> Unit,
) {
    val c = spaceFor(t.space)
    Row(
        Modifier.padding(start = (minOf(level, 4) * 24).dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .semantics { contentDescription = (if (t.done) "Mark as not done: " else "Complete: ") + t.title },
            contentAlignment = Alignment.Center,
        ) {
            val ring by animateColorAsState(if (t.done) c.main else c.container, label = "ring")
            Box(
                Modifier
                    .size(24.dp)
                    .background(ring, CircleShape)
                    .border(2.dp, c.main, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (t.done) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Column(Modifier.weight(1f).clickable(onClickLabel = "Open task", onClick = onOpen)) {
            Row(
                Modifier.padding(top = 11.dp, end = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        t.title,
                        color = if (t.done) Ink.Faint else Ink.Text,
                        fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
                        textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    )
                    if (parentTitle != null) Text("Subtask of “$parentTitle”", color = Ink.Muted, fontSize = 13.sp)
                    if (t.desc.isNotEmpty()) Text(t.desc, color = Ink.Muted, fontSize = 14.sp, lineHeight = 19.sp)
                    FlowRow(
                        Modifier.padding(top = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showSpace) {
                            Meta {
                                Box(Modifier.size(8.dp).background(c.main, CircleShape))
                                Text(c.name, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (project != null) Meta {
                            Icon(AppIcons.Folder, null, tint = c.ink, modifier = Modifier.size(14.dp))
                            Text(project, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        if (showDay) Meta {
                            Icon(AppIcons.CalSmall, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            Text(dayLabel(t.day, LocalToday.current), color = Ink.Muted, fontSize = 13.sp) // only shown when it has a date
                        }
                        t.recurrence?.let { repeat ->
                            Meta {
                                Icon(AppIcons.Repeat, null, tint = c.ink, modifier = Modifier.size(14.dp))
                                Text(repeat.label, color = c.ink, fontSize = 13.sp)
                            }
                        }
                        if (t.time.isNotEmpty()) Meta {
                            Icon(AppIcons.Clock, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            Text(t.time, color = Ink.Muted, fontSize = 13.sp)
                        }
                        deadlineLabel(t)?.let { d ->
                            Meta {
                                Icon(AppIcons.CalSmall, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                                Text("Deadline $d", color = Ink.Muted, fontSize = 13.sp)
                            }
                        }
                        if (t.prio < 4) Meta {
                            val col = if (t.prio == 1) Ink.Text else Ink.Muted
                            Icon(AppIcons.FlagFilled, null, tint = col, modifier = Modifier.size(14.dp))
                            Text(prioMarks(t.prio), color = col, fontSize = 13.sp, fontWeight = if (t.prio == 1) FontWeight.Bold else FontWeight.Medium)
                        }
                        if (t.location.isNotEmpty()) Meta {
                            Icon(AppIcons.Place, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            Text(t.location, color = Ink.Muted, fontSize = 13.sp)
                        }
                        t.tags.forEach { tag -> Text("#$tag", color = Ink.Muted, fontSize = 13.sp) }
                    }
                }
                if (progress != null) {
                    // "2/3" and a chevron to fold the subtasks away
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (progress.first == progress.second) c.container else Ink.Chip)
                            .clickable(onClickLabel = if (expanded) "Hide subtasks" else "Show subtasks", onClick = onExpand)
                            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("${progress.first}/${progress.second}", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Icon(if (expanded) AppIcons.ChevronUp else AppIcons.ChevronDown, null, tint = c.ink, modifier = Modifier.size(18.dp))
                    }
                }
                if (t.who.isNotEmpty()) {
                    val you = t.who == ME
                    Box(
                        Modifier
                            .padding(top = 1.dp)
                            .size(28.dp)
                            .background(if (you) Ink.Accent else Ink.NeutralContainer, CircleShape)
                            .semantics { contentDescription = "Assigned to " + whoLabel(t.who) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (you) myInitials else personInitials(t.who), color = if (you) Ink.OnAccent else Ink.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

@Composable
private fun Meta(content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

/** A filter's choices as a row of chips (wrapping), [selected] filled with [accent]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> FilterChoices(title: String, choices: List<Pair<String, T>>, selected: T, accent: Color, onAccent: Color, onPick: (T) -> Unit) {
    Column {
        Text(title, color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (n, v) ->
                val on = selected == v
                Box(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) accent else Color.Transparent)
                        .border(1.dp, if (on) accent else Ink.Outline, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onPick(v) }
                        .semantics { contentDescription = "$title: " + if (on) "$n, selected" else n }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(n, color = if (on) onAccent else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, accent: Color, onAccent: Color, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Switch, onClick = onToggle)
            .semantics { contentDescription = label + if (on) ", on" else ", off" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        val knob by animateDpAsState(if (on) 24.dp else 16.dp, label = "knob")
        val x by animateDpAsState(if (on) 24.dp else 6.dp, label = "knobX")
        Box(
            Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (on) accent else Ink.NeutralContainer)
                .then(if (on) Modifier else Modifier.border(2.dp, Ink.Faint, RoundedCornerShape(16.dp))),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(x.roundToPx(), 0) }
                    .size(knob)
                    .background(if (on) onAccent else Ink.Faint, CircleShape),
            )
        }
    }
}
