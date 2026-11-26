package com.gabriele.pallino.ui.capture

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.ui.CaptureScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Add says when something is saved: the screen that leaves the app after a New task takes the message along. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SavedTaskScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aSavedTaskIsReportedWithTheLineOnTheToast() {
        val saved = mutableListOf<String>()
        val capture = CaptureState().apply { text = TextFieldValue("Buy milk") }
        rule.setContent { CaptureScreen(TestData(), capture, Toaster(), onSaved = { saved += it }) }
        rule.onNodeWithContentDescription("Add task").performClick()
        rule.waitForIdle()
        assertEquals(1, saved.size)
        assert(saved.single().startsWith("Task added to ")) { saved.single() }
    }
}
