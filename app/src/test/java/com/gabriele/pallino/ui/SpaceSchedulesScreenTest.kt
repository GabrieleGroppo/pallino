package com.gabriele.pallino.ui

import com.gabriele.pallino.data.TASKS_FIRST
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SpaceSchedulesScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun schedulesCanBeCreatedEnabledDeletedAndUndone() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        val toaster = Toaster()
        var opening by mutableStateOf(data.store.spaceOpening)
        val spaces = Spaces.toList()
        val current = data.store.space
        rule.setContent {
            SpaceSchedulesSheet(opening, spaces, current, toaster, onChange = { data.store.spaceOpening = it; opening = data.store.spaceOpening }, onDismiss = {})
        }
        rule.onNodeWithContentDescription("Enable space schedules").performClick()
        rule.onNodeWithText("New schedule").performClick()
        rule.onNodeWithContentDescription("Space: Work").performScrollTo().performClick()
        rule.onNodeWithContentDescription("All day").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals(work, data.store.spaceOpening.rules.single().space)
        assertTrue(data.store.spaceOpening.enabled)
        assertTrue(data.store.spaceOpening.rules.single().allDay)
        rule.onNodeWithContentDescription("Delete schedule for Work").performClick()
        assertTrue(data.store.spaceOpening.rules.isEmpty())
        rule.runOnIdle { toaster.action!!.second() }
        assertEquals(work, data.store.spaceOpening.rules.single().space)
    }

    @Test fun notificationTaskAndItsSpaceWinOverAnActiveDifferentSchedule() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        val work = app.store.addSpace("Work", 0)
        val task = app.store.addTask(Task(tid(0), work, "Notification target"))
        app.store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = sid(0), days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
        rule.setContent { Pallino(open = Open.Task(task.id)) }
        // the app reads the database off the main thread: its first screen comes a moment later
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Notification target").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(5_000) { app.store.overviewSpace == work }
        assertEquals(work, app.store.space)
        assertEquals(work, app.store.overviewSpace)
    }

    @Test fun normalOpeningAppliesSchedules() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        val work = app.store.addSpace("Work", 0)
        app.store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = work, days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
        rule.setContent { Pallino(open = Open.App) }
        rule.waitUntil(5_000) { app.store.overviewSpace == work }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("0 open").fetchSemanticsNodes().isNotEmpty() && rule.onAllNodesWithText("Work").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(work, app.store.space)
    }

    @Test fun returningToAnExistingDraftKeepsItsTextAndSpace() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        app.store.completeOnboarding("Ada", "")
        app.store.navigation = TASKS_FIRST
        val work = app.store.addSpace("Work", 0)
        var opening by mutableStateOf<Open?>(null)
        rule.setContent { Pallino(open = opening, onOpened = { opening = null }) }
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Add").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Add").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasSetTextAction()).performTextInput("Keep this draft")
        rule.runOnIdle {
            app.store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = work, days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
            opening = Open.App
        }
        rule.onNode(hasSetTextAction()).assertTextEquals("Keep this draft")
        assertEquals(sid(0), app.store.space)
    }
}
