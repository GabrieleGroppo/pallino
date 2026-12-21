package me.pallino.data

import me.pallino.data.NavDestination.*
import org.junit.Assert.*
import org.junit.Test

class NavigationPreferencesTest {
    private val usual = listOf(Home, Timeline, Tasks, Notes)

    @Test fun theBarStartsWithHomeAndLeavesTheRestToThePath() {
        assertEquals(usual, NavigationPreferences.read(null, null, null).visible)
        assertEquals(Home, NavigationPreferences().first)
        assertEquals(listOf(Notes, Focus), NavigationPreferences.read("notes,focus,notes", null, null).visible)
    }

    @Test fun theTabsOfAnEarlierVersionKeepTheirOrderWithHomeForFocus() {
        assertEquals(usual, NavigationPreferences.read(null, "focus,timeline,tasks,notes", "").visible)
        assertEquals(listOf(Home, Notes, Tasks), NavigationPreferences.read(null, "notes,focus,tasks,timeline", "focus,timeline").visible)
        // from when Add and Search were tabs, and before Timeline was one
        assertEquals(listOf(Home, Notes, Tasks, Timeline), NavigationPreferences.read(null, "search,notes,add,tasks,focus", "search").visible)
    }

    @Test fun atMostFiveArePinnedAndTwoAreAlwaysThere() {
        val full = NavigationPreferences().pinning(NavDestination.Spaces, true)
        assertEquals(5, full.visible.size)
        assertFalse(full.canChange(Focus))
        assertEquals(full, full.pinning(Focus, true))
        val swapped = full.pinning(Timeline, false).pinning(Focus, true)
        assertEquals(listOf(Home, Tasks, Notes, NavDestination.Spaces, Focus), swapped.visible)
        val two = NavigationPreferences(listOf(Tasks, Notes))
        assertFalse(two.canChange(Tasks))
        assertEquals(two, two.pinning(Tasks, false))
    }

    @Test fun aPlaceMovesAmongThePinnedOnesOnly() {
        assertEquals(listOf(Home, Timeline, Notes, Tasks), NavigationPreferences().move(Notes, -1).visible)
        assertEquals(NavigationPreferences(), NavigationPreferences().move(Home, -1))
        assertEquals(NavigationPreferences(), NavigationPreferences().move(Focus, -1))
    }

    @Test fun theAppOpensOnAPageToStayOn() {
        assertEquals(Notes, NavigationPreferences(listOf(Profile, Notes)).first)
        assertEquals(Notes, NavigationPreferences(listOf(Notes, Profile)).first)
    }

    @Test fun malformedSettingsAreRepairedAndTheEncodingRoundTrips() {
        assertEquals(listOf(Home, Timeline), NavigationPreferences.read("what, ,", null, null).visible)
        assertEquals(listOf(Notes, Home), NavigationPreferences.read("notes", null, null).visible)
        assertEquals(5, NavigationPreferences(NavDestination.entries.toList()).visible.size)
        val chosen = NavigationPreferences().move(Notes, -2).pinning(Focus, true)
        assertEquals(chosen, NavigationPreferences.read(chosen.settings()["navigationPins"], "focus,tasks", "tasks"))
    }
}
