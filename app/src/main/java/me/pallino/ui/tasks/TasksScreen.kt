package me.pallino.ui.tasks

import me.pallino.ui.workspace.PathTarget
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.common.rememberCollapsingHeaderState
import me.pallino.ui.common.collapsible
import me.pallino.ui.common.HoldPageGestures
import me.pallino.ui.common.TopOnNewChoice
import me.pallino.ui.spaces.SpaceRail
import me.pallino.ui.workspace.AddButton
import me.pallino.ui.workspace.FolderPills
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.workspace.crumbs
import me.pallino.ui.workspace.overviewFolders
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import me.pallino.ui.*
import me.pallino.ui.theme.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import me.pallino.data.ME
import me.pallino.data.personInitials
import me.pallino.data.whoLabel
import me.pallino.data.Space
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.pallino.logic.tasks.descendantsOf
import me.pallino.logic.tasks.progressOf
import me.pallino.data.NoteId
import me.pallino.data.TaskId
import me.pallino.data.SwipeAction
import me.pallino.data.Task
import me.pallino.logic.dateLabel
import me.pallino.logic.deadlineLabel
import me.pallino.logic.dayLabel
import me.pallino.logic.daysFrom
import me.pallino.logic.DayFilter
import me.pallino.logic.NO_PRIORITY
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.TaskFilters
import me.pallino.logic.tasks.statusAt
import me.pallino.data.tasks.TaskStatus
import me.pallino.logic.prioMarks
import me.pallino.logic.prioLabel
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.clearAndSetSemantics
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import me.pallino.logic.tasks.durationLabel

/** The views of Tasks one tap away, over the list: some of its filters, as the web has them. */
private enum class TaskView(val label: String, val icon: ImageVector, val day: DayFilter = DayFilter.Any, val who: String? = null) {
    All("All", AppIcons.ListCheck),
    Overdue("Overdue", AppIcons.Warning, DayFilter.Overdue),
    Today("Today", AppIcons.CalSmall, DayFilter.Today),
    Week("Next 7 days", AppIcons.CalFrame, DayFilter.Week),
    Mine("Assigned to me", AppIcons.Person, who = ME),
}

