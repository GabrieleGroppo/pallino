package me.pallino.ui

import kotlinx.coroutines.Dispatchers
import me.pallino.data.TestData
import me.pallino.data.demoData
import me.pallino.data.editor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.DataEditor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.After
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import me.pallino.AppContainer
import me.pallino.ui.search.SearchRoute
import me.pallino.ui.search.SearchViewModel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class RecentSearchScreenTest {
    @get:Rule val rule = createComposeRule()
    private val models = ViewModelStore()
    private fun searchModel(data: TestData) = SearchViewModel(data.container.observeSearchData, data.container.settings, SavedStateHandle(), Dispatchers.Unconfined).also { models.put("search", it) }
    @After fun clearModels() { models.clear() }

    @Test fun searchAndClearShowsRealRecentQueriesAndSelectingOneRunsItAgain() {
        val data = TestData()
        val search = searchModel(data)
        rule.setContent { SearchRoute(search, onNav = {}, onOpenNote = {}, onOpenTask = {}) }
        rule.onAllNodesWithText("passport").assertCountEquals(0)
        rule.onNodeWithContentDescription("Search notes and tasks").performTextInput("needle")
        rule.onNodeWithContentDescription("Clear search").performClick()
        rule.onNodeWithText("needle").assertExists().performClick()
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
        assertEquals(listOf("needle"), data.store.recentSearches)
    }
}
