package com.gabriele.pallino.ui.search

import com.gabriele.pallino.logic.search.SearchType
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.logic.search.ObserveSearchData
import com.gabriele.pallino.logic.search.SearchResults
import com.gabriele.pallino.logic.search.search
import com.gabriele.pallino.ui.notes.NoteCardUi
import com.gabriele.pallino.ui.notes.noteCardUi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SearchUiState(
    /** Until the data has come: the field works, results come after. */
    val isLoading: Boolean = true,
    val query: String = "",
    val typeChoice: SearchType = SearchType.All,
    val spaceChoice: SpaceId? = null,
    val spaces: List<Space> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    val results: SearchResults = SearchResults(),
    /** The cards of [SearchResults.noteMatches], in their order. */
    val noteCards: List<NoteCardUi> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

sealed interface SearchAction {
    data class QueryChanged(val query: String) : SearchAction
    data class TypeSelected(val type: SearchType) : SearchAction
    data class SpaceSelected(val space: SpaceId?) : SearchAction
    data class RecentSelected(val query: String) : SearchAction
    data object Clear : SearchAction
    data object Submit : SearchAction
}

/**
 * Search, kept for the activity, so opening a result and returning preserves the query and scope; they survive the
 * process going away too ([SavedStateHandle]). A query is remembered among the recent searches once the user pauses
 * on it, submits, clears or leaves. The results are worked out on [compute]; a note's card only when the note changes.
 */
class SearchViewModel(
    observeData: ObserveSearchData,
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
    compute: CoroutineDispatcher,
) : ViewModel() {
    /** The cards made so far, with the note each was made from; only used where [uiState] is worked out. */
    private val cards = HashMap<NoteId, Pair<Note, NoteCardUi>>()

    private fun card(n: Note): NoteCardUi =
        cards[n.id]?.takeIf { it.first == n }?.second ?: noteCardUi(n).also { cards[n.id] = n to it }

    private val query = saved.getStateFlow(QUERY, "")
    // kept by its name, so the choice survives the process going away
    private val type = saved.getStateFlow(TYPE, SearchType.All.name).map { name -> SearchType.entries.firstOrNull { it.name == name } ?: SearchType.All }
    private val space = saved.getStateFlow<String?>(SPACE, null)
    private var pendingHistory: Job? = null

    /** The results, worked out off the main thread; they come a moment after what is typed. */
    private val results = combine(query, type, space, observeData()) { q, t, s, data ->
        val spaceId = s?.let(::SpaceId)?.takeIf { id -> data.spaces.any { it.id == id } }
        val results = search(q, t, spaceId, data.tasks, data.notes, data.spaces, data.today)
        val ids = data.notes.mapTo(HashSet()) { it.id }
        cards.keys.retainAll(ids)
        SearchUiState(
            isLoading = false, query = q, typeChoice = t, spaceChoice = spaceId, spaces = data.spaces,
            recentSearches = data.preferences.recentSearches, navigation = data.preferences.navigation,
            results = results, noteCards = results.noteMatches.map(::card), today = data.today,
        )
    }.flowOn(compute)

    /** The query as it is typed, at once: the field never gets back an older one while the results are worked out. */
    val uiState: StateFlow<SearchUiState> = combine(query, results) { q, r -> r.copy(query = q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(query = query.value))

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChanged -> changeQuery(action.query)
            is SearchAction.TypeSelected -> saved[TYPE] = action.type.name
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
            initializer { SearchViewModel(container.observeSearchData, container.settings, createSavedStateHandle(), Dispatchers.Default) }
        }
    }
}
