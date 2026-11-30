package com.gabriele.pallino.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.NavDestination
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.store
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app, opened after it was closed, starts on the first tab of the bar, from the left; Back ends there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class FirstTabScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    /** The tab [label] of the bar. */
    private fun tab(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    /** Until the tab [label] is the one shown. */
    private fun shown(label: String) =
        rule.waitUntil(10_000) { rule.onAllNodes(tab(label) and isSelected()).fetchSemanticsNodes().isNotEmpty() }

    /** Back, as the gesture or the button gives it; true if it left the app. */
    private fun back(scenario: ActivityScenario<MainActivity>): Boolean {
        var left = false
        scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
            left = it.isFinishing
        }
        return left
    }

    @Test fun itOpensOnFocusTheFirstTabUnlessTheTabsWereMoved() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shown("Focus")
            // another tab: Back goes to the first, and from there leaves the app
            rule.onNode(tab("Tasks")).performClick()
            shown("Tasks")
            assertFalse(back(scenario))
            shown("Focus")
            assertTrue(back(scenario))
        }
    }

    @Test fun withNotesMovedFirstItOpensOnNotesAndBackEndsThere() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(
            listOf(NavDestination.Notes, NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks),
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shown("Notes")
            rule.onNode(tab("Tasks")).performClick()
            shown("Tasks")
            assertFalse(back(scenario))
            shown("Notes")
            assertTrue(back(scenario))
        }
    }

    /** Focus hidden: the first tab shown is the one it opens on. */
    @Test fun aHiddenFirstTabIsSkipped() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(hidden = setOf(NavDestination.Focus))
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("Timeline")
        }
    }
}
