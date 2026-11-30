package com.gabriele.pallino.ui.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.TasksPreferences
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.NO_PROJECT
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the side menu counts beside each entry: the open tasks (on Tasks and Focus), or the notes (on Notes). */
enum class MenuSection { Tasks, Notes }

/** How many open tasks and how many notes (not archived, not templates) an entry of the side menu holds. */
data class MenuCount(val tasks: Int = 0, val notes: Int = 0) {
    fun of(section: MenuSection) = if (section == MenuSection.Tasks) tasks else notes
}

/** A project of a space, as the side menu lists it. */
data class MenuProject(val project: Project, val count: MenuCount)

/** How much is kept on this device, in the sheet behind the logo at the top of the menu ([PallinoInfoSheet]). */
data class DataCounts(
    val openTasks: Int = 0, val doneTasks: Int = 0, val notes: Int = 0, val archived: Int = 0, val templates: Int = 0,
    val spaces: Int = 0, val projects: Int = 0,
)

/** A space, its Inbox (what is in none of its projects) and its projects, as the side menu lists them. */
data class MenuSpace(val space: Space, val count: MenuCount, val inbox: MenuCount, val projects: List<MenuProject>)

data class SideMenuUiState(
    val isLoading: Boolean = true,
    /** Every space together: All spaces. */
    val all: MenuCount = MenuCount(),
    val spaces: List<MenuSpace> = emptyList(),
    /** The space every overview shows, or null for all of them. */
    val space: SpaceId? = null,
    /** The project chosen in [space] for Tasks: an id, [NO_PROJECT] for its Inbox, or null for all of it. */
    val taskProject: String? = null,
    /** The same for Notes (the filters of Notes can choose another one). */
    val noteProject: String? = null,
    /** Who the user is, at the bottom of the menu. */
    val name: String = "",
    val initials: String = "",
    /** Everything, for the sheet behind the logo. */
    val counts: DataCounts = DataCounts(),
) {
    fun project(section: MenuSection) = if (section == MenuSection.Tasks) taskProject else noteProject
}

sealed interface SideMenuAction {
    /** A space (null: all of them) and, in it, a project: an id, [NO_PROJECT] for its Inbox, or null for all of it. */
    data class Picked(val space: SpaceId?, val project: String? = null) : SideMenuAction
}

/**
 * The side menu: every space with its Inbox and projects, how much each holds, and which one the overviews show.
 * Picking one shows it in Tasks, Notes, Focus and Timeline at once ([SettingsRepository.showInOverviews]).
 */
class SideMenuViewModel(
    tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    compute: CoroutineDispatcher,
) : ViewModel() {
    private val content = combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::Content)

    val uiState: StateFlow<SideMenuUiState> = combine(
        content, settings.observeTasksPreferences(), settings.observeNotesPreferences(), settings.observeSettings(),
    ) { c, taskPrefs, notePrefs, s -> state(c, taskPrefs, notePrefs.filters.project, s) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SideMenuUiState())

    private data class Content(val tasks: List<Task>, val notes: List<NoteHeader>, val spaces: List<Space>, val projects: List<Project>)

    private fun state(c: Content, taskPrefs: TasksPreferences, noteProject: String?, s: AppSettings): SideMenuUiState {
        val open = c.tasks.filter { !it.done }
        val shown = c.notes.filter { !it.isTemplate && !it.archived }
        // how many are in each space, and in each project (null: in none)
        val tasksIn = open.groupingBy { it.space }.eachCount()
        val notesIn = shown.groupingBy { it.space }.eachCount()
        val tasksOf = open.groupingBy { it.space to it.projectId }.eachCount()
        val notesOf = shown.groupingBy { it.space to it.projectId }.eachCount()
        fun count(space: SpaceId, project: ProjectId?) = MenuCount(tasksOf[space to project] ?: 0, notesOf[space to project] ?: 0)
        val space = c.spaces.firstOrNull { it.id == taskPrefs.space }
        val here = c.projects.filter { it.space == space?.id }.map { it.id.value }.toSet() + NO_PROJECT
        return SideMenuUiState(
            isLoading = false,
            all = MenuCount(open.size, shown.size),
            spaces = c.spaces.map { sp ->
                MenuSpace(
                    sp, MenuCount(tasksIn[sp.id] ?: 0, notesIn[sp.id] ?: 0), count(sp.id, null),
                    c.projects.filter { it.space == sp.id }.map { MenuProject(it, count(sp.id, it.id)) },
                )
            },
            space = space?.id,
            // a project of another space, or one gone, is no choice here
            taskProject = taskPrefs.filters.project?.takeIf { space != null && it in here },
            noteProject = noteProject?.takeIf { space != null && it in here },
            name = listOf(s.firstName, s.lastName).filter { it.isNotBlank() }.joinToString(" "),
            initials = s.initials,
            counts = DataCounts(
                open.size, c.tasks.size - open.size, shown.size, c.notes.count { !it.isTemplate && it.archived },
                c.notes.count { it.isTemplate }, c.spaces.size, c.projects.size,
            ),
        )
    }

    fun onAction(action: SideMenuAction) {
        when (action) {
            is SideMenuAction.Picked -> viewModelScope.launch { settings.showInOverviews(action.space, action.project) }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                SideMenuViewModel(container.tasks, container.notes, container.spaces, container.projects, container.settings, Dispatchers.Default)
            }
        }
    }
}
