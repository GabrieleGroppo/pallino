package com.gabriele.pallino.ui

import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.demoData
import com.gabriele.pallino.data.editor
import com.gabriele.pallino.ui.capture.CaptureState
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.Task
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class PallinoInfoScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun logoOpensInformationAndReturnsToTheDraft() {
        val data = TestData()
        data.store.addTask(Task(tid(0), sid(0), "Example"))
        val capture = CaptureState().apply { text = androidx.compose.ui.text.input.TextFieldValue("Draft") }
        rule.setContent { CaptureScreen(data, capture, Toaster(), onNav = {}, onStartMeeting = {}, onOpenProfile = {}) }
        rule.onNodeWithContentDescription("Pallino").performClick()
        rule.onNodeWithText("Tasks: 1 open · 0 completed").assertExists()
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithText("Draft").assertExists()
    }
}
