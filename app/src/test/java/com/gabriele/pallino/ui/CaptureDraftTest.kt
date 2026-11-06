package com.gabriele.pallino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.ui.capture.CaptureState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class CaptureDraftTest {
    @get:Rule val rule = createComposeRule()

    /** The draft outlasts the screen, in CaptureViewModel: without this, Add would wait for a microphone that is gone. */
    @Test fun whenTheScreenGoesTheMicrophoneStopsAndTheWordsStay() {
        val draft = CaptureState().apply {
            isNote = true
            title = TextFieldValue("A title")
            body = TextFieldValue("Some words")
            listening = true
            locked = true
            holding = true
            heard = "half a sentence"
            transcribing = true
        }
        var shown by mutableStateOf(true)
        rule.setContent { if (shown) CaptureScreen(TestData(), draft, Toaster(), onNav = {}, onOpenProfile = {}) }
        rule.runOnIdle { shown = false }
        rule.runOnIdle {
            assertEquals(listOf(false, false, false, false), listOf(draft.listening, draft.locked, draft.holding, draft.transcribing))
            assertEquals("", draft.heard)
            assertEquals(Triple(true, "A title", "Some words"), Triple(draft.isNote, draft.title.text, draft.body.text))
        }
    }
}
