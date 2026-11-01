package com.gabriele.pallino.ui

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
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        val toaster = Toaster()
        rule.setContent {
            SpaceSchedulesSheet(store.spaceOpening, Spaces.toList(), store.space, toaster, onChange = { store.spaceOpening = it }, onDismiss = {})
        }
        rule.onNodeWithContentDescription("Enable space schedules").performClick()
        rule.onNodeWithText("New schedule").performClick()
        rule.onNodeWithContentDescription("Space: Work").performScrollTo().performClick()
        rule.onNodeWithContentDescription("All day").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals(work, store.spaceOpening.rules.single().space)
        assertTrue(store.spaceOpening.enabled)
        assertTrue(store.spaceOpening.rules.single().allDay)
        rule.onNodeWithContentDescription("Delete schedule for Work").performClick()
        assertTrue(store.spaceOpening.rules.isEmpty())
        rule.runOnIdle { toaster.action!!.second() }
        assertEquals(work, store.spaceOpening.rules.single().space)
    }

    @Test fun notificationTaskAndItsSpaceWinOverAnActiveDifferentSchedule() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        val store = app.store
        store.completeOnboarding("Ada", "")
        val work = store.addSpace("Work", 0)
        val task = store.addTask(Task(tid(0), work, "Notification target"))
        store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = sid(0), days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
        rule.setContent { Pallino(open = Open.Task(task.id)) }
        rule.onNodeWithText("Notification target").assertExists()
        assertEquals(work, store.space)
        assertEquals(work, store.tasksSpace)
    }

    @Test fun normalOpeningAppliesSchedules() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        val store = app.store
        store.completeOnboarding("Ada", "")
        val work = store.addSpace("Work", 0)
        store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = work, days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
        rule.setContent { Pallino(open = Open.App) }
        rule.onNodeWithContentDescription("Switch space. Current: Work").assertExists()
        assertEquals(work, store.space)
    }

    @Test fun returningToAnExistingDraftKeepsItsTextAndSpace() {
        val app: PallinoApp = ApplicationProvider.getApplicationContext()
        val store = app.store
        store.completeOnboarding("Ada", "")
        val work = store.addSpace("Work", 0)
        var opening by mutableStateOf<Open?>(null)
        rule.setContent { Pallino(open = opening, onOpened = { opening = null }) }
        rule.onNode(hasSetTextAction()).performTextInput("Keep this draft")
        rule.runOnIdle {
            store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = work, days = setOf(LocalDate.now().dayOfWeek), allDay = true)))
            opening = Open.App
        }
        rule.onNode(hasSetTextAction()).assertTextEquals("Keep this draft")
        assertEquals(sid(0), store.space)
    }
}
