package com.gabriele.pallino.data

import org.junit.Assert.*
import org.junit.Test

class NavigationPreferencesTest {
    @Test fun theTabsAreFocusTasksAndNotesOnce() {
        assertEquals(listOf(NavDestination.Focus, NavDestination.Tasks, NavDestination.Notes), NavigationPreferences.read(null, null).visible)
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Focus), NavigationPreferences.read("notes,tasks,notes", null).order)
    }

    @Test fun anOrderFromWhenAddAndSearchWereTabsKeepsThatOfTheOthers() {
        val old = NavigationPreferences.read("search,notes,add,tasks,focus", "focus,search")
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks, NavDestination.Focus), old.order)
        assertEquals(listOf(NavDestination.Notes, NavDestination.Tasks), old.visible)
    }

    @Test fun focusHiddenRetainsItsPlace() {
        val preferences = NavigationPreferences().showing(NavDestination.Focus, false).move(NavDestination.Focus, 1)
        assertEquals(listOf(NavDestination.Tasks, NavDestination.Focus, NavDestination.Notes), preferences.order)
        assertFalse(NavDestination.Focus in preferences.visible)
        assertEquals(preferences.order, preferences.showing(NavDestination.Focus, true).visible)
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