/** Tasks ([TasksViewModel]); the lifecycle boundary. */
@Composable
fun TasksRoute(
    viewModel: TasksViewModel,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
    workspace: Workspace,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TasksScreen(state, viewModel::onAction, onNav, onOpenTask, noteFilter, onClearNoteFilter, workspace)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    state: TasksUiState,
    onAction: (TasksAction) -> Unit,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    /** Show only the tasks attached to this note (from the note's "tasks" button). */
    noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
    /** The path bar with Filters, Search and Profile at the top, Add as a + over the list. */
    workspace: Workspace,
) {
    // the space and the filters stay as they were left, also after closing the app
    val sp = state.space
    val scope = sp?.id // null: all spaces
    val spaceProjects = state.projects
    val filters = state.filters
    var sheet by remember { mutableStateOf(false) }
    fun setFilters(f: TaskFilters) = onAction(TasksAction.FiltersChanged(f))

    val h = WorkspaceInk.header

    val filterNoteTitle = noteFilter?.let { state.noteTitles[it] }
    val visible = if (filterNoteTitle == null) state.visible else state.visible.filter { it.noteId == noteFilter }
    val byId = remember(state.tasks) { state.tasks.associateBy { it.id } }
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
    fun toggle(t: Task) {
        if (!t.done && state.tasks.descendantsOf(t.id).any { !it.done }) confirmComplete = t else onAction(TasksAction.Toggled(t.id))
    }

    // a swipe on a task (Profile → Swipe on a task); a day or a deadline is picked on the calendar first
    var picking by remember { mutableStateOf<Pair<Task, SwipeAction>?>(null) }
    fun swiped(t: Task, a: SwipeAction) {
        when (a) {
            SwipeAction.Off -> Unit
            SwipeAction.Complete -> toggle(t)
            SwipeAction.Snooze -> onAction(TasksAction.Snoozed(t.id))
            SwipeAction.RemindLater -> onAction(TasksAction.RemindLater(t.id))
            SwipeAction.Day, SwipeAction.Deadline -> picking = t to a
            SwipeAction.Start -> onAction(TasksAction.StartToggled(t.id))
        }
    }
    // the project is the folder opened, not a filter
    val filtersOn = filters.copy(project = null).any
    val project = spaceProjects.firstOrNull { it.id.value == filters.project }
    val inbox = filters.project == NO_PROJECT
    val filtersButton: @Composable () -> Unit = {
        Box {
            RoundIconButton(
                AppIcons.Filter,
                if (filtersOn) "Filters (active)" else "Filters",
                { sheet = true },
                size = 40.dp,
                iconSize = 22.dp,
                background = Color.Transparent,
                tint = Ink.Text,
            )
            if (filtersOn) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-6).dp, y = 6.dp)
                        .size(10.dp)
                        .background(Ink.Text, CircleShape)
                        .border(2.dp, WorkspaceInk.Page, CircleShape),
                )
            }
        }
    }

    // scrolling the list takes the folders up; the views stay
    val collapsing = rememberCollapsingHeaderState()
    val list = rememberLazyListState()
    val again = rememberCoroutineScope()
    HoldPageGestures(sheet)
    TopOnNewChoice(scope to filters.project) {
        collapsing.show()
        list.scrollToItem(0)
    }
    Box(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        Column(Modifier.fillMaxSize().nestedScroll(collapsing.connection)) {
            // where it is, as a path: it stays as the list scrolls
            PathBar(workspace, crumbs(WorkspaceSection.Tasks, sp, project, inbox))
            Column {
                // the tasks come first: the folders inside this one are a low row, and go up with the list
                Box(Modifier.collapsible(collapsing)) {
                    FolderPills(
                        overviewFolders(WorkspaceSection.Tasks, workspace.folders, sp?.id, filters.project), workspace.onGo,
                        Modifier.padding(top = 10.dp),
                    )
                }
                if (filterNoteTitle != null) Row(
                    Modifier.padding(start = 20.dp, end = 20.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        if (filterNoteTitle != null) {
                            Pill(
                                onClick = onClearNoteFilter,
                                background = Ink.Elevated,
                                height = 36.dp,
                                startPad = 12.dp,
                                endPad = 10.dp,
                                modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = "Showing tasks of “$filterNoteTitle”. Tap to show all" },
                            ) {
                                Icon(AppIcons.NoteDoc, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                Text(filterNoteTitle, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Icon(AppIcons.Close, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // the folders pick the space and the project; here, the views of the web app
                        TaskView.entries.forEach { v ->
                            val view = filters.copy(day = v.day, who = v.who)
                            ScopeChip(v.label, filters == view, null, h.strong, h.onStrong, h, height = 36.dp, icon = v.icon) { setFilters(view) }
                        }
                    }
                    filtersButton()
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
            }

            // task list
            LazyColumn(
                state = list,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                // room for the + under the last task
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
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
                        val (subDone, subTotal) = state.tasks.progressOf(t.id)
                        // a subtask under its parent only says where it is when that differs from the parent
                        val parent = if (level > 0) byId[t.parentId] else null
                        val space = state.spaces.firstOrNull { it.id == t.space } ?: return@items
                        SwipeRow(
                            // only to the left: a swipe to the right is the system's Back on many phones
                            right = SwipeAction.Off, left = state.swipeLeft, space.main, onSwipe = { swiped(t, it) },
                        ) {
                            TaskRow(
                                t, space,
                                showSpace = scope == null && parent?.space != t.space,
                                project = if (filters.project == null && (parent == null || parent.projectId != t.projectId)) t.projectId?.let(state.projectNames::get) else null,
                                projectIcon = ProjectIcons.of(t.projectId?.let(state.projectIcons::get)),
                                level = level,
                                parentTitle = if (level == 0) byId[t.parentId]?.title else null,
                                showDay = level > 0 && t.day != day && t.day != null,
                                progress = if (subTotal > 0) subDone to subTotal else null,
                                expanded = t.id !in collapsed,
                                onExpand = { collapsed = if (t.id in collapsed) collapsed - t.id else collapsed + t.id },
                                onOpen = { onOpenTask(t.id) },
                                myInitials = state.initials,
                                inProgress = t.statusAt(state.now) == TaskStatus.InProgress,
                            ) { toggle(t) }
                        }
                    }
                }
            }

            // navigation
            Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
            BottomNav(
                preferences = state.navigation,
                selected = NavTab.Tasks,
                activeBg = sp?.container ?: Ink.NeutralContainer,
                activeFg = sp?.ink ?: Ink.Text,
                onSelect = onNav,
                modifier = Modifier.fillMaxWidth(),
                onAgain = {
                    if (list.canScrollBackward) again.launch { collapsing.show(); list.animateScrollToItem(0) }
                    else if (sp != null) workspace.onGo(PathTarget.Overview(WorkspaceSection.Tasks))
                },
            )
        }

        AddButton(
            workspace.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 17.dp),
        )
        if (state.spaceDots) SpaceRail(state.spaces, scope, { onAction(TasksAction.SpacePicked(it)) }, Modifier.align(Alignment.CenterEnd))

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
                    Pill(onClick = { setFilters(TaskFilters()) }, background = Color.Transparent, startPad = 8.dp, endPad = 8.dp) {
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
                    ) { setFilters(filters.copy(prio = it)) }
                    FilterChoices("When", DayFilter.entries.map { it.label to it }, filters.day, accent, onAccent) { setFilters(filters.copy(day = it)) }
                    FilterChoices(
                        "Status", listOf("Any" to null, "To do" to TaskStatus.Todo, "In progress" to TaskStatus.InProgress),
                        filters.status, accent, onAccent,
                    ) { setFilters(filters.copy(status = it)) }
                    // a space's own projects once one is chosen; "no project" across all of them too
                    FilterChoices(
                        "Project", listOf("Any" to null, "No project" to NO_PROJECT) + spaceProjects.map { it.name to it.id.value },
                        filters.project, accent, onAccent,
                    ) { setFilters(filters.copy(project = it)) }
                    FilterChoices(
                        "Assigned to", listOf("Anyone" to null, "Me" to ME, "Nobody" to "") + sp?.people.orEmpty().map { it.name to it.name },
                        filters.who, accent, onAccent,
                    ) { setFilters(filters.copy(who = it)) }
                    SwitchRow("Hide completed", filters.hideDone, accent, onAccent) { setFilters(filters.copy(hideDone = !filters.hideDone)) }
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
            // a new deadline day keeps its time
            onPick = { date -> onAction(TasksAction.DatePicked(t.id, date, isDay)) },
            onDismiss = { picking = null },
        )
    }

    confirmComplete?.let { t ->
        CompleteParentDialog(
            t, state.tasks.descendantsOf(t.id).count { !it.done },
            onAll = {
                onAction(TasksAction.TreeCompleted(t.id))
                confirmComplete = null
            },
            onOnlyThis = { onAction(TasksAction.Toggled(t.id)); confirmComplete = null },
            onDismiss = { confirmComplete = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(
    t: Task,
    c: Space,
    showSpace: Boolean,
    project: String?,
    projectIcon: ImageVector,
    level: Int,
    parentTitle: String?,
    showDay: Boolean,
    progress: Pair<Int, Int>?,
    expanded: Boolean,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    /** Your initials, for the badge of a task assigned to you. */
    myInitials: String,
    /** Started, by hand or by its time: half of its circle is filled. */
    inProgress: Boolean,
    onToggle: () -> Unit,
) {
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
                .semantics {
                    contentDescription = (if (t.done) "Mark as not done: " else if (inProgress) "In progress. Complete: " else "Complete: ") + t.title
                },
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
                else if (inProgress) Icon(AppIcons.HalfDisk, null, tint = c.main, modifier = Modifier.size(24.dp))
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
                    // a list shows what tells tasks apart, as icons and values: the description is on the task's page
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
                            Icon(projectIcon, null, tint = c.ink, modifier = Modifier.size(14.dp))
                            Text(project, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        if (parentTitle != null) Meta(said = "Subtask of “$parentTitle”") {
                            Icon(AppIcons.Subtask, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            Text(parentTitle, color = Ink.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        // with a time, how long goes after it ("3:00 PM · 1 h"); without, on its own
                        if (t.time.isNotEmpty()) Meta {
                            Icon(AppIcons.Clock, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                            Text(t.time + t.duration?.let { " · " + durationLabel(it) }.orEmpty(), color = Ink.Muted, fontSize = 13.sp)
                        } else t.duration?.let { d ->
                            Meta {
                                Icon(AppIcons.Hourglass, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                                Text(durationLabel(d), color = Ink.Muted, fontSize = 13.sp)
                            }
                        }
                        deadlineLabel(t)?.let { d ->
                            Meta(said = "Deadline $d") {
                                Icon(AppIcons.Deadline, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                                Text(d, color = Ink.Muted, fontSize = 13.sp)
                            }
                        }
                        if (t.prio < 4) Meta(said = prioLabel(t.prio)) {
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
                val you = t.who == ME
                // with nobody else in the space, every task is yours: nothing to say
                if (t.who.isNotEmpty() && (!you || c.people.isNotEmpty())) {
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

/** An icon and its value in a task's row; [said] reads it out whole where the icon stands for a word. */
@Composable
private fun Meta(said: String? = null, content: @Composable () -> Unit) {
    Row(
        if (said != null) Modifier.clearAndSetSemantics { contentDescription = said } else Modifier,
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

/** A filter's choices as a row of chips (wrapping), [selected] filled with [accent]. */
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
