package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.data.TASKS_FIRST
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.SpaceOpeningPreferences
import com.gabriele.pallino.data.SpaceSchedule
import com.gabriele.pallino.data.store
import com.gabriele.pallino.ui.Open
import com.gabriele.pallino.ui.Pallino
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class CaptureSpaceSwitcherTest {
    @get:Rule val rule = createComposeRule()

    /** The + over Tasks, where the app opens. */
    private fun openAdd() {
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Add").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Add").performClick()
    }

    @Test fun aLongSpaceNameLeavesTheModesTheirRoom() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        val name = "A space with a very long name that cannot fit on one line of the screen"
        val space = app.store.addSpace(name, 0)
        app.store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = space, days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
        rule.setContent { Pallino(open = Open.App) }
        val switcher = "Switch space. Current: $name"
        rule.waitUntil(5_000) { app.store.space == space }
        openAdd()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(switcher).fetchSemanticsNodes().isNotEmpty() }

        rule.onNodeWithContentDescription("Note").assertWidthIsAtLeast(40.dp)
        rule.onNodeWithContentDescription("Bookmark").assertWidthIsAtLeast(40.dp)
        val pillEnd = rule.onNodeWithContentDescription(switcher).getBoundsInRoot().right
        val modesStart = rule.onNodeWithContentDescription("Task, selected").getBoundsInRoot().left
        assertTrue("the space switcher ($pillEnd) runs into the modes ($modesStart)", pillEnd <= modesStart)
    }

    @Test fun theSpacePillIsAsTallAsTheModesAndInLineWithThem() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        rule.setContent { Pallino(open = Open.App) }
        val switcher = "Switch space. Current: Personal"
        openAdd()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(switcher).fetchSemanticsNodes().isNotEmpty() }

        val pill = rule.onNodeWithContentDescription(switcher).getBoundsInRoot()
        val mode = rule.onNodeWithContentDescription("Task, selected").getBoundsInRoot()
        assertEquals(pill.top.value, mode.top.value, 0.5f)
        assertEquals(pill.bottom.value, mode.bottom.value, 0.5f)
    }

    @Test fun tappingTheSpaceOpensTheSpacesToPickFrom() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        app.store.addSpace("Work", 0)
        rule.setContent { Pallino(open = Open.App) }
        openAdd()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Switch space. Current: Personal").fetchSemanticsNodes().isNotEmpty() }

        rule.onNodeWithContentDescription("Switch space. Current: Personal").performClick()
        rule.onNode(hasText("Work") and hasAnyAncestor(isPopup())).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Switch space. Current: Work").fetchSemanticsNodes().isNotEmpty() }
        // once the name has slid in, only the new one is in the pill (the menu, closed, has them all)
        val pill = hasContentDescription("Switch space. Current: Work")
        rule.waitUntil(5_000) { rule.onAllNodes(pill and hasText("Personal")).fetchSemanticsNodes().isEmpty() }
        rule.onNode(pill and hasText("Work")).assertExists()
    }
}
