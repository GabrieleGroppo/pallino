package me.pallino.ui

import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.menu.SideMenuUiState
import kotlinx.coroutines.Dispatchers
import me.pallino.ui.search.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.*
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
class NavigationScreenTest {
    @get:Rule val rule = createComposeRule()
    private val models = ViewModelStore()
    private fun searchModel(data: TestData) = SearchViewModel(data.container.observeSearchData, data.container.settings, SavedStateHandle(), Dispatchers.Unconfined).also { models.put("search", it) }
    @After fun clearModels() { models.clear() }

    @Test fun settingsPinUpToFivePlacesReorderThemAndReset() {
        val data = TestData()
        var dismissed = false
        // the sheet shows what it is given: as the app's screen does, it gets the preferences again after each change
        var navigation by mutableStateOf(data.store.navigation)
        rule.setContent { NavigationSettingsSheet(navigation, { data.store.navigation = it; navigation = data.store.navigation }, { dismissed = true }) }
        rule.onNodeWithContentDescription("Move Notes up").performScrollTo().performClick()
        assertEquals(2, data.store.navigation.visible.indexOf(NavDestination.Notes))
        rule.onNodeWithContentDescription("Pin Search").performScrollTo().performClick()
        // five already: one goes before another comes
        rule.onNodeWithContentDescription("Pin Focus").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Pin Timeline").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Pin Focus").performScrollTo().performClick()
        assertEquals(
            listOf(NavDestination.Home, NavDestination.Notes, NavDestination.Tasks, NavDestination.Search, NavDestination.Focus),
            data.store.navigation.visible,
        )
        rule.onNodeWithText("Reset").performClick()
        assertEquals(NavigationPreferences(), data.store.navigation)
        rule.onNodeWithText("Done").performClick()
        assertTrue(dismissed)
    }

    @Test fun theBarUsesTheSameOrderAndVisibilityAndSearchFocusesImmediately() {
        val data = TestData()
        data.store.navigation = NavigationPreferences().move(NavDestination.Notes, -3).pinning(NavDestination.Search, true)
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
        // Add isn't in the bar; Search is
        rule.onAllNodes(isSelectable() and hasText("Add")).assertCountEquals(0)
        val searchTab = rule.onNode(isSelectable() and hasText("Search")).assertIsNotSelected().getUnclippedBoundsInRoot()
        assertTrue(tasks.left < searchTab.left)
        searching = true
        rule.onNodeWithContentDescription("Search notes and tasks").assertIsFocused().performTextInput("needle")
        // on Search, it is the one chosen, not a tab; a tab leaves it
        rule.onNode(isSelectable() and hasText("Search")).assertIsSelected()
        rule.onNode(isSelectable() and hasText("Tasks")).assertIsNotSelected().performClick()
        rule.onAllNodesWithContentDescription("Search notes and tasks").assertCountEquals(0)
        searching = true
        rule.onNodeWithContentDescription("Search notes and tasks").assertTextEquals("needle")
    }

    @Test fun aTapOnThePlaceShownGoesBackUpAndThenOutOfItsFolder() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        (1..40).forEach { data.store.addTask(Task(tid(0), work, "Task $it")) }
        data.store.selectSpaceScope(work)
        val went = mutableListOf<PathTarget>()
        rule.setContent { TasksScreen(data, Toaster(), onNav = {}, workspace = Workspace(SideMenuUiState(), { went += it }, {}, {}, {})) }
        fun again() = rule.onNode(isSelectable() and hasText("Tasks")).performClick()
        rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Inbox"))).performScrollToIndex(35)
        rule.onAllNodesWithText("Inbox").assertCountEquals(0)
        again()
        rule.waitForIdle()
        rule.onNodeWithText("Inbox").assertExists() // the first of the list
        assertTrue(went.isEmpty())
        again()
        assertEquals(listOf<PathTarget>(PathTarget.Overview(WorkspaceSection.Tasks)), went)
        // out of every folder already, there is nowhere to go
        data.store.selectSpaceScope(null)
        rule.waitForIdle()
        again()
        assertEquals(1, went.size)
    }
}
