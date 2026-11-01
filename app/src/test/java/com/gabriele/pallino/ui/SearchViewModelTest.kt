package com.gabriele.pallino.ui

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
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

    private class Repository : SearchRepository {
        override val changes = MutableStateFlow(SearchData(
            tasks = listOf(Task(tid(1), UNIVERSITY, "Read thesis", day = inDays(2)), Task(tid(2), PERSONAL, "Call Luca", who = ME)),
            notes = listOf(
                Note(NoteId("a"), UNIVERSITY, "Thesis", "Chapter one"),
                Note(NoteId("b"), UNIVERSITY, "Thesis template", "Chapter one", type = NoteType.Template),
                Note(NoteId("c"), UNIVERSITY, "Archived thesis", "Chapter two", archived = true),
            ),
            spaces = listOf(Space("University", id = UNIVERSITY), Space("Personal", id = PERSONAL)), preferences = SearchPreferences(),
        ))
        override fun current() = changes.value
        override fun recordSearch(query: String) {
            val text = query.trim().takeIf { it.isNotEmpty() } ?: return
            val before = current().preferences
            val history = (listOf(text) + before.recentSearches.filterNot { it.equals(text, true) }).take(3)
            changes.value = current().copy(preferences = before.copy(recentSearches = history))
        }
    }

    private fun TestScope.model(repository: Repository): SearchViewModel {
        val model = SearchViewModel(repository).also { models.put("search", it) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun recordsOnlyThePausedQueryAndClearFlushesTheLatestText() = runTest {
        val repository = Repository()
        val model = model(repository)
        model.onAction(SearchAction.QueryChanged("th"))
        advanceTimeBy(600)
        model.onAction(SearchAction.QueryChanged("thesis"))
        advanceTimeBy(999)
        assertTrue(repository.current().preferences.recentSearches.isEmpty())
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf("thesis"), repository.current().preferences.recentSearches)
        model.onAction(SearchAction.QueryChanged("Luca"))
        model.onAction(SearchAction.Clear)
        runCurrent()
        assertEquals("", model.uiState.value.query)
        assertEquals(listOf("Luca", "thesis"), model.uiState.value.recentSearches)
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf("Luca", "thesis"), repository.current().preferences.recentSearches)
    }

    @Test fun inferredScopesCanBeOverriddenAndTemplatesStayOutOfResults() = runTest {
        val model = model(Repository())
        model.onAction(SearchAction.QueryChanged("notes about thesis in University"))
        runCurrent()
        assertEquals("notes", model.uiState.value.results.type)
        assertEquals(UNIVERSITY, model.uiState.value.results.space)
        assertEquals(listOf(NoteId("a"), NoteId("c")), model.uiState.value.results.noteMatches.map { it.id })
        model.onAction(SearchAction.SpaceSelected(PERSONAL))
        model.onAction(SearchAction.TypeSelected("tasks"))
        runCurrent()
        assertEquals("", model.uiState.value.query)
        assertEquals(PERSONAL, model.uiState.value.spaceChoice)
        assertEquals(listOf(tid(2)), model.uiState.value.results.taskMatches.map { it.id })
    }

    @Test fun historyFlushesOnLeavingAndStateSurvivesReturningWithNewRepositoryData() = runTest {
        val repository = Repository()
        val model = model(repository)
        model.onAction(SearchAction.TypeSelected("tasks"))
        model.onAction(SearchAction.QueryChanged("Read"))
        model.onHidden()
        runCurrent()
        assertEquals(listOf("Read"), repository.current().preferences.recentSearches)
        repository.changes.value = repository.current().copy(tasks = listOf(Task(tid(3), UNIVERSITY, "Read more")))
        runCurrent()
        assertEquals("Read", model.uiState.value.query)
        assertEquals("tasks", model.uiState.value.typeChoice)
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
