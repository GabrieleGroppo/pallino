package com.gabriele.pallino.ui

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.NoteId
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteShortcutsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun insertsTemplateBodyAtCursorWithoutTitleAndPreservesFollowingText() {
        val snippet = Note(NoteId("1"), sid(0), "Event", "**Evento**\n- 📍 %luogo%", type = NoteType.Template)
        var value by mutableStateOf(TextFieldValue("Before @ev after", TextRange(10)))
        rule.setContent { NoteShortcuts(value, listOf(snippet)) { value = it } }
        rule.onNodeWithText("@event · Event").performClick()
        assertEquals("Before **Evento**\n- 📍 %luogo% after", value.text)
        assertEquals("Before **Evento**\n- 📍 %luogo%".length, value.selection.start)
    }

    @Test fun matchesTemplateTitlesAndAvoidsOverridingBuiltIns() {
        assertEquals("riunione-team", templateShortcut("Riunione team"))
        val templates = listOf(Note(NoteId("1"), sid(0), "date", "body", type = NoteType.Template))
        var value by mutableStateOf(TextFieldValue("@date", TextRange(5)))
        rule.setContent { NoteShortcuts(value, templates) { value = it } }
        rule.onAllNodesWithText("@date · date").assertCountEquals(0)
        rule.onNodeWithText("@date").assertExists()
    }
}
