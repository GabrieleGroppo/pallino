package com.gabriele.pallino.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.NoteVersion
import com.gabriele.pallino.data.notes.NoteVersionRepository
import com.gabriele.pallino.data.notes.VersionsResult
import com.gabriele.pallino.ui.common.Messages
import com.gabriele.pallino.ui.common.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The versions of a note's text on Pallino Cloud: the list, then one of them, [open], with its text. */
data class NoteHistoryUiState(
    val loading: Boolean = true,
    val versions: List<NoteVersion> = emptyList(),
    val open: NoteVersion? = null,
    val problem: String? = null,
    /** Restored: the dialog can go. */
    val restored: Boolean = false,
)

sealed interface NoteHistoryAction {
    data class Open(val id: String) : NoteHistoryAction
    data object Back : NoteHistoryAction
    data class Restore(val id: String) : NoteHistoryAction
}

class NoteHistoryViewModel(
    private val note: NoteId,
    private val versions: NoteVersionRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val state = MutableStateFlow(NoteHistoryUiState())
    val uiState: StateFlow<NoteHistoryUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val r = versions.versions(note)
            state.update { it.copy(loading = false, versions = (r as? VersionsResult.Done)?.value.orEmpty(), problem = problemOf(r)) }
        }
    }

    fun onAction(action: NoteHistoryAction) {
        when (action) {
            is NoteHistoryAction.Open -> viewModelScope.launch {
                state.update { it.copy(loading = true, problem = null) }
                val r = versions.version(note, action.id)
                state.update { it.copy(loading = false, open = (r as? VersionsResult.Done)?.value, problem = problemOf(r)) }
            }
            NoteHistoryAction.Back -> state.update { it.copy(open = null, problem = null) }
            // finishes even if the dialog is closed meanwhile
            is NoteHistoryAction.Restore -> appScope.launch {
                state.update { it.copy(loading = true, problem = null) }
                val r = versions.restore(note, action.id)
                val problem = problemOf(r)
                if (problem == null) messages.show("Text restored: the one it replaced is in the history")
                state.update { it.copy(loading = false, problem = problem, restored = problem == null) }
            }
        }
    }

    private fun problemOf(r: VersionsResult<*>): String? = when (r) {
        is VersionsResult.Done -> null
        VersionsResult.NotOnAccount -> "The note hasn't reached your Pallino Cloud account yet: its history starts there"
        is VersionsResult.Failed -> r.error.text()
    }

    companion object {
        fun factory(container: AppContainer, note: NoteId) = viewModelFactory {
            initializer { NoteHistoryViewModel(note, checkNotNull(container.noteVersions), container.messages, container.appScope) }
        }
    }
}
