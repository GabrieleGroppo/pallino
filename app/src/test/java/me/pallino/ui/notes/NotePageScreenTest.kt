package me.pallino.ui.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TestData
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
import me.pallino.ui.startWriting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A note's page: all for its text when nothing is selected, its pictures made narrower in it, "/" for its blocks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotePageScreenTest {
    @get:Rule val rule = createComposeRule()

    private val picture = "![Sea](img/${"ab".repeat(32)}.webp)"

    private fun written() = rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().config[SemanticsProperties.InputText].text

    private fun open(body: String) {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Trip", body))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.waitForIdle()
    }

    @Test fun nothingIsUnderTheTextAndTheMenuHasTheAi() {
        open("Buy milk")
        rule.onAllNodesWithContentDescription("AI: extract tasks, merge").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Formatting").assertCountEquals(0)
        rule.onNodeWithContentDescription("Project: ", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Extract tasks").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("No similar notes").performScrollTo().assertIsDisplayed()
    }

    @Test fun aPictureTappedIsMadeNarrowerAndDeletedWithUndo() {
        open("$picture\n\nwords")
        rule.onAllNodesWithContentDescription("Picture").assertCountEquals(0)
        rule.onNodeWithContentDescription("Note Markdown").performTouchInput { click(Offset(centerX, 200f)) }
        rule.onNodeWithContentDescription("Narrower").performClick()
        assertEquals("$picture <!-- pallino: width=95% -->\n\nwords", written())
        // TalkBack's slider
        rule.onNodeWithContentDescription("Picture width").performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        assertEquals("$picture <!-- pallino: width=50% -->\n\nwords", written())
        rule.onNodeWithContentDescription("Full width").performClick()
        assertEquals("$picture\n\nwords", written())
        rule.onNodeWithContentDescription("Delete the picture").performScrollTo().performClick()
        assertEquals("\nwords", written())
        rule.onAllNodesWithContentDescription("Picture width").assertCountEquals(0)
    }

    @Test fun aHandleDraggedMakesThePictureNarrower() {
        open("$picture\n\nwords")
        val field = rule.onNodeWithContentDescription("Note Markdown")
        field.performTouchInput { click(Offset(centerX, 200f)) }
        val box = rule.onNodeWithContentDescription("Picture width", useUnmergedTree = true).fetchSemanticsNode()
        // a touch counts from the part of the field in sight (the page may be scrolled), the picture is whole
        val seen = field.fetchSemanticsNode().boundsInRoot
        val right = box.positionInRoot.x + box.size.width - seen.left
        val middle = box.positionInRoot.y + box.size.height / 2f - seen.top
        field.performTouchInput {
            down(Offset(right - 4f, middle))
            repeat(5) { moveBy(Offset(-box.size.width / 20f, 0f)) }
            up()
        }
        // a quarter of the page in, on both sides
        val width = Regex("width=(\\d+)%").find(written())!!.groupValues[1].toInt()
        assertTrue("$width", width in 48..52)
    }

    @Test fun aSlashOffersTheBlocks() {
        open("")
        rule.startWriting()
        rule.onNodeWithContentDescription("Note Markdown").performClick()
        rule.onNodeWithContentDescription("Note Markdown").performTextInput("/titolo 2")
        rule.onAllNodesWithText("Heading 1").assertCountEquals(0)
        rule.onNodeWithText("Heading 2").performClick()
        assertEquals("## ", written())
        rule.onAllNodesWithContentDescription("Blocks").assertCountEquals(0)
    }
}
