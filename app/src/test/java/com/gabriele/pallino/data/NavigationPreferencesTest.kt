package com.gabriele.pallino.data

import org.junit.Assert.*
import org.junit.Test

class NavigationPreferencesTest {
    @Test fun defaultsAndOldSettingsIncludeSearchExactlyOnce() {
        assertEquals(NavDestination.entries.toList(), NavigationPreferences.read(null, null).visible)
        val old = NavigationPreferences.read("notes,add,tasks,focus", null)
        // a tab that came later (Timeline) joins the end, in its own order
        assertEquals(
            listOf(NavDestination.Notes, NavDestination.Add, NavDestination.Tasks, NavDestination.Focus, NavDestination.Timeline, NavDestination.Search),
            old.order,
        )
    }

    @Test fun movingHiddenEntriesRetainsTheirPositionWhenShownAgain() {
        val preferences = NavigationPreferences().showing(NavDestination.Search, false).move(NavDestination.Search, -5)
        assertEquals(NavDestination.Search, preferences.order.first())
        assertFalse(NavDestination.Search in preferences.visible)
        assertEquals(NavDestination.Search, preferences.showing(NavDestination.Search, true).visible.first())
        assertEquals(preferences, preferences.move(NavDestination.Search, -1))
    }

    @Test fun addStaysReachableAndAtLeastThreeTabsRemain() {
        val preferences = NavigationPreferences().showing(NavDestination.Focus, false).showing(NavDestination.Timeline, false)
            .showing(NavDestination.Notes, false)
        assertEquals(3, preferences.visible.size)
        assertEquals(preferences, preferences.showing(NavDestination.Search, false))
        assertEquals(preferences, preferences.showing(NavDestination.Add, false))
        assertTrue(NavDestination.Add in preferences.visible)
        assertEquals(4, preferences.showing(NavDestination.Notes, true).visible.size)
    }

    @Test fun malformedSettingsAreRepairedAndTheEncodingRoundTrips() {
        val repaired = NavigationPreferences.read("search,search,unknown,notes,ADD", "search,tasks,notes,focus,add,unknown")
        assertEquals(NavDestination.entries.size, repaired.order.size)
        assertEquals(NavDestination.entries.size, repaired.order.distinct().size)
        assertTrue(NavDestination.Add in repaired.visible)
        assertEquals(3, repaired.visible.size)
        val settings = repaired.settings()
        assertEquals(repaired, NavigationPreferences.read(settings["navigationOrder"], settings["navigationHidden"]))
    }

    @Test fun searchAtTheTopLeavesTheBarUnlessFewerThanThreeTabsWouldStay() {
        val top = NavigationPreferences(searchOnTop = true)
        assertEquals(listOf(NavDestination.Add, NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks, NavDestination.Notes), top.visible)
        assertTrue(top.searchMovedUp)
        // the tab can't be hidden or shown while it is up there, and the others keep the limit of three
        assertEquals(top, top.showing(NavDestination.Search, false))
        val three = top.showing(NavDestination.Focus, false).showing(NavDestination.Timeline, false)
        assertEquals(3, three.visible.size)
        assertEquals(three, three.showing(NavDestination.Tasks, false))
        // only three tabs with Search: it stays in the bar
        val few = NavigationPreferences().showing(NavDestination.Focus, false).showing(NavDestination.Timeline, false)
            .showing(NavDestination.Tasks, false).copy(searchOnTop = true)
        assertTrue(NavDestination.Search in few.visible)
        assertFalse(few.searchMovedUp)
    }

    @Test fun searchAtTheTopRoundTripsAndOldSettingsHaveItOff() {
        val top = NavigationPreferences(searchOnTop = true).move(NavDestination.Notes, -2)
        val settings = top.settings()
        assertEquals("true", settings["searchOnTop"])
        assertEquals(top, NavigationPreferences.read(settings["navigationOrder"], settings["navigationHidden"], settings["searchOnTop"]))
        assertFalse(NavigationPreferences.read("add,focus,tasks,notes,search", "", null).searchOnTop)
    }
}
