package me.pallino.ui.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A space with what it holds, as the page of the spaces lists it. */
data class SpaceSummary(val space: Space, val openTasks: Int = 0, val projects: Int = 0)

/** How much is kept on this device, in About. */
data class DataCounts(val openTasks: Int = 0, val doneTasks: Int = 0, val notes: Int = 0, val spaces: Int = 0, val projects: Int = 0)

data class SpacesUiState(val isLoading: Boolean = true, val spaces: List<SpaceSummary> = emptyList(), val counts: DataCounts = DataCounts())

sealed interface SpacesAction {
    /** A space dragged from place [from] to [to]: the order they have everywhere. */
    data class Moved(val from: Int, val to: Int) : SpacesAction
}

/** The spaces in their order, with what each holds, and how much there is of everything. */
class SpacesViewModel(
    tasks: TaskRepository,
    notes: NoteRepository,
    private val spaces: SpaceRepository,
    projects: ProjectRepository,
    compute: CoroutineDispatcher,
) : ViewModel() {
    val uiState: StateFlow<SpacesUiState> =
        combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::state)
            .flowOn(compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpacesUiState())

    private fun state(tasks: List<Task>, notes: List<NoteHeader>, spaces: List<Space>, projects: List<Project>): SpacesUiState {
        val open = tasks.filter { !it.done }
        val tasksIn = open.groupingBy { it.space }.eachCount()
        val projectsIn = projects.groupingBy { it.space }.eachCount()
        return SpacesUiState(
            isLoading = false,
            spaces = spaces.map { SpaceSummary(it, tasksIn[it.id] ?: 0, projectsIn[it.id] ?: 0) },
            counts = DataCounts(open.size, tasks.size - open.size, notes.size, spaces.size, projects.size),
        )
    }

    fun onAction(action: SpacesAction) {
        when (action) {
            is SpacesAction.Moved -> if (action.from != action.to) viewModelScope.launch { spaces.move(action.from, action.to) }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { SpacesViewModel(container.tasks, container.notes, container.spaces, container.projects, Dispatchers.Default) }
        }
    }
}
