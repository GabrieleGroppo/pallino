package com.gabriele.pallino.ui

import kotlinx.coroutines.Dispatchers
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.demoData
import com.gabriele.pallino.data.editor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.DataEditor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.After
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.ui.search.SearchRoute
import com.gabriele.pallino.ui.search.SearchViewModel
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
        rule.setContent { SearchRoute(search, 0, onNav = {}, onOpenNote = {}, onOpenTask = {}) }
        rule.onAllNodesWithText("passport").assertCountEquals(0)
        rule.onNodeWithContentDescription("Search notes and tasks").performTextInput("needle")
        rule.onNodeWithContentDescription("Clear search").performClick()
        rule.onNodeWithText("needle").assertExists().performClick()
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
        assertEquals(listOf("needle"), data.store.recentSearches)
    }
}
