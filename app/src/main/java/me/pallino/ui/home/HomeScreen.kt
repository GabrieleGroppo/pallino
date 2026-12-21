package me.pallino.ui.home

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import me.pallino.logic.dateLabel
import me.pallino.ui.AppIcons
import me.pallino.ui.BottomNav
import me.pallino.ui.LocalClock
import me.pallino.ui.LocalToday
import me.pallino.ui.NavBarHeight
import me.pallino.ui.NavTab
import me.pallino.ui.PallinoLogo
import me.pallino.ui.menu.PallinoInfoSheet
import me.pallino.ui.notes.NoteRow
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.spaces.SpaceIcon
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.theme.container
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.AddButton
import me.pallino.ui.workspace.FolderCard
import me.pallino.ui.workspace.FolderItem
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.workspace.WorkspaceTitle
import me.pallino.logic.noteDateLabel

/** Home ([HomeViewModel]); the lifecycle boundary. */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel, workspace: Workspace, onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit, onOpenNote: (NoteId) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(state, viewModel::onAction, workspace, onNav, onOpenTask, onOpenNote)
}

/**
 * Home, ~ in the path: the folders of Tasks, Notes and Spaces, what is on today and the notes written last, as the web's
 * desktop has it. Pallino's logo, beside the title, says what it keeps.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
    workspace: Workspace,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit,
    onOpenNote: (NoteId) -> Unit,
) {
    var about by rememberSaveable { mutableStateOf(false) }
    if (about) PallinoInfoSheet(workspace.folders.counts) { about = false }
    val folders = workspace.folders
    val spacesById = state.spaces.associateBy { it.id }
    Box(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        Column(Modifier.fillMaxSize()) {
            PathBar(workspace, emptyList())
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 96.dp)) {
                item(key = "title") {
                    WorkspaceTitle("Home", if (state.isLoading) "" else dateLabel(state.today)) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClickLabel = "About Pallino") { about = true },
                            contentAlignment = Alignment.Center,
                        ) { PallinoLogo(size = 36.dp) }
                    }
                }
                item(key = "folders") {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val tasks = folders.all.tasks
                        val notes = folders.all.notes
                        val spaces = folders.spaces.size
                        listOf(
                            FolderItem("tasks", "Tasks", "$tasks open ${if (tasks == 1) "task" else "tasks"}", WorkspaceInk.TasksFolder, AppIcons.ListCheck, PathTarget.Overview(WorkspaceSection.Tasks)),
                            FolderItem("notes", "Notes", "$notes ${if (notes == 1) "note" else "notes"}", WorkspaceInk.NotesFolder, AppIcons.NoteDoc, PathTarget.Overview(WorkspaceSection.Notes)),
                            FolderItem("spaces", "Spaces", "$spaces ${if (spaces == 1) "space" else "spaces"}", WorkspaceInk.SpacesFolder, AppIcons.Layers, PathTarget.Spaces),
                        ).forEach { f -> FolderCard(f, { workspace.onGo(f.target) }, Modifier.fillMaxWidth()) }
                    }
                }
                item(key = "today") {
                    SectionHead("Today", if (state.isLoading) "" else "${state.todayCount} open", "Open Tasks") {
                        workspace.onGo(PathTarget.Overview(WorkspaceSection.Tasks))
                    }
                }
                if (!state.isLoading && state.todayTasks.isEmpty()) item(key = "nothing") {
                    Text(
                        "Nothing due today.", color = Ink.Muted, fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                items(state.todayTasks, key = { "t" + it.id.value }) { t ->
                    spacesById[t.space]?.let { space ->
                        HomeTaskRow(
                            t, space, t.projectId?.let(state.projectNames::get),
                            onOpen = { onOpenTask(t.id) },
                        ) { onAction(HomeAction.Toggled(t.id)) }
                    }
                }
                item(key = "recent") {
                    SectionHead("Recent notes", "", "Open Notes") { workspace.onGo(PathTarget.Overview(WorkspaceSection.Notes)) }
                }
                if (!state.isLoading && state.recent.isEmpty()) item(key = "no notes") {
                    Text(
                        "No notes yet. Write one from Add.", color = Ink.Muted, fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                items(state.recent, key = { "n" + it.id.value }) { n ->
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
            Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
            BottomNav(
                preferences = state.navigation, selected = null, activeBg = Ink.NeutralContainer, activeFg = Ink.Text,
                onSelect = onNav, modifier = Modifier.fillMaxWidth(), onSearch = workspace.onSearch,
            )
        }
        AddButton(
            workspace.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 17.dp),
        )
    }
}

/** A part of Home: its [title], how many ([count]), and on the right the way to all of it ([open]). */
@Composable
private fun SectionHead(title: String, count: String, open: String, onOpen: () -> Unit) {
    Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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

/** One of today's tasks: its circle to complete it, its title, where it is and its time. */
@Composable
private fun HomeTaskRow(t: Task, space: Space, project: String?, onOpen: () -> Unit, onToggle: () -> Unit) {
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
            if (t.time.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(AppIcons.Clock, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                Text(t.time, color = Ink.Muted, fontSize = 13.sp)
            }
        }
        Box(Modifier.padding(start = 60.dp, end = 8.dp).fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
    }
}
