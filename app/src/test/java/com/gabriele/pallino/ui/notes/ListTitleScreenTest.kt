package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.ui.startWriting
import com.gabriele.pallino.ui.lockNote
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.capture.CaptureAction
import com.gabriele.pallino.ui.capture.CaptureState
import com.gabriele.pallino.ui.capture.CaptureUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Notes have no title over their text; a list keeps its own over its items, as they alone don't say what it is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ListTitleScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aListsTitleIsOverItsItemsAndWrittenThere() {
        val data = TestData()
        val list = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Shopping", "- [ ] Milk", type = NoteType.List))
        rule.setContent { NoteDetailScreen(data, list.id, Toaster(), onBack = {}) }
        rule.onNodeWithText("Shopping").assertExists()
        rule.startWriting()
        rule.onNodeWithContentDescription("List title").performTextReplacement("Groceries #home")
        rule.lockNote()
        rule.waitUntil(5_000) { data.store.note(list.id)?.title == "Groceries #home" }
        assertEquals(listOf("home"), data.store.note(list.id)!!.tags)
        rule.onNodeWithText("Groceries #home").assertExists()
        // its title is its name: nothing to rename from the menu
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Share as Markdown").assertExists()
        rule.onAllNodesWithText("Rename").assertCountEquals(0)
    }

    @Test fun onAddAListIsSavedWithItsTitle() {
        val space = Space("Personal")
        val state = CaptureState().apply { isNote = true; isList = true }
        var saved: Note? = null
        rule.setContent {
            com.gabriele.pallino.ui.capture.CaptureScreen(
                CaptureUiState(isLoading = false, space = space, spaces = listOf(space)),
                { if (it is CaptureAction.NoteWritten) saved = it.note }, state, Toaster(), {},
            )
        }
        rule.onNodeWithContentDescription("List title").performTextReplacement("Trip #holiday")
        state.list = ListDraft("- [ ] Tent")
        rule.onNodeWithContentDescription("Save list").performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(NoteType.List, saved!!.type)
            assertEquals("Trip #holiday", saved!!.title)
            assertEquals("- [ ] Tent", saved!!.body)
            assertEquals("", state.title.text)
        }
    }
}
