package com.gabriele.pallino.ui.search

import com.gabriele.pallino.logic.search.SearchType
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import com.gabriele.pallino.data.*
import com.gabriele.pallino.logic.search.ObserveSearchData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private class Repository {
        val tasks = FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Read thesis", day = inDays(2)), Task(tid(2), PERSONAL, "Call Luca", who = ME)))
        val notes = FakeNoteRepository(listOf(
            Note(NoteId("a"), UNIVERSITY, "Thesis", "Chapter one"),
            Note(NoteId("b"), UNIVERSITY, "Thesis template", "Chapter one", type = NoteType.Template),
            Note(NoteId("c"), UNIVERSITY, "Archived thesis", "Chapter two", archived = true),
        ))
        val spaces = FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY), Space("Personal", id = PERSONAL)))
        val settings = FakeSettingsRepository()
        val today = FakeTodayRepository()
        val recent get() = settings.search.value.recentSearches
    }

    private fun TestScope.model(repository: Repository, saved: SavedStateHandle = SavedStateHandle()): SearchViewModel {
        val data = ObserveSearchData(repository.tasks, repository.notes, repository.spaces, repository.settings, repository.today)
        val model = SearchViewModel(data, repository.settings, saved, StandardTestDispatcher(testScheduler)).also { models.put("search", it) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun theStateStartsLoadingAndSurvivesTheProcessGoingAway() = runTest {
        val repository = Repository()
        val saved = SavedStateHandle()
        val model = model(repository, saved)
        assertFalse(model.uiState.value.isLoading)
        model.onAction(SearchAction.QueryChanged("thesis"))
        model.onAction(SearchAction.SpaceSelected(UNIVERSITY))
        runCurrent()
        models.clear()
        // a new ViewModel on the same saved state: what the process kept
        val again = SearchViewModel(ObserveSearchData(repository.tasks, repository.notes, repository.spaces, repository.settings, repository.today), repository.settings, saved, StandardTestDispatcher(testScheduler))
        assertTrue(again.uiState.value.isLoading)
        assertEquals("thesis", again.uiState.value.query)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { again.uiState.collect {} }
        runCurrent()
        assertEquals(UNIVERSITY, again.uiState.value.spaceChoice)
        assertEquals(listOf(NoteId("a"), NoteId("c")), again.uiState.value.results.noteMatches.map { it.id })
    }

    @Test fun recordsOnlyThePausedQueryAndClearFlushesTheLatestText() = runTest {
        val repository = Repository()
        val model = model(repository)
        model.onAction(SearchAction.QueryChanged("th"))
        advanceTimeBy(600)
        model.onAction(SearchAction.QueryChanged("thesis"))
        advanceTimeBy(999)
        assertTrue(repository.recent.isEmpty())
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf("thesis"), repository.recent)
        model.onAction(SearchAction.QueryChanged("Luca"))
        model.onAction(SearchAction.Clear)
        runCurrent()
        assertEquals("", model.uiState.value.query)
        assertEquals(listOf("Luca", "thesis"), model.uiState.value.recentSearches)
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf("Luca", "thesis"), repository.recent)
    }

    @Test fun inferredScopesCanBeOverriddenAndTemplatesStayOutOfResults() = runTest {
        val model = model(Repository())
        model.onAction(SearchAction.QueryChanged("notes about thesis in University"))
        runCurrent()
        assertEquals(SearchType.Notes, model.uiState.value.results.type)
        assertEquals(UNIVERSITY, model.uiState.value.results.space)
        assertEquals(listOf(NoteId("a"), NoteId("c")), model.uiState.value.results.noteMatches.map { it.id })
        model.onAction(SearchAction.SpaceSelected(PERSONAL))
        model.onAction(SearchAction.TypeSelected(SearchType.Tasks))
        runCurrent()
        assertEquals("", model.uiState.value.query)
        assertEquals(PERSONAL, model.uiState.value.spaceChoice)
        assertEquals(listOf(tid(2)), model.uiState.value.results.taskMatches.map { it.id })
    }

    @Test fun historyFlushesOnLeavingAndStateSurvivesReturningWithNewRepositoryData() = runTest {
        val repository = Repository()
        val model = model(repository)
        model.onAction(SearchAction.TypeSelected(SearchType.Tasks))
        model.onAction(SearchAction.QueryChanged("Read"))
        model.onHidden()
        runCurrent()
        assertEquals(listOf("Read"), repository.recent)
        repository.tasks.tasks.value = listOf(Task(tid(3), UNIVERSITY, "Read more"))
        runCurrent()
        assertEquals("Read", model.uiState.value.query)
        assertEquals(SearchType.Tasks, model.uiState.value.typeChoice)
        assertEquals(listOf(tid(3)), model.uiState.value.results.taskMatches.map { it.id })
        model.onAction(SearchAction.Clear)
        model.onAction(SearchAction.RecentSelected("Read"))
        runCurrent()
        assertEquals("Read", model.uiState.value.query)
        assertEquals(listOf("Read"), model.uiState.value.recentSearches)
    }

    @Test fun naturalLanguageDueAndAssigneeRulesStillWork() = runTest {
        val model = model(Repository())
        model.onAction(SearchAction.QueryChanged("What's due this week?"))
        runCurrent()
        assertEquals(listOf(tid(1)), model.uiState.value.results.taskMatches.map { it.id })
        model.onAction(SearchAction.QueryChanged("my tasks"))
        runCurrent()
        assertEquals(listOf(tid(2)), model.uiState.value.results.taskMatches.map { it.id })
        assertTrue(model.uiState.value.results.noteMatches.isEmpty())
    }
}
