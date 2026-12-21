package me.pallino.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.pallino.AppContainer
import me.pallino.data.NavigationPreferences
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.HomeSection
import me.pallino.data.settings.HomeShortcut
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.showing
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.DayFilter
import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import me.pallino.logic.firstDay
import me.pallino.logic.notes.lastWrittenFirst
import me.pallino.logic.timeOf
import me.pallino.ui.common.moved
import me.pallino.ui.notes.NoteCardUi
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.tasks.TaskCommands
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.WorkspaceSection
import java.time.LocalDate

/** How many tasks or notes each part of Home shows; the rest are a tap on its title away, in Tasks and Notes. */
const val HOME_SHOWN = 3

/** Some tasks of a part of Home, and how many there are in all. */
data class HomeTasks(val tasks: List<Task> = emptyList(), val count: Int = 0)

data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    /** What the user wants to see here, from the top. */
    val sections: List<HomeSection> = emptyList(),
    /** The notes and folders the user keeps here, the ones that are there now. */
    val shortcuts: List<ShortcutUi> = emptyList(),
    /** What a shortcut can be to, those kept among them. */
    val choices: List<ShortcutUi> = emptyList(),
    /** The open tasks whose day or deadline has gone, the longest overdue first. */
    val overdue: HomeTasks = HomeTasks(),
    /** Today's open tasks (their day or their deadline), by time. */
    val due: HomeTasks = HomeTasks(),
    /** The open tasks of the next six days, by day and time. */
    val next: HomeTasks = HomeTasks(),
    /** The notes written last, newest first. */
    val recent: List<NoteCardUi> = emptyList(),
    /** The notes with items still to tick, the ones written last first. */
    val unfinished: List<NoteCardUi> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

sealed interface HomeAction {
    /** A task ticked: it leaves the list, and the toast has Undo. */
    data class Toggled(val id: TaskId) : HomeAction
    /** A part of Home wanted there, or not. */
    data class SectionShown(val section: HomeSection, val shown: Boolean) : HomeAction
    /** One of the parts shown put in another place among them. */
    data class SectionMoved(val from: Int, val to: Int) : HomeAction
    /** All of a part of Home asked for: Tasks or Notes, opened next, filter as it does. */
    data class AllAsked(val section: HomeSection) : HomeAction
    /** The folder of a shortcut, opened next, has all that is in it: the filters left on in Tasks or Notes go. */
    data class FolderAsked(val folder: PathTarget.Overview) : HomeAction
    /** A note or a folder kept among the shortcuts, or taken off. */
    data class ShortcutKept(val shortcut: HomeShortcut, val kept: Boolean) : HomeAction
    /** One of the shortcuts shown put in another place among them. */
    data class ShortcutMoved(val from: Int, val to: Int) : HomeAction
}

/** Home (~): what the user wants to see of the tasks and the notes, of every space. */
class HomeViewModel(
    private val tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val commands: TaskCommands,
    compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private data class Lists(val tasks: List<Task>, val notes: List<NoteHeader>, val spaces: List<Space>, val projects: List<Project>)

    private val lists = combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::Lists)

    val uiState: StateFlow<HomeUiState> = combine(lists, today.observeToday(), settings.observeSettings(), ::state)
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun state(l: Lists, day: LocalDate, settings: AppSettings): HomeUiState {
        val known = l.spaces.map { it.id }.toSet()
        val open = l.tasks.filter { !it.done && it.space in known }
        // the ones with a time first, by it; then by priority
        val inTheDay = compareBy<Task>({ timeOf(it.time) == null }, { timeOf(it.time) }, { it.prio })
        // a task is there once: with today's when it is due today, though its day has gone
        val due = open.filter { DayFilter.Today.matches(it, day) }.sortedWith(inTheDay)
        val overdue = (open - due.toSet()).filter { DayFilter.Overdue.matches(it, day) }
            .sortedWith(compareBy({ it.firstDay() }, { it.prio }))
        val next = (open - due.toSet() - overdue.toSet()).filter { DayFilter.Week.matches(it, day) }
            .sortedWith(compareBy<Task> { it.firstDay() }.then(inTheDay))
        val written = l.notes.filter { !it.archived && !it.isTemplate && it.space in known }.lastWrittenFirst()
        val choices = shortcutChoices(l.spaces, l.projects, l.notes)
        val byShortcut = choices.associateBy { it.shortcut }
        return HomeUiState(
            isLoading = false, today = day, sections = settings.homeSections,
            shortcuts = settings.homeShortcuts.mapNotNull(byShortcut::get), choices = choices,
            overdue = HomeTasks(overdue.take(HOME_SHOWN), overdue.size),
            due = HomeTasks(due.take(HOME_SHOWN), due.size),
            next = HomeTasks(next.take(HOME_SHOWN), next.size),
            recent = written.take(HOME_SHOWN).map(::noteCardUi),
            unfinished = written.filter { it.todoTotal > it.todoDone }.take(HOME_SHOWN).map(::noteCardUi),
            spaces = l.spaces, projectNames = l.projects.associate { it.id to it.name }, projectIcons = l.projects.associate { it.id to it.icon },
            navigation = settings.navigation,
        )
    }

    fun onAction(action: HomeAction) {
        val s = uiState.value
        when (action) {
            is HomeAction.Toggled -> viewModelScope.launch {
                val t = tasks.getTask(action.id) ?: return@launch
                commands.tick(t, tasks.getTasks(), listOf(t.id), hideDone = true, today = s.today) { tasks.toggle(t.id) }
            }
            is HomeAction.SectionShown -> change {
                it.copy(homeSections = if (action.shown) it.homeSections.showing(action.section) else it.homeSections - action.section)
            }
            is HomeAction.SectionMoved -> change { it.copy(homeSections = it.homeSections.moved(action.from, action.to)) }
            is HomeAction.AllAsked -> viewModelScope.launch {
                when (action.section) {
                    HomeSection.Overdue -> settings.setTaskFilters(TaskFilters(day = DayFilter.Overdue))
                    HomeSection.Today -> settings.setTaskFilters(TaskFilters(day = DayFilter.Today))
                    HomeSection.Next -> settings.setTaskFilters(TaskFilters(day = DayFilter.Week))
                    HomeSection.Recent -> settings.setNoteFilters(NoteFilters())
                    HomeSection.Unfinished -> settings.setNoteFilters(NoteFilters(content = NoteContent.Open))
                    HomeSection.Pallino, HomeSection.Shortcuts, HomeSection.Focus -> {}
                }
            }
            is HomeAction.FolderAsked -> viewModelScope.launch {
                // the project with them: whichever of this and the folder is chosen first, it is the one shown
                val project = action.folder.project
                if (action.folder.section == WorkspaceSection.Notes) settings.setNoteFilters(NoteFilters(project = project))
                else settings.setTaskFilters(TaskFilters(project = project))
            }
            is HomeAction.ShortcutKept -> change { it.withShortcut(action.shortcut, action.kept) }
            is HomeAction.ShortcutMoved -> {
                val shown = s.shortcuts.map { it.shortcut }.moved(action.from, action.to)
                // the ones to what isn't there now, in the trash perhaps, stay too, after them
                change { now -> now.copy(homeShortcuts = shown.filter { it in now.homeShortcuts } + (now.homeShortcuts - shown.toSet())) }
            }
        }
    }

    private fun change(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settings.updateSettings(change) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                HomeViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
                    TaskCommands(container.tasks, container.messages, container.clock, container.celebrations),
                )
            }
        }
    }
}
