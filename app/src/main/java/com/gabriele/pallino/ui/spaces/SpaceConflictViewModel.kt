package com.gabriele.pallino.ui.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.spaces.SpaceConflictRepository
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import com.gabriele.pallino.logic.spaces.ProjectMove
import com.gabriele.pallino.logic.spaces.projectMoves
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The next two spaces with one name for the user to decide about, or null, and what a merge would do to the projects. */
data class SpaceConflictUiState(val conflict: SpaceNameConflict? = null, val moves: List<ProjectMove> = emptyList())

sealed interface SpaceConflictAction {
    data class KeepBoth(val conflict: SpaceNameConflict) : SpaceConflictAction
    data class Merge(val conflict: SpaceNameConflict) : SpaceConflictAction
}

/** Asks, one at a time, what to do with the spaces the sync found with one name. */
class SpaceConflictViewModel(
    private val conflicts: SpaceConflictRepository,
    projects: ProjectRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
) : ViewModel() {
    val uiState: StateFlow<SpaceConflictUiState> = combine(conflicts.observeConflicts(), projects.observeProjects()) { all, list ->
        val next = all.firstOrNull()
        SpaceConflictUiState(next, next?.let { projectMoves(list, it.renamed, it.kept) }.orEmpty())
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpaceConflictUiState())

    fun onAction(action: SpaceConflictAction) {
        appScope.launch {
            when (action) {
                is SpaceConflictAction.KeepBoth -> conflicts.keepBoth(action.conflict)
                is SpaceConflictAction.Merge -> messages.show(
                    if (conflicts.merge(action.conflict)) "Merged into “${action.conflict.keptName}”" else "Those spaces couldn't be merged",
                )
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { SpaceConflictViewModel(container.spaceConflicts, container.projects, container.messages, container.appScope) }
        }
    }
}
