package com.gabriele.pallino.ui

import com.gabriele.pallino.data.settings.NotesLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesRoute
import com.gabriele.pallino.ui.notes.NotesScroll
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.ui.notes.rememberNotesScroll
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Notes with many notes in a space: only the cards in sight are made, and the list is where it was when it comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotesGridScreenTest {
    @get:Rule val rule = createComposeRule()

    private val data = TestData().also { d ->
        // a new note goes first: "Note 200" is at the top, "Note 1" at the bottom
        (1..200).forEach { n -> d.store.addNote(Note(NoteId(""), sid(0), "Note $n", "Words of note $n")) }
        d.store.notesLayout = NotesLayout.Grid // the cards: a list is the default
    }
    private val model = data.container.let { c ->
        NotesViewModel(NotesMode.Notes, c.notes, c.spaces, c.projects, c.settings, c.trash, c.messages, c.appScope, SavedStateHandle(), Dispatchers.Unconfined)
    }

    @Test fun onlyTheCardsInSightAreMade() {
        rule.setContent { NotesRoute(model, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Note 200").assertExists()
        rule.onAllNodesWithContentDescription("Note 1").assertCountEquals(0)
        // a card shows the note's text (it has no title over it)
        val made = rule.onAllNodesWithText("Words of note ", substring = true).fetchSemanticsNodes().size
        assertTrue("$made cards made", made in 2..40)
    }

    @Test fun theListIsWhereItWasWhenItComesBack() {
        var shown by mutableStateOf(true)
        lateinit var scroll: NotesScroll
        rule.setContent {
            scroll = rememberNotesScroll()
            if (shown) NotesRoute(model, onNav = {}, onOpenNote = {}, scroll = scroll)
        }
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(150)
        rule.waitForIdle()
        val index = scroll.cards.firstVisibleItemIndex
        assertTrue(index > 100)
        shown = false
        rule.waitForIdle()
        shown = true
        rule.waitForIdle()
        assertEquals(index, scroll.cards.firstVisibleItemIndex)
        rule.onAllNodesWithContentDescription("Note 200").assertCountEquals(0)
    }
}
