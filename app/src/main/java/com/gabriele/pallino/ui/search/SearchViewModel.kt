package com.gabriele.pallino.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.logic.search.ObserveSearchData
import com.gabriele.pallino.logic.search.SearchResults
import com.gabriele.pallino.logic.search.search
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SearchUiState(
    /** Until the data has come: the field works, results come after. */
    val isLoading: Boolean = true,
    val query: String = "",
    val typeChoice: String = "all",
    val spaceChoice: SpaceId? = null,
    val spaces: List<Space> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    val results: SearchResults = SearchResults(),
    val today: LocalDate = LocalDate.now(),
)

sealed interface SearchAction {
    data class QueryChanged(val query: String) : SearchAction
    data class TypeSelected(val type: String) : SearchAction
    data class SpaceSelected(val space: SpaceId?) : SearchAction
    data class RecentSelected(val query: String) : SearchAction
    data object Clear : SearchAction
    data object Submit : SearchAction
}

/**
 * Search, kept for the activity, so opening a result and returning preserves the query and scope; they survive the
 * process going away too ([SavedStateHandle]). A query is remembered among the recent searches once the user pauses
 * on it, submits, clears or leaves.
 */
class SearchViewModel(
    observeData: ObserveSearchData,
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val query = saved.getStateFlow(QUERY, "")
    private val type = saved.getStateFlow(TYPE, "all")
    private val space = saved.getStateFlow<String?>(SPACE, null)
    private var pendingHistory: Job? = null

    val uiState: StateFlow<SearchUiState> = combine(query, type, space, observeData()) { q, t, s, data ->
        val spaceId = s?.let(::SpaceId)?.takeIf { id -> data.spaces.any { it.id == id } }
        SearchUiState(
            isLoading = false, query = q, typeChoice = t, spaceChoice = spaceId, spaces = data.spaces,
            recentSearches = data.preferences.recentSearches, navigation = data.preferences.navigation,
            results = search(q, t, spaceId, data.tasks, data.notes, data.spaces, data.today), today = data.today,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(query = query.value, typeChoice = type.value))

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChanged -> changeQuery(action.query)
            is SearchAction.TypeSelected -> saved[TYPE] = action.type
            is SearchAction.SpaceSelected -> {
                // a space named in the query gives way to the one picked, and the query is done with
                val named = uiState.value.results.spaceFromQuery
                saved[SPACE] = action.space?.value
                if (named != null) { recordQuery(); changeQuery("") }
            }
            is SearchAction.RecentSelected -> { record(action.query); changeQuery(action.query) }
            SearchAction.Clear -> { recordQuery(); changeQuery("") }
            SearchAction.Submit -> recordQuery()
        }
    }

    private fun changeQuery(text: String) {
        if (text == query.value) return
        saved[QUERY] = text
        pendingHistory?.cancel()
        if (text.isNotBlank()) pendingHistory = viewModelScope.launch {
            delay(1_000)
            settings.recordSearch(text)
        }
    }

    private fun record(text: String) {
        viewModelScope.launch { settings.recordSearch(text) }
    }

    private fun recordQuery() {
        pendingHistory?.cancel()
        record(query.value)
    }

    /** The screen was left: what was typed counts as searched. */
    fun onHidden() = recordQuery()

    companion object {
        private const val QUERY = "query"
        private const val TYPE = "type"
        private const val SPACE = "space"

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { SearchViewModel(container.observeSearchData, container.settings, createSavedStateHandle()) }
        }
    }
}
