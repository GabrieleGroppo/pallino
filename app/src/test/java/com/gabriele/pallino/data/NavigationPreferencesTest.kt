package com.gabriele.pallino.data

import org.junit.Assert.*
import org.junit.Test

class NavigationPreferencesTest {
    @Test fun defaultsAndOldSettingsIncludeSearchExactlyOnce() {
        assertEquals(NavDestination.entries.toList(), NavigationPreferences.read(null, null).visible)
        val old = NavigationPreferences.read("notes,add,tasks,focus", null)
        assertEquals(listOf(NavDestination.Notes, NavDestination.Add, NavDestination.Tasks, NavDestination.Focus, NavDestination.Search), old.order)
    }

    @Test fun movingHiddenEntriesRetainsTheirPositionWhenShownAgain() {
        val preferences = NavigationPreferences().showing(NavDestination.Search, false).move(NavDestination.Search, -4)
        assertEquals(NavDestination.Search, preferences.order.first())
        assertFalse(NavDestination.Search in preferences.visible)
        assertEquals(NavDestination.Search, preferences.showing(NavDestination.Search, true).visible.first())
        assertEquals(preferences, preferences.move(NavDestination.Search, -1))
    }

    @Test fun addStaysReachableAndAtLeastThreeTabsRemain() {
        val preferences = NavigationPreferences().showing(NavDestination.Focus, false).showing(NavDestination.Notes, false)
        assertEquals(3, preferences.visible.size)
        assertEquals(preferences, preferences.showing(NavDestination.Search, false))
        assertEquals(preferences, preferences.showing(NavDestination.Add, false))
        assertTrue(NavDestination.Add in preferences.visible)
        assertEquals(4, preferences.showing(NavDestination.Notes, true).visible.size)
    }

    @Test fun malformedSettingsAreRepairedAndTheEncodingRoundTrips() {
        val repaired = NavigationPreferences.read("search,search,unknown,notes,ADD", "search,tasks,notes,focus,add,unknown")
        assertEquals(5, repaired.order.size)
        assertEquals(5, repaired.order.distinct().size)
        assertTrue(NavDestination.Add in repaired.visible)
        assertEquals(3, repaired.visible.size)
        val settings = repaired.settings()
        assertEquals(repaired, NavigationPreferences.read(settings["navigationOrder"], settings["navigationHidden"]))
    }
}
