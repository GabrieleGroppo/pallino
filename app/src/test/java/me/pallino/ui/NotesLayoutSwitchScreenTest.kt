package me.pallino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TestData
import me.pallino.data.settings.NotesLayout
import me.pallino.data.sid
import me.pallino.ui.notes.NotesMode
import me.pallino.ui.notes.NotesScreen
import me.pallino.ui.notes.NotesScroll
import me.pallino.ui.notes.NotesUiState
import me.pallino.ui.notes.NotesViewModel
import me.pallino.ui.notes.rememberNotesScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Notes going from cards to rows and back: each has a grid state of its own (Compose's, kept from two columns to one,
 * crashed on the lanes it remembered), and the notes in sight stay in sight.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotesLayoutSwitchScreenTest {
    @get:Rule val rule = createComposeRule()

    private val data = TestData().also { d ->
        (1..60).forEach { n -> d.store.addNote(Note(NoteId(""), sid(0), "Note $n", "Words of note $n")) }
    }
    private val all: NotesUiState = data.container.let { c ->
        val model = NotesViewModel(NotesMode.Notes, c.notes, c.spaces, c.projects, c.settings, c.trash, c.messages, c.appScope, SavedStateHandle(ALL_NOTES), Dispatchers.Unconfined)
        runBlocking { model.uiState.first { !it.isLoading && it.count == 60 } }
    }

    @Test fun cardsAndRowsKeepTheirOwnGridAndTheNotesInSight() {
        var state by mutableStateOf(all.copy(layout = NotesLayout.Grid))
        lateinit var scroll: NotesScroll
        rule.setContent {
            scroll = rememberNotesScroll()
            NotesScreen(state, onAction = {}, onNav = {}, onOpenNote = {}, scroll = scroll, workspace = NoWorkspace)
        }
        assertNotSame(scroll.cards, scroll.rows)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        rule.waitForIdle()
        val cards = scroll.cards.firstVisibleItemIndex
        assertTrue("cards at $cards", cards >= 28)

        // rows start where the cards were
        rule.runOnIdle { state = all.copy(layout = NotesLayout.List) }
        rule.waitForIdle()
        assertEquals(cards, scroll.rows.firstVisibleItemIndex)

        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(45)
        rule.waitForIdle()
        rule.runOnIdle { state = all.copy(layout = NotesLayout.Grid) }
        rule.waitForIdle()
        assertTrue("cards at ${scroll.cards.firstVisibleItemIndex}", scroll.cards.firstVisibleItemIndex >= 44)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        rule.onNodeWithContentDescription("Note 60").assertExists()
    }
}
