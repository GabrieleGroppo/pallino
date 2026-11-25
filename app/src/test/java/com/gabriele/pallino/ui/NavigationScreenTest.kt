package com.gabriele.pallino.ui

import kotlinx.coroutines.Dispatchers
import com.gabriele.pallino.ui.capture.CaptureState
import com.gabriele.pallino.ui.search.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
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

    @Test fun settingsReorderHideEnforceLimitsAndReset() {
        val data = TestData()
        var dismissed = false
        // the sheet shows what it is given: as the app's screen does, it gets the preferences again after each change
        var navigation by mutableStateOf(data.store.navigation)
        rule.setContent { NavigationSettingsSheet(navigation, { data.store.navigation = it; navigation = data.store.navigation }, { dismissed = true }) }
        rule.onNodeWithContentDescription("Move Search up").performScrollTo().performClick()
        assertEquals(NavDestination.entries.size - 2, data.store.navigation.order.indexOf(NavDestination.Search))
        rule.onNodeWithContentDescription("Show Focus").performScrollTo().performClick()
        assertFalse(NavDestination.Focus in data.store.navigation.visible)
        rule.onNodeWithContentDescription("Show Timeline").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Show Tasks").performScrollTo().performClick()
        assertEquals(3, data.store.navigation.visible.size)
        rule.onNodeWithContentDescription("Show Notes").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Show Add").assertIsNotEnabled()
        rule.onNodeWithText("Reset").performClick()
        assertEquals(NavigationPreferences(), data.store.navigation)
        rule.onNodeWithText("Done").performClick()
        assertTrue(dismissed)
    }

    @Test fun theBarUsesTheSameOrderAndVisibilityAndSearchFocusesImmediately() {
        val data = TestData()
        data.store.navigation = NavigationPreferences().move(NavDestination.Search, -5).showing(NavDestination.Focus, false)
        val search = searchModel(data)
        var selected by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            if (selected == NavTab.Search) SearchRoute(search, 0, onNav = { selected = it }, onOpenNote = {}, onOpenTask = {})
            else TasksScreen(data, Toaster(), onNav = { selected = it })
        }
        rule.onAllNodesWithText("Focus").assertCountEquals(0)
        val first = rule.onNode(isSelectable() and hasText("Search")).getUnclippedBoundsInRoot()
        val add = rule.onNode(isSelectable() and hasText("Add")).getUnclippedBoundsInRoot()
        assertTrue(first.left < add.left)
        rule.onNode(isSelectable() and hasText("Search")).performClick()
        rule.onNodeWithContentDescription("Search notes and tasks").assertIsFocused().performTextInput("needle")
        rule.onNode(isSelectable() and hasText("Tasks")).performClick()
        rule.onNode(isSelectable() and hasText("Search")).performClick()
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
    }

    @Test fun pressingTheSearchLensAgainRefocusesWithoutClearingTheQuery() {
        val data = TestData()
        val search = searchModel(data).apply { onAction(SearchAction.QueryChanged("keep my query")) }
        var focusRequest by mutableIntStateOf(0)
        rule.setContent { SearchRoute(search, focusRequest, onNav = { if (it == NavTab.Search) focusRequest++ }, onOpenNote = {}, onOpenTask = {}) }
        val input = rule.onNodeWithContentDescription("Search notes and tasks")
        input.assertIsFocused()
        rule.onNode(isSelectable() and hasText("Search")).performClick().performClick()
        input.assertIsFocused().assertTextEquals("keep my query")
        assertEquals(2, focusRequest)
    }

    @Test fun addHasOneSearchEntryAndKeepsItsDraftWhenNavigatingThere() {
        val data = TestData()
        val draft = CaptureState().apply { text = androidx.compose.ui.text.input.TextFieldValue("A draft task") }
        var destination: NavTab? = null
        rule.setContent { CaptureScreen(data, draft, Toaster(), onNav = { destination = it }, onOpenProfile = {}) }
        rule.onAllNodesWithText("Search notes & tasks").assertCountEquals(0)
        rule.onNode(isSelectable() and hasText("Search")).performClick()
        assertEquals(NavTab.Search, destination)
        assertEquals("A draft task", draft.text.text)
    }

    @Test fun searchAtTheTopIsABarOnAddNextToTheWordAndTheTabLeavesTheBar() {
        val data = TestData()
        data.store.navigation = NavigationPreferences(searchOnTop = true)
        var destination: NavTab? = null
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster(), onNav = { destination = it }, onOpenProfile = {}) }
        rule.onAllNodes(isSelectable() and hasText("Search")).assertCountEquals(0)
        // 400dp: room for the logo, the word pallino and the bar
        val logo = rule.onNodeWithContentDescription("Pallino").getUnclippedBoundsInRoot()
        assertTrue("logo and word ${logo.width}", logo.width > 100.dp)
        rule.onNodeWithContentDescription("Open search").assertIsDisplayed().performClick()
        assertEquals(NavTab.Search, destination)
    }

    @Config(qualifiers = "w340dp-h800dp")
    @Test fun onANarrowPhoneTheWordGivesWayToTheSearchBar() {
        val data = TestData()
        data.store.navigation = NavigationPreferences(searchOnTop = true)
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster(), onNav = {}, onOpenProfile = {}) }
        val logo = rule.onNodeWithContentDescription("Pallino").getUnclippedBoundsInRoot()
        assertTrue("only the logo ${logo.width}", logo.width < 60.dp)
        val bar = rule.onNodeWithContentDescription("Open search").getUnclippedBoundsInRoot()
        assertTrue("bar ${bar.width}", bar.width > 120.dp)
    }

    @Test fun withSearchAtTheTopASwipeDownOnAddOpensSearchKeepingTheDraft() {
        val data = TestData()
        data.store.navigation = NavigationPreferences(searchOnTop = true)
        val draft = CaptureState().apply { text = androidx.compose.ui.text.input.TextFieldValue("A draft task") }
        var destination: NavTab? = null
        rule.setContent { CaptureScreen(data, draft, Toaster(), onNav = { destination = it }, onOpenProfile = {}) }
        // a short swipe isn't enough
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.3f + 40f) }
        assertNull(destination)
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.6f) }
        assertEquals(NavTab.Search, destination)
        assertEquals("A draft task", draft.text.text)
    }

    @Test fun withoutSearchAtTheTopASwipeDownOnAddDoesNothing() {
        val data = TestData()
        var destination: NavTab? = null
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster(), onNav = { destination = it }, onOpenProfile = {}) }
        rule.onAllNodesWithContentDescription("Open search").assertCountEquals(0)
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.6f) }
        assertNull(destination)
    }

    @Test fun theSheetSaysSearchIsAtTheTopAndResetKeepsIt() {
        val data = TestData()
        data.store.navigation = NavigationPreferences(searchOnTop = true)
        var navigation by mutableStateOf(data.store.navigation)
        rule.setContent { NavigationSettingsSheet(navigation, { data.store.navigation = it; navigation = data.store.navigation }, {}) }
        rule.onNodeWithText("At the top of Add").assertExists()
        rule.onNodeWithContentDescription("Show Search").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Move Search up").performScrollTo().performClick()
        rule.onNodeWithText("Reset").performClick()
        assertEquals(NavigationPreferences(searchOnTop = true), data.store.navigation)
    }
}
