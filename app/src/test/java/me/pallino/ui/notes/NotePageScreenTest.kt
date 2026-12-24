package me.pallino.ui.notes

import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.TestData
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
import me.pallino.ui.lockNote
import me.pallino.ui.startWriting
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** A note's page: all for its text when nothing is selected, its pictures made narrower in it, "/" for its blocks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotePageScreenTest {
    @get:Rule val rule = createComposeRule()

    private val picture = "![Sea](img/${"ab".repeat(32)}.webp)"

    private fun written() = rule.onNodeWithContentDescription("Note").fetchSemanticsNode().config[SemanticsProperties.InputText].text

    private val data = TestData()
    private var wentBack = false

    private fun open(body: String): NoteId {
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Trip", body))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = { wentBack = true }) }
        rule.waitForIdle()
        return note.id
    }

    @Test fun theNoteHasProjectsLinkedTasksALockAndAShortMenu() {
        open("Buy milk\n\n- one\n- two")
        listOf("Formatting", "AI: extract tasks, merge", "Bold").forEach { rule.onAllNodesWithContentDescription(it).assertCountEquals(0) }
        rule.onNodeWithContentDescription("Linked tasks").assertIsDisplayed()
        // its name isn't on its page: it is what a list calls it
        rule.onAllNodesWithText("Trip").assertCountEquals(0)
        rule.onNodeWithContentDescription("Project: none", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("More").performClick()
        listOf("Order the lists", "Find tasks in it", "Share", "Print or PDF", "Delete").forEach { rule.onNodeWithText(it).assertExists() }
        listOf("Rename", "Undo", "Add a picture", "Merge", "Save as template", "rchive").forEach { rule.onAllNodesWithText(it, substring = true).assertCountEquals(0) }
        rule.onAllNodesWithText("allino", substring = true).assertCountEquals(0)
        rule.onNodeWithText("Delete").performClick()
        assertTrue(wentBack)
    }

    @Test fun theProjectAndTheSpaceOfANoteAreChosenOnItsPage() {
        data.store.addSpace("Shop", 2)
        val (here, there) = data.store.spaces
        listOf("Alpha", "Beta").forEach { data.store.addProject(here.id, it) }
        val id = open("Buy milk")
        val task = data.store.addTask(Task(TaskId.new(), here.id, "Oat milk", noteId = id))
        fun choose(from: String, what: String) {
            rule.onNodeWithContentDescription("Project: $from").performClick()
            rule.onNode(hasText(what) and hasClickAction()).performClick()
        }
        choose("none, in ${here.name}", "#Alpha")
        // one in place of the other
        choose("#Alpha, in ${here.name}", "#Beta")
        choose("#Beta, in ${here.name}", "No project")
        choose("none, in ${here.name}", "#Beta")
        rule.onNodeWithContentDescription("Project: #Beta, in ${here.name}").assertExists()
        choose("#Beta, in ${here.name}", there.name)
        rule.onNodeWithContentDescription("Project: none, in ${there.name}").assertExists()
        assertEquals(Triple(there.id, null, "Buy milk"), data.store.note(id)!!.let { Triple(it.space, it.projectId, it.body) })
        assertEquals(there.id to id, data.store.task(task.id)!!.let { it.space to it.noteId })
    }

    /** The page's text and the field's part for a frame when the text changes from elsewhere: a key typed then keeps both. */
    @Test fun aKeyTypedAsAChangeComesInKeepsBoth() {
        var text by mutableStateOf(TextFieldValue("First\n\nSecond", TextRange(13)))
        rule.setContent {
            NoteWritingField(text, { text = it }, TextStyle(fontSize = 16.sp, lineHeight = 24.sp), Color.Black, placeholder = "", placeholderColor = Color.Gray, description = "Note", current = { text })
        }
        val field = rule.onNodeWithContentDescription("Note")
        field.performClick()
        field.performTextInputSelection(TextRange(13))
        field.performTextInput("1")
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { text = text.become("First, from the phone\n\nSecond1") }
        // no frame between the two: the field still has the text of before
        field.performTextInput("2")
        field.performTextInput("3")
        assertEquals("First, from the phone\n\nSecond123", text.text)
        assertEquals(TextRange(text.text.length), text.selection)
        rule.mainClock.autoAdvance = true
        field.performTextInput("4")
        assertEquals("First, from the phone\n\nSecond1234", written())
    }

    @Test fun aChangeThatComesWaitsForAPauseInTyping() {
        val id = open("First\n\nSecond")
        val field = rule.onNodeWithContentDescription("Note")
        rule.startWriting()
        field.performTextInputSelection(TextRange(written().length))
        field.performTextInput("!")
        rule.mainClock.autoAdvance = false
        val was = data.store.note(id)!!.copy(body = "First\n\nSecond")
        runBlocking { data.container.notes.update(was.copy(body = "First, from the phone\n\nSecond"), was) }
        repeat(12) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeBy(TYPING_PAUSE_MS / 2)
            assertEquals("First\n\nSecond!" + "k".repeat(it), written())
            field.performTextInput("k")
        }
        rule.mainClock.autoAdvance = true
        rule.waitUntil(5_000) { written() == "First, from the phone\n\nSecond!" + "k".repeat(12) }
    }

    @Test fun lockedBeforeThePauseTheNoteShowsTheChangeToo() {
        val id = open("First\n\nSecond")
        val field = rule.onNodeWithContentDescription("Note")
        rule.startWriting()
        field.performTextInputSelection(TextRange(written().length))
        field.performTextInput("!")
        val was = data.store.note(id)!!.copy(body = "First\n\nSecond")
        rule.mainClock.autoAdvance = false
        runBlocking { data.container.notes.update(was.copy(body = "First, from the phone\n\nSecond"), was) }
        // saved with the change in it, and the page still to take it in: nothing more comes to say so
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idleFor(SAVE_PAUSE_MS, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeByFrame()
        }
        assertEquals("First, from the phone\n\nSecond!", data.store.note(id)!!.body)
        assertEquals("First\n\nSecond!", written())
        rule.lockNote()
        rule.mainClock.autoAdvance = true
        rule.waitUntil(5_000) { written() == "First, from the phone\n\nSecond!" }
        rule.waitUntil(5_000) { data.store.note(id)!!.body == "First, from the phone\n\nSecond!" }
    }

    @Test fun aChangeThatComesWhileWritingIsTakenInWhereItIs() {
        val id = open("First\n\nSecond")
        val field = rule.onNodeWithContentDescription("Note")
        rule.startWriting()
        field.performTextInputSelection(TextRange(written().length))
        field.performTextInput("!")
        val was = data.store.note(id)!!.copy(body = "First\n\nSecond")
        runBlocking { data.container.notes.update(was.copy(body = "First, from the phone\n\nSecond"), was) }
        rule.waitUntil(5_000) { "from the phone" in written() }
        field.performTextInput("?")
        assertEquals("First, from the phone\n\nSecond!?", written())
        // the pause after which it is saved doesn't pass by itself here
        shadowOf(Looper.getMainLooper()).idleFor(SAVE_PAUSE_MS * 2, TimeUnit.MILLISECONDS)
        rule.waitUntil(5_000) { data.store.note(id)!!.body == "First, from the phone\n\nSecond!?" }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun tabMovesALineInAndOutAndTheKeyboardStaysInTheText() {
        open("- milk\n- oat")
        val field = rule.onNodeWithContentDescription("Note")
        rule.startWriting()
        field.performTextInputSelection(TextRange(written().length))
        field.performKeyInput { pressKey(Key.Tab) }
        assertEquals("- milk\n  - oat", written())
        field.assertIsFocused()
        field.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        assertEquals("- milk\n- oat", written())
        field.assertIsFocused()
    }

    @Test fun lockedItIsReadAndItsBoxesAreStillTicked() {
        val id = open("Shopping\n\n- [ ] milk")
        rule.lockNote()
        val field = rule.onNodeWithContentDescription("Note")
        field.assertIsDisplayed()
        assertTrue(SemanticsActions.SetText !in field.fetchSemanticsNode().config)
        val bounds = field.fetchSemanticsNode().boundsInRoot
        field.performTouchInput { click(Offset(28.dp.toPx() - bounds.left, height * 5f / 6)) }
        rule.waitForIdle()
        rule.waitUntil(5_000) { data.store.note(id)!!.body == "Shopping\n\n- [x] milk" }
        field.performClick()
        rule.onAllNodesWithContentDescription("Formatting").assertCountEquals(0)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onAllNodesWithText("Order the lists").assertCountEquals(0)
        rule.onNodeWithText("Find tasks in it").assertExists()
        assertEquals("Shopping\n\n- [x] milk", data.store.note(id)!!.body)
    }

    @Test fun anItemOfAListIsMovedInTheText() {
        open("Shopping\n\n- milk\n- bread\n- eggs")
        val field = rule.onNodeWithContentDescription("Note")
        // TalkBack's way, where the cursor is; the finger's is on the item's mark
        rule.startWriting()
        field.performTextInputSelection(TextRange(written().indexOf("eggs") + 1))
        fun act(name: String) = field.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == name }.action()
        rule.runOnIdle { act("Move the list item up") }
        assertEquals("Shopping\n\n- milk\n- eggs\n- bread", written())
        rule.runOnIdle { act("Move the list item up") }
        assertEquals("Shopping\n\n- eggs\n- milk\n- bread", written())
        rule.runOnIdle { act("Move the list item down") }
        assertEquals("Shopping\n\n- milk\n- eggs\n- bread", written())
    }

    @Test fun aPictureTappedIsMadeNarrowerAndDeletedWithUndo() {
        open("$picture\n\nwords")
        rule.onAllNodesWithContentDescription("Picture").assertCountEquals(0)
        rule.onNodeWithContentDescription("Note").performTouchInput { click(Offset(centerX, 200f)) }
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
        val field = rule.onNodeWithContentDescription("Note")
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

    @Config(qualifiers = "w400dp-h900dp-qwerty")
    @Test fun aSlashOffersTheBlocksWhereThereAreKeys() {
        open("")
        rule.startWriting()
        rule.onNodeWithContentDescription("Note").performClick()
        rule.onNodeWithContentDescription("Note").performTextInput("/titolo 2")
        rule.onAllNodesWithText("Heading 1").assertCountEquals(0)
        rule.onNodeWithText("Heading 2").performClick()
        assertEquals("## ", written())
        rule.onAllNodesWithContentDescription("Blocks").assertCountEquals(0)
    }
}
