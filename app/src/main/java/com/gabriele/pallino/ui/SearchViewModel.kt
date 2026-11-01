package com.gabriele.pallino.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gabriele.pallino.data.AppRepositories
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.SearchData
import com.gabriele.pallino.data.SearchRepository
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.SearchResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SearchUiState(
    val query: String = "",
    val typeChoice: String = "all",
    val spaceChoice: SpaceId? = null,
    val spaces: List<Space> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    val results: SearchResult = SearchResult("", "all", null, emptyList(), emptyList(), emptyList()),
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

/** Retained for the activity, so opening a result and returning preserves the query and scope. */
class SearchViewModel(
    private val repository: SearchRepository,
) : ViewModel() {
    private data class Input(val query: String = "", val type: String = "all", val space: SpaceId? = null)
    private val input = MutableStateFlow(Input())
    private var pendingHistory: Job? = null

    private fun state(value: Input, data: SearchData, today: LocalDate = LocalDate.now()) = SearchUiState(
        value.query, value.type, value.space, data.spaces, data.preferences.recentSearches,
        data.preferences.navigation,
        SearchResult(value.query, value.type, value.space, data.tasks, data.notes, data.spaces, today),
        today,
    )

    val uiState: StateFlow<SearchUiState> = combine(
        input, repository.changes, ::state,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state(input.value, repository.current()))

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChanged -> changeQuery(action.query)
            is SearchAction.TypeSelected -> input.value = input.value.copy(type = action.type)
            is SearchAction.SpaceSelected -> {
                val value = input.value
                val interpreted = SearchResult(value.query, value.type, value.space, emptyList(), emptyList(), repository.current().spaces)
                input.value = value.copy(space = action.space)
                if (interpreted.spaceFromQuery != null) { recordQuery(); changeQuery("") }
            }
            is SearchAction.RecentSelected -> { repository.recordSearch(action.query); changeQuery(action.query) }
            SearchAction.Clear -> { recordQuery(); changeQuery("") }
            SearchAction.Submit -> recordQuery()
        }
    }

    private fun changeQuery(query: String) {
        if (query == input.value.query) return
        input.value = input.value.copy(query = query)
        pendingHistory?.cancel()
        if (query.isNotBlank()) pendingHistory = viewModelScope.launch {
            delay(1_000)
            repository.recordSearch(query)
        }
    }

    private fun recordQuery() {
        pendingHistory?.cancel()
        repository.recordSearch(input.value.query)
    }

    fun onHidden() = recordQuery()

    companion object {
        fun factory(repositories: AppRepositories): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(SearchViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return SearchViewModel(repositories.search) as T
            }
        }
    }
}
