package me.pallino.ui.home

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.pallino.data.NoteId
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.settings.HomeSection
import me.pallino.logic.dateLabel
import me.pallino.logic.firstDay
import me.pallino.ui.focus.FocusRow
import me.pallino.ui.focus.FocusUiState
import me.pallino.ui.focus.FocusViewModel
import me.pallino.ui.focus.PallinoCard
import me.pallino.ui.focus.spaceOf
import me.pallino.ui.AppIcons
import me.pallino.ui.BottomNav
import me.pallino.ui.LocalClock
import me.pallino.ui.LocalToday
import me.pallino.ui.NavBarHeight
import me.pallino.ui.NavTab
import me.pallino.ui.Pill
import me.pallino.ui.notes.NoteCardUi
import me.pallino.ui.notes.NoteRow
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.spaces.SpaceIcon
import me.pallino.ui.theme.DisplayFamily
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.theme.container
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.AddButton
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.ProfileButton
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.logic.noteDateLabel

/** Home ([HomeViewModel]); the lifecycle boundary. */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel, focusModel: FocusViewModel, workspace: Workspace, onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit, onOpenNote: (NoteId) -> Unit,
    /** The review of today, on Focus. */
    onReview: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Focus's ranking is worked out only when Home shows some of it
    val focus = if (HomeSection.Pallino in state.sections || HomeSection.Focus in state.sections) focusModel.uiState.collectAsStateWithLifecycle().value else null
    HomeScreen(state, viewModel::onAction, workspace, onNav, onOpenTask, onOpenNote, focus, onReview)
}

/**
 * Home, ~ in the path: the parts of it the user wants to see ([HomeSection]), some of [focus], what is overdue, today's tasks, the ones
 * coming up, the notes written last. The user's photo, beside the title, is Profile.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
    workspace: Workspace,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit,
    onOpenNote: (NoteId) -> Unit,
    /** Focus as it is on its own page; null when nothing of it is shown. */
    focus: FocusUiState? = null,
    onReview: () -> Unit = {},
) {
    val list = rememberLazyListState()
    val again = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) HomeSectionsSheet(state.sections, { section, shown -> onAction(HomeAction.SectionShown(section, shown)) }) { choosing = false }
    val spacesById = state.spaces.associateBy { it.id }
    val openTasks = { workspace.onGo(PathTarget.Overview(WorkspaceSection.Tasks)) }
    val openNotes = { workspace.onGo(PathTarget.Overview(WorkspaceSection.Notes)) }
    Box(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        Column(Modifier.fillMaxSize()) {
            PathBar(workspace, emptyList())
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 96.dp)) {
                item(key = "title") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Home", color = Ink.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold,
                                fontFamily = DisplayFamily, letterSpacing = (-0.8).sp, modifier = Modifier.semantics { heading() },
                            )
                            if (!state.isLoading) Text(dateLabel(state.today), color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        ProfileButton(workspace.folders.initials, workspace.onProfile)
                    }
                }
                if (state.isLoading) return@LazyColumn
                fun tasks(section: HomeSection, look: HomeLook, some: HomeTasks, count: String, dated: Boolean, none: String?) {
                    if (section !in state.sections || (some.count == 0 && none == null)) return
                    item(key = section.key) { SectionHead(section.label, look, count, "Open Tasks", openTasks) }
                    if (some.count == 0) item(key = section.key + " none") { Nothing(none.orEmpty()) }
                    items(some.tasks, key = { section.key + it.id.value }) { t ->
                        spacesById[t.space]?.let { space ->
                            HomeTaskRow(
                                t, space, t.projectId?.let(state.projectNames::get), late = section == HomeSection.Overdue,
                                date = if (dated) t.firstDay()?.let(::dateLabel) else null, onOpen = { onOpenTask(t.id) },
                            ) { onAction(HomeAction.Toggled(t.id)) }
                        }
                    }
                }
                fun notes(section: HomeSection, look: HomeLook, some: List<NoteCardUi>, none: String?) {
                    if (section !in state.sections || (some.isEmpty() && none == null)) return
                    item(key = section.key) { SectionHead(section.label, look, "", "Open Notes", openNotes) }
                    if (some.isEmpty()) item(key = section.key + " none") { Nothing(none.orEmpty()) }
                    items(some, key = { section.key + it.id.value }) { n ->
                        spacesById[n.space]?.let { space ->
                            val date = n.createdAt?.let { noteDateLabel(it.atZone(LocalClock.current.zone).toLocalDate(), LocalToday.current) }
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                NoteRow(
                                    n, space, showSpace = true, project = n.project?.let(state.projectNames::get),
                                    projectIcon = ProjectIcons.of(n.project?.let(state.projectIcons::get)), date = date,
                                ) { onOpenNote(n.id) }
                            }
                        }
                    }
                }
                if (focus != null && !focus.isLoading) {
                    if (HomeSection.Pallino in state.sections) item(key = HomeSection.Pallino.key) {
                        PallinoCard(focus.pallino, WorkspaceInk.header, forToday = focus.todayQueue.size, onReview = onReview, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp))
                    }
                    if (HomeSection.Focus in state.sections) {
                        item(key = HomeSection.Focus.key) {
                            SectionHead(HomeSection.Focus.label, HomeLook.Focus, "${focus.ranked.size} open", "Open Focus") {
                                workspace.onGo(PathTarget.Overview(WorkspaceSection.Focus))
                            }
                        }
                        if (focus.ranked.isEmpty()) item(key = "focus none") { Nothing("All done. Nothing needs you right now.") }
                        itemsIndexed(focus.ranked.take(HOME_TASKS), key = { _, r -> HomeSection.Focus.key + r.task.id.value }) { i, r ->
                            Box(Modifier.padding(horizontal = 12.dp)) {
                                FocusRow(
                                    i + 1, r.task, focus.spaceOf(r.task.space), focus.context.now,
                                    onOpen = { onOpenTask(r.task.id) },
                                ) { onAction(HomeAction.Toggled(r.task.id)) }
                            }
                        }
                    }
                }
                tasks(HomeSection.Overdue, HomeLook.Overdue, state.overdue, "${state.overdue.count}", dated = true, none = null)
                tasks(HomeSection.Today, HomeLook.Today, state.due, "${state.due.count} open", dated = false, none = "Nothing due today.")
                tasks(HomeSection.Next, HomeLook.Next, state.next, "${state.next.count}", dated = true, none = null)
                notes(HomeSection.Recent, HomeLook.Recent, state.recent, none = "No notes yet. Write one from Add.")
                notes(HomeSection.Unfinished, HomeLook.Unfinished, state.unfinished, none = null)
                item(key = "choose") {
                    Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                        Pill(onClick = { choosing = true }, background = Ink.Chip, height = 44.dp, startPad = 14.dp, endPad = 16.dp) {
                            Icon(AppIcons.Sliders, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                            Text("Choose what to show", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
            BottomNav(
                preferences = state.navigation, selected = NavTab.Home, activeBg = Ink.NeutralContainer, activeFg = Ink.Text,
                onSelect = onNav, modifier = Modifier.fillMaxWidth(),
                onAgain = { again.launch { list.animateScrollToItem(0) } },
            )
        }
        AddButton(
            workspace.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 17.dp),
        )
    }
}

