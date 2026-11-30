package com.gabriele.pallino.ui.menu

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.ui.CaptureScreen
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.capture.CaptureState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** About Pallino: the sheet behind the logo of the side menu, and Add's logo, which is only a logo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class PallinoInfoScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theSheetCountsWhatIsOnTheDeviceAndDoneClosesIt() {
        var closed = false
        rule.setContent { PallinoInfoSheet(DataCounts(openTasks = 1, notes = 2, archived = 1, templates = 3, spaces = 2, projects = 4)) { closed = true } }
        rule.onNodeWithText("Tasks: 1 open · 0 completed").assertExists()
        rule.onNodeWithText("2 notes · 1 archived · 3 templates").assertExists()
        rule.onNodeWithText("2 spaces · 4 projects").assertExists()
        rule.onNodeWithText("Done").performClick()
        assertTrue(closed)
    }

    @Test fun addsLogoOpensNothingAndTheDraftStays() {
        val capture = CaptureState().apply { text = TextFieldValue("Draft") }
        rule.setContent { CaptureScreen(TestData(), capture, Toaster()) }
        rule.onNodeWithContentDescription("Pallino").assertHasNoClickAction()
        rule.onNodeWithText("Your data on this device").assertDoesNotExist()
        rule.onNodeWithText("Draft").assertExists()
    }
}
