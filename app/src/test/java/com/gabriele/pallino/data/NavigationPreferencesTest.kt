package com.gabriele.pallino.data

import org.junit.Assert.*
import org.junit.Test

class NavigationPreferencesTest {
    @Test fun theTabsAreFocusTimelineTasksAndNotesOnce() {
        assertEquals(listOf(NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks, NavDestination.Notes), NavigationPreferences.read(null, null).visible)
        assertEquals(
            listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Focus, NavDestination.Timeline),
            NavigationPreferences.read("notes,tasks,notes", null).order,
        )
    }

    @Test fun aTabThatCameLaterJoinsTheEndOfAnOrderChosenBefore() {
        val old = NavigationPreferences.read("notes,focus,tasks", "focus")
        assertEquals(listOf(NavDestination.Notes, NavDestination.Focus, NavDestination.Tasks, NavDestination.Timeline), old.order)
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Timeline), old.visible)
    }

    @Test fun anOrderFromWhenAddAndSearchWereTabsKeepsThatOfTheOthers() {
        val old = NavigationPreferences.read("search,notes,add,tasks,focus", "focus,search")
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Focus, NavDestination.Timeline), old.order)
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Timeline), old.visible)
    }

    @Test fun focusAndTimelineHiddenRetainTheirPlace() {
        for (tab in listOf(NavDestination.Focus, NavDestination.Timeline)) {
            val preferences = NavigationPreferences().showing(tab, false).move(tab, 1)
            assertEquals(NavigationPreferences().order.indexOf(tab) + 1, preferences.order.indexOf(tab))
            assertFalse(tab in preferences.visible)
            assertEquals(preferences.order, preferences.showing(tab, true).visible)
        }
        assertEquals(NavigationPreferences(), NavigationPreferences().move(NavDestination.Focus, -1))
    }

    @Test fun tasksAndNotesAreAlwaysThere() {
        val preferences = NavigationPreferences().showing(NavDestination.Tasks, false).showing(NavDestination.Notes, false)
        assertEquals(NavigationPreferences(), preferences)
        assertEquals(listOf(NavDestination.Tasks, NavDestination.Notes), NavigationPreferences(hidden = NavDestination.entries.toSet()).visible)
        assertFalse(preferences.canHide(NavDestination.Tasks))
    }

    @Test fun malformedSettingsAreRepairedAndTheEncodingRoundTrips() {
        assertEquals(NavigationPreferences(), NavigationPreferences.read("what, ,", "ever"))
        val chosen = NavigationPreferences().move(NavDestination.Notes, -2).showing(NavDestination.Focus, false)
        val saved = chosen.settings()
        assertEquals(chosen, NavigationPreferences.read(saved["navigationOrder"], saved["navigationHidden"]))
    }
}
