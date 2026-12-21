package me.pallino.ui.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.TasksPreferences
import me.pallino.data.spaces.FoldedSpacesRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.logic.NO_PROJECT
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Timeline counts tasks like Tasks and Focus, but picking there also switches off its eye. */
enum class MenuSection { Tasks, Notes, Timeline }

/** How many open tasks and how many notes (not archived, not templates) an entry of the side menu holds. */
data class MenuCount(val tasks: Int = 0, val notes: Int = 0) {
    fun of(section: MenuSection) = if (section == MenuSection.Notes) notes else tasks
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
    /** The spaces folded away, with their Inbox and projects: as the menu was left, the app closed since or not. */
    val folded: Set<SpaceId> = emptySet(),
) {
    fun project(section: MenuSection) = if (section == MenuSection.Notes) noteProject else taskProject
}

sealed interface SideMenuAction {
    /** A space (null: all of them) and, in it, a project: an id, [NO_PROJECT] for its Inbox, or null for all of it. */
    data class Picked(val space: SpaceId?, val project: String? = null, val fromTimeline: Boolean = false) : SideMenuAction
    /** A space folded away ([folded]) with its arrow, or opened again. */
    data class Folded(val space: SpaceId, val folded: Boolean) : SideMenuAction
    /** A space dragged from place [from] to [to] on the page of the spaces: the order of the folders, of the dots on Add, of Profile. */
    data class Moved(val from: Int, val to: Int) : SideMenuAction
}

/**
 * The folders: every space with its Inbox and projects, how much each holds, and which one the overviews show.
 * Opening one shows it in Tasks, Notes, Focus and Timeline at once ([SettingsRepository.showInOverviews]). (Once a side
 * menu, hence the names.)
 */
class SideMenuViewModel(
    tasks: TaskRepository,
    notes: NoteRepository,
    private val spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    compute: CoroutineDispatcher,
    /** Where the spaces folded away are kept; none, and they open again with the app. */
    private val folds: FoldedSpacesRepository? = null,
) : ViewModel() {
    private val content = combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::Content)

    /** The spaces folded away; as they were left once read, unless one is folded or opened before. */
    private val folded = MutableStateFlow<Set<SpaceId>>(emptySet())
    private var foldedTouched = false

    init {
        if (folds != null) viewModelScope.launch {
            val kept = folds.read()
            if (!foldedTouched) folded.value = kept
        }
    }

    val uiState: StateFlow<SideMenuUiState> = combine(
        content, settings.observeTasksPreferences(), settings.observeNotesPreferences(), settings.observeSettings(), folded,
    ) { c, taskPrefs, notePrefs, s, f -> state(c, taskPrefs, notePrefs.filters.project, s).copy(folded = f) }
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
            is SideMenuAction.Picked -> viewModelScope.launch { settings.showInOverviews(action.space, action.project, action.fromTimeline) }
            is SideMenuAction.Moved -> if (action.from != action.to) viewModelScope.launch { spaces.move(action.from, action.to) }
            is SideMenuAction.Folded -> {
                foldedTouched = true
                // the spaces gone since aren't kept
                val known = uiState.value.spaces.map { it.space.id }.toSet()
                val next = (if (action.folded) folded.value + action.space else folded.value - action.space)
                    .filterTo(mutableSetOf()) { known.isEmpty() || it in known }
                folded.value = next
                folds?.let { viewModelScope.launch { it.write(next) } }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                SideMenuViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, Dispatchers.Default,
                    container.foldedSpaces,
                )
            }
        }
    }
}
