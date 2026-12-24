package me.pallino.ui.about

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import me.pallino.ui.spaces.DataCounts
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** About Pallino: the sheet under one's picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class PallinoInfoScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theSheetCountsWhatIsOnTheDeviceAndDoneClosesIt() {
        var closed = false
        rule.setContent { PallinoInfoSheet(DataCounts(openTasks = 1, notes = 6, spaces = 2, projects = 4)) { closed = true } }
        rule.onNodeWithText("Tasks: 1 open · 0 completed").assertExists()
        rule.onNodeWithText("6 notes").assertExists()
        rule.onNodeWithText("2 spaces · 4 projects").assertExists()
        rule.onNodeWithText("Done").performClick()
        assertTrue(closed)
    }
}
