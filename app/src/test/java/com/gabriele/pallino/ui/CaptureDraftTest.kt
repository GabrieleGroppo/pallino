package com.gabriele.pallino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.listItems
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
            body = TextFieldValue("Some words")
            listening = true
            locked = true
            holding = true
            heard = "half a sentence"
            transcribing = true
        }
        var shown by mutableStateOf(true)
        rule.setContent { if (shown) CaptureScreen(TestData(), draft, Toaster()) }
        rule.runOnIdle { shown = false }
        rule.runOnIdle {
            assertEquals(listOf(false, false, false, false), listOf(draft.listening, draft.locked, draft.holding, draft.transcribing))
            assertEquals("", draft.heard)
            assertEquals(true to "Some words", draft.isNote to draft.body.text)
        }
    }

    /**
     * Notes have no title any more: one written in an earlier version's draft leads the text, so no word is lost. A
     * list keeps its title, and saves it as a list's.
     */
    @Test fun anEarlierDraftsTitleLeadsTheTextOrStaysTheLists() {
        val note = CaptureState().apply { restore(CaptureDraft(isNote = true, title = "Trip", body = "Pack the tent")) }
        assertEquals("# Trip\n\nPack the tent", note.body.text)
        assertEquals("", note.saved().title)
        val list = CaptureState().apply { restore(CaptureDraft(isNote = true, isList = true, title = "Groceries", list = "- [ ] milk")) }
        assertEquals("Groceries", list.title.text)
        assertEquals(listOf("milk"), listItems(list.list.body()).map { it.text })
        assertEquals(ListStyle.Checks, list.list.style)
        assertEquals("" to "Groceries", list.saved().let { it.title to it.listTitle })
        // a list's title, left while a note was in front, stays the list's
        val back = CaptureState().apply { restore(CaptureDraft(isNote = true, body = "Words", listTitle = "Groceries")) }
        assertEquals("Words" to "Groceries", back.body.text to back.title.text)
    }

    /** Undo on the bar over the keyboard takes back a shortcut's words, then the typing before them. */
    @Test fun undoTakesBackAStepAtATime() {
        val draft = CaptureState()
        draft.type(TextFieldValue("Call Bob"), note = false)
        draft.text = TextFieldValue("Call Bob tomorrow")
        draft.undo(note = false, back = true)
        assertEquals("Call Bob", draft.text.text)
        draft.undo(note = false, back = true)
        assertEquals("", draft.text.text)
        draft.undo(note = false, back = false)
        assertEquals("Call Bob", draft.text.text)
    }
}
