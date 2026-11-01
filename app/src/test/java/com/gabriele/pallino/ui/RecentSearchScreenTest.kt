package com.gabriele.pallino.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.AppStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class RecentSearchScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun searchAndClearShowsRealRecentQueriesAndSelectingOneRunsItAgain() {
        val store = AppStore()
        val search = SearchState()
        rule.setContent { SearchScreen(store, onNav = {}, onOpenNote = {}, state = search) }
        rule.onAllNodesWithText("passport").assertCountEquals(0)
        rule.onNodeWithContentDescription("Search notes and tasks").performTextInput("needle")
        rule.onNodeWithContentDescription("Clear search").performClick()
        rule.onNodeWithText("needle").assertExists().performClick()
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
        assertEquals(listOf("needle"), store.recentSearches)
    }
}
