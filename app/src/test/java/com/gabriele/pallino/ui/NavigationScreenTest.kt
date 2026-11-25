package com.gabriele.pallino.ui

import kotlinx.coroutines.Dispatchers
import com.gabriele.pallino.ui.search.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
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
class NavigationScreenTest {
    @get:Rule val rule = createComposeRule()
    private val models = ViewModelStore()
    private fun searchModel(data: TestData) = SearchViewModel(data.container.observeSearchData, data.container.settings, SavedStateHandle(), Dispatchers.Unconfined).also { models.put("search", it) }
    @After fun clearModels() { models.clear() }

    @Test fun settingsReorderHideFocusAndTimelineAndReset() {
        val data = TestData()
        var dismissed = false
        // the sheet shows what it is given: as the app's screen does, it gets the preferences again after each change
        var navigation by mutableStateOf(data.store.navigation)
        rule.setContent { NavigationSettingsSheet(navigation, { data.store.navigation = it; navigation = data.store.navigation }, { dismissed = true }) }
        rule.onNodeWithContentDescription("Move Notes up").performScrollTo().performClick()
        assertEquals(NavDestination.entries.size - 2, data.store.navigation.order.indexOf(NavDestination.Notes))
        rule.onNodeWithContentDescription("Show Tasks").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Show Notes").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Show Focus").performScrollTo().performClick()
        assertFalse(NavDestination.Focus in data.store.navigation.visible)
        rule.onNodeWithContentDescription("Show Timeline").performScrollTo().performClick()
        assertFalse(NavDestination.Timeline in data.store.navigation.visible)
        rule.onNodeWithText("Reset").performClick()
        assertEquals(NavigationPreferences(), data.store.navigation)
        rule.onNodeWithText("Done").performClick()
        assertTrue(dismissed)
    }

    @Test fun theBarUsesTheSameOrderAndVisibilityAndSearchFocusesImmediately() {
        val data = TestData()
        data.store.navigation = NavigationPreferences().move(NavDestination.Notes, -3).showing(NavDestination.Focus, false)
        val search = searchModel(data)
        var searching by mutableStateOf(false)
        rule.setContent {
            if (searching) SearchRoute(search, onNav = { searching = false }, onOpenNote = {}, onOpenTask = {})
            else TasksScreen(data, Toaster(), onNav = {})
        }
        rule.onAllNodes(isSelectable() and hasText("Focus")).assertCountEquals(0)
        val notes = rule.onNode(isSelectable() and hasText("Notes")).getUnclippedBoundsInRoot()
        val tasks = rule.onNode(isSelectable() and hasText("Tasks")).getUnclippedBoundsInRoot()
        assertTrue(notes.left < tasks.left)
        // Add and Search aren't tabs
        rule.onAllNodes(isSelectable() and hasText("Add")).assertCountEquals(0)
        rule.onAllNodes(isSelectable() and hasText("Search")).assertCountEquals(0)
        searching = true
        rule.onNodeWithContentDescription("Search notes and tasks").assertIsFocused().performTextInput("needle")
        // no tab is chosen on Search; one leaves it
        rule.onNode(isSelectable() and hasText("Tasks")).assertIsNotSelected().performClick()
        rule.onAllNodesWithContentDescription("Search notes and tasks").assertCountEquals(0)
        searching = true
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
    }
}
