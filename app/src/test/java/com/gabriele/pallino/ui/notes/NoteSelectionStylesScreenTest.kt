package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.startWriting
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Words selected in a note have the styles in the phone's menu over them, after its own choices: Bold puts them in
 * "**", as the bar would. A cursor alone has only the phone's choices. API 27 and native graphics, as the selection
 * test, so that a long press selects the word under it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], qualifiers = "w400dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteSelectionStylesScreenTest {
    @get:Rule val rule = createComposeRule()

    /** The phone's menu over the text: what it was asked to show, while it is shown. */
    private class Toolbar : TextContextMenuProvider {
        var shown: TextContextMenuDataProvider? = null

        override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
            shown = dataProvider
            try {
                awaitCancellation()
            } finally {
                shown = null
            }
        }
    }

    private val toolbar = Toolbar()
    private val closed = object : TextContextMenuSession {
        override fun close() {}
    }

    private fun field() = rule.onNodeWithContentDescription("Note Markdown")
    private fun text() = field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    /** The labels of the menu shown now, its choices only. */
    private fun items(): List<TextContextMenuItem> {
        rule.waitForIdle()
        val menu = toolbar.shown
        assertNotNull("the menu is shown", menu)
        return menu!!.data().components.filterIsInstance<TextContextMenuItem>()
    }

    @Test fun wordsSelectedAreMadeBoldFromTheMenuOverThem() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Thesis", "Paragraph of the thesis notes.\nAnother line."))
        data.cursors.kept[note.id] = NoteCursor(0)
        rule.setContent {
            CompositionLocalProvider(LocalTextContextMenuToolbarProvider provides toolbar) {
                NoteDetailScreen(data, note.id, Toaster(), onBack = {})
            }
        }
        rule.startWriting()
        rule.waitForIdle()
        // held on the first word: it is selected, and the menu comes over it
        field().performTouchInput {
            down(Offset(60f, 20f))
            advanceEventTime(800)
            up()
        }
        val labels = items().map { it.label }
        assertTrue("the styles in the menu: $labels", labels.containsAll(SelectionStyles.map { it.second }))
        assertTrue("after the phone's own choices: $labels", labels.indexOf("Bold") > 0)
        items().first { it.label == "Bold" }.onClick.invoke(closed)
        rule.waitForIdle()
        assertEquals("**Paragraph** of the thesis notes.\nAnother line.", text())
        // a cursor alone: no styles in its menu
        field().performTextInputSelection(TextRange(5))
        rule.waitForIdle()
        toolbar.shown?.let { menu ->
            val left = menu.data().components.filterIsInstance<TextContextMenuItem>().map { it.label }
            assertTrue("no styles for a cursor: $left", "Bold" !in left)
        }
    }
}
