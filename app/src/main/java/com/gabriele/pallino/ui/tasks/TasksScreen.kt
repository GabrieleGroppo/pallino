package com.gabriele.pallino.ui.tasks

import com.gabriele.pallino.ui.common.rememberCollapsingHeaderState
import com.gabriele.pallino.ui.common.collapsible
import com.gabriele.pallino.ui.common.HoldPageGestures
import com.gabriele.pallino.ui.menu.AddButton
import com.gabriele.pallino.ui.menu.MenuActions
import com.gabriele.pallino.ui.menu.MenuBar
import com.gabriele.pallino.ui.menu.NavBarHeight
import com.gabriele.pallino.ui.menu.sideMenuTabs
import com.gabriele.pallino.ui.menu.TopOnNewChoice
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.gabriele.pallino.ui.*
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
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.personInitials
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.data.Space
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.logic.tasks.progressOf
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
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
import com.gabriele.pallino.logic.tasks.statusAt
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.prioMarks
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import com.gabriele.pallino.logic.tasks.durationLabel

/** Tasks ([TasksViewModel]); the lifecycle boundary. */
@Composable
fun TasksRoute(
    viewModel: TasksViewModel,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
    menu: MenuActions? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TasksScreen(state, viewModel::onAction, onNav, onOpenTask, noteFilter, onClearNoteFilter, menu)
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
    /** The Labs' side menu: ☰, Search and Filters at the top, views for chips, Add as a + over the list. */
    menu: MenuActions? = null,
) {
    // the space and the filters stay as they were left, also after closing the app
    val sp = state.space
    val scope = sp?.id // null: all spaces
    val spaceProjects = state.projects
    val filters = state.filters
    var sheet by remember { mutableStateOf(false) }
    fun pickScope(id: SpaceId?) = onAction(TasksAction.ScopePicked(id))
    fun setFilters(f: TaskFilters) = onAction(TasksAction.FiltersChanged(f))

    val h = sp?.header ?: NeutralHeader
    val main by animateColorAsState(h.bg, tween(300), label = "scope")

    val filterNoteTitle = noteFilter?.let { state.noteTitles[it] }
    val visible = if (filterNoteTitle == null) state.visible else state.visible.filter { it.noteId == noteFilter }
    val byId = remember(state.tasks) { state.tasks.associateBy { it.id } }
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
    // with the side menu the project is the menu's choice, not a filter
    val filtersOn = (if (menu != null) filters.copy(project = null) else filters).any
    // with the side menu the title is the project chosen there, if any
    val projectName = if (menu == null) null else filters.project?.let { p ->
        if (p == NO_PROJECT) "Inbox" else spaceProjects.firstOrNull { it.id.value == p }?.name
    }
    val title = projectName ?: sp?.name ?: "All tasks"
    val where = when {
        menu == null -> ""
        sp == null -> " · all spaces"
        projectName != null -> " · " + sp.name
        else -> ""
    }
    val filtersButton: @Composable () -> Unit = {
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

    // scrolling the list takes the title up; the chips stay
    val collapsing = rememberCollapsingHeaderState()
    val list = rememberLazyListState()
    HoldPageGestures(sheet)
    if (menu != null) TopOnNewChoice(scope to filters.project) { list.scrollToItem(0) }
    Box(Modifier.fillMaxSize().background(main)) {
        Column(Modifier.fillMaxSize().nestedScroll(collapsing.connection)) {
            // header
            Column(Modifier.statusBarsPadding()) {
                if (menu != null) MenuBar(h, title, collapsing.collapsed, menu.onMenu, menu.onSearch) { filtersButton() }
                Row(
                    Modifier.collapsible(collapsing).padding(start = 24.dp, end = 20.dp, top = if (menu != null) 8.dp else 16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = h.title, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                        Text("$openCount open$where", color = h.fg, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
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
                    if (menu == null) filtersButton()
                }
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (menu != null || spaceProjects.isEmpty()) 24.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (menu != null) {
                        // the menu picks the space and the project; here, the views of the web app
                        listOf(
                            "All" to filters.copy(day = DayFilter.Any, who = null),
                            "Today" to filters.copy(day = DayFilter.Today, who = null),
                            "Next 7 days" to filters.copy(day = DayFilter.Week, who = null),
                            "Assigned to me" to filters.copy(day = DayFilter.Any, who = ME),
                        ).forEach { (name, view) ->
                            ScopeChip(name, filters == view, null, h.strong, h.onStrong, h, height = 40.dp) { setFilters(view) }
                        }
                    } else {
                        ScopeChip("All", scope == null, null, NeutralHeader.strong, NeutralHeader.onStrong, h) { pickScope(null) }
                        // with the shared navigation the dots on the right pick the space; All stays here
                        if (!state.sharedNavigation) state.spaces.forEach { s ->
                            SpaceScopeChip(s, scope == s.id, h) { pickScope(s.id) }
                        }
                    }
                }
                // the projects of the chosen space
                if (menu == null && spaceProjects.isNotEmpty() && sp != null) {
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (listOf("All projects" to null, "No project" to NO_PROJECT) + spaceProjects.map { it.name to it.id.value }).forEach { (name, id) ->
                            ScopeChip(name, filters.project == id, null, h.strong, h.onStrong, h, height = 36.dp) { setFilters(filters.copy(project = id)) }
                        }
                    }
                }
            }

            // task list
            LazyColumn(
                state = list,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Ink.Surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
                // with the side menu, room for the + under the last task
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = if (menu != null) 96.dp else 16.dp),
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
                            // with the side menu a swipe to the right opens it, also from a task
                            right = if (menu != null) SwipeAction.Off else state.swipeRight, left = state.swipeLeft, space.main,
                            onSwipe = { swiped(t, it) }, actions = listOf(state.swipeRight, state.swipeLeft),
                        ) {
                            TaskRow(
                                t, space,
                                showSpace = scope == null && parent?.space != t.space,
                                project = if (filters.project == null && (parent == null || parent.projectId != t.projectId)) t.projectId?.let(state.projectNames::get) else null,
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
            BottomNav(
                preferences = state.navigation,
                tabs = if (menu != null) sideMenuTabs(state.navigation) else state.navigation.visible,
                selected = NavTab.Tasks,
                activeBg = sp?.container ?: Ink.NeutralContainer,
                activeFg = sp?.ink ?: Ink.Text,
                onSelect = onNav,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (menu != null) AddButton(
            sp?.main ?: Ink.Accent, if (sp != null) Color.White else Ink.OnAccent, menu.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 16.dp),
        )
        else if (state.sharedNavigation) SpaceNavigationRail(state.spaces, scope, ::pickScope, Modifier.align(Alignment.CenterEnd))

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