/** The icon of each part of Home, in the colour of the place it comes from; what is late in red. */
private enum class HomeLook(val icon: ImageVector, private val colour: Color? = null) {
    Pallino(AppIcons.Sparkle, WorkspaceInk.HomeFolder),
    Focus(AppIcons.Focus, WorkspaceInk.FocusFolder),
    Overdue(AppIcons.Warning),
    Today(AppIcons.CalSmall, WorkspaceInk.TasksFolder),
    Next(AppIcons.CalFrame, WorkspaceInk.TimelineFolder),
    Recent(AppIcons.NoteDoc, WorkspaceInk.NotesFolder),
    Unfinished(AppIcons.Todo, WorkspaceInk.SpacesFolder);

    /** Read when it is drawn: red follows the theme. */
    val tint: Color get() = colour ?: Ink.Danger
}

private fun lookOf(section: HomeSection): HomeLook = when (section) {
    HomeSection.Pallino -> HomeLook.Pallino
    HomeSection.Focus -> HomeLook.Focus
    HomeSection.Overdue -> HomeLook.Overdue
    HomeSection.Today -> HomeLook.Today
    HomeSection.Next -> HomeLook.Next
    HomeSection.Recent -> HomeLook.Recent
    HomeSection.Unfinished -> HomeLook.Unfinished
}

@Composable
private fun Nothing(text: String) = Text(
    text, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
)

/** Which parts of Home are there, one switch each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSectionsSheet(shown: Set<HomeSection>, onChange: (HomeSection, Boolean) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text("Home shows", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
            HomeSection.entries.forEach { section ->
                val on = section in shown
                val look = lookOf(section)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .toggleable(on, role = Role.Switch) { onChange(section, it) }
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(look.icon, null, tint = look.tint, modifier = Modifier.size(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(section.label, color = Ink.Text, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                        Text(section.detail, color = Ink.Muted, fontSize = 13.sp)
                    }
                    Switch(checked = on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent))
                }
            }
        }
    }
}

/** A part of Home: its icon and [title], how many ([count]), and on the right the way to all of it ([open]). */
@Composable
private fun SectionHead(title: String, look: HomeLook, count: String, open: String, onOpen: () -> Unit) {
    Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(look.icon, null, tint = look.tint, modifier = Modifier.padding(end = 8.dp).size(20.dp))
            Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            if (count.isNotEmpty()) Text(count, color = Ink.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
            Box(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpen)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(open, color = Ink.Muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(16.dp))
            }
        }
        Box(Modifier.padding(top = 6.dp, end = 8.dp).fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
    }
}

/** A task: its circle to complete it, its title, where it is, its [date] when it isn't the day's ([late] in red) and its time. */
@Composable
private fun HomeTaskRow(t: Task, space: Space, project: String?, late: Boolean, date: String?, onOpen: () -> Unit, onToggle: () -> Unit) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "Open", onClick = onOpen)
                .heightIn(min = 60.dp)
                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Checkbox, onClick = onToggle)
                    .semantics { contentDescription = "Complete: " + t.title },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(22.dp).background(space.container, CircleShape).border(2.dp, space.main, CircleShape))
            }
            Column(Modifier.weight(1f)) {
                Text(t.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    SpaceIcon(space, on = false, WorkspaceInk.header, size = 12.dp, quiet = true)
                    Text(
                        space.name + (project?.let { " / $it" } ?: ""), color = Ink.Muted, fontSize = 12.5.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (date != null) Text(date, color = if (late) Ink.Danger else Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            else if (t.time.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(AppIcons.Clock, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                Text(t.time, color = Ink.Muted, fontSize = 13.sp)
            }
        }
        Box(Modifier.padding(start = 60.dp, end = 8.dp).fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
    }
}
