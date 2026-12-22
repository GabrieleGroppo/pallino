package me.pallino.ui.notes

import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What is written rendered on the note's page: its lists without buttons beside them, callouts, code, formulas and
 * pictures changed where they are. The web's editor-stability.spec.ts, note-lists.spec.ts and pictures.spec.ts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class LiveEditorScreenTest {
    @get:Rule val rule = createComposeRule()

    private val sea = "img/" + "0a".repeat(32) + ".webp"

    @Test fun listsHaveNoButtonsBesideThemAndTheirPanelIsInTheBar() {
        val page = NotePage(rule, "- Apples\n- Pears\n\nWords\n\n- [ ] Bread\n- [x] Tea")
        listOf("List", "Edit the list", "1/2", "Manage list").forEach { assertFalse(it, page.has(it)) }
        page.cursorAfter("Bread").bar("Lists", "Manage list")
        assertTrue(page.has("Uncheck all") && page.has("Bread") && page.has("1/2"))
        page.tap("Uncheck all").tap("Done")
        assertEquals("- Apples\n- Pears\n\nWords\n\n- [ ] Bread\n- [ ] Tea", page.text)
        page.undo()
        assertEquals("- Apples\n- Pears\n\nWords\n\n- [ ] Bread\n- [x] Tea", page.text)
        // only where there is a list to arrange
        page.cursorAfter("Words").bar("Lists")
        assertTrue(page.has("To-do list") && !page.has("Manage list"))
    }

    @Test fun checkedToTheBottomKeepsThemThereItsLineOutOfSight() {
        val prefix = (0 until 60).joinToString("\n") { "Section $it\n\n- [ ] Keep this line\n- [x] Already done\n" }
        val page = NotePage(rule, "$prefix\n- [ ] Blue\n- [ ] Green\n- [ ] Red")
        page.cursorAfter("Green").bar("Lists", "Manage list").tap("Checked to the bottom").tap("Done")
        assertFalse("done-last" in page.shown)
        page.cursorAfter("Green").bar("Lists", "Manage list")
        rule.onNodeWithText("Checked to the bottom").assertIsOn()
        page.tap("Blue").tap("Done")
        assertTrue(page.text, page.text.endsWith("- [ ] Green\n- [ ] Red\n- [x] Blue"))
        assertEquals(60, Regex("- \\[ ] Keep this line").findAll(page.text).count())
    }

    @Test fun aPastedItemRenumbersTheListInOneStep() {
        val page = NotePage(rule, "4. First\n5. Last")
        page.cursor("4. First\n".length).paste("9. New\n")
        assertEquals("4. First\n5. New\n6. Last", page.text)
        page.undo()
        assertEquals("4. First\n5. Last", page.text)
    }

    @Test fun enterOnAnEmptyItemEndsTheListOnItsLine() {
        listOf("- ", "1. ", "- [ ] ", "+ ", "* ").let { marks ->
            val page = NotePage(rule, "")
            marks.forEach { mark ->
                page.replace("").type("${mark}Milk\n")
                page.type("   \nFree text")
                assertEquals("${mark}Milk\nFree text", page.text)
            }
        }
    }

    @Test fun aCalloutIsWrittenInItsBox() {
        val page = NotePage(rule, "> [!TIP] Supplies\n> First line\n>\n> Green apples\n\nAfter")
        assertFalse("[!TIP]" in page.cursorAfter("After").shown)
        page.cursorAfter("Green ")
        assertTrue("[!TIP] Supplies" in page.shown)
        page.type("fresh ").cursorAfter("Supplies").type(" for two").cursorAfter("apples").type("\nTea\n\nOutside")
        assertEquals("> [!TIP] Supplies for two\n> First line\n>\n> Green fresh apples\n> Tea\nOutside\n\nAfter", page.text)
        assertFalse("[!TIP]" in page.shown)
        // its kind is words like the others
        val at = page.text.indexOf("TIP")
        page.cursor(at, at + 3).paste("WARNING")
        assertTrue(page.text.startsWith("> [!WARNING] Supplies for two"))
    }

    @Test fun aCalloutClosesAndOpensWithoutChangingTheText() {
        val body = "> [!NOTE]- Plan\n> First\n> Second\n\nAfter"
        val page = NotePage(rule, body)
        page.cursorAfter("After")
        assertFalse("Second" in page.shown)
        page.tap("Open the callout")
        assertTrue("Second" in page.shown)
        // it stays open as what is over it changes
        page.cursor(0).paste("New\n\n").cursorAfter("After")
        assertTrue("Second" in page.shown)
        page.tap("Close the callout")
        assertFalse("Second" in page.shown)
        assertEquals("New\n\n$body", page.text)
        // Enter on a closed one goes on under it
        page.cursorAfter("Plan").type("\nUnder")
        assertEquals("New\n\n> [!NOTE]- Plan\n> First\n> Second\nUnder\n\nAfter", page.text)
    }

    @Test fun codeIsLinesOfTheTextAndIsCopiedWhole() {
        val sample = "> [!NOTE] A sample\n![Sample]($sea)\n- [ ] Example"
        val page = NotePage(rule, "~~~md\n$sample\n~~~\n\nAfter")
        page.cursorAfter("After")
        assertTrue(sample in page.shown)
        assertFalse(page.has("Close the callout"))
        page.cursorAfter("Example").type("s\n- more")
        assertEquals("~~~md\n${sample}s\n- more\n~~~\n\nAfter", page.text)
        page.tap("Copy code")
        assertEquals("~~~md\n${sample}s\n- more\n~~~\n\nAfter", page.text)
    }

    @Test fun aFormulasBlockIsOneAndIsDrawnOnceLeft() {
        val page = NotePage(rule, "")
        page.type("/formula").choose("Formula").type("x^2")
        assertEquals("\$\$\nx^2\n\$\$", page.text.trimEnd())
        assertTrue("x^2" in page.shown)
        page.press(Key.MoveEnd).cursor(page.text.length).type("\nAfter")
        assertFalse("x^2" in page.shown)
        // Backspace after it goes in it, and never breaks it
        page.cursor(page.text.indexOf("\$\$\n", 4) + 3).press(Key.Backspace)
        assertTrue("x^2" in page.shown)
        assertEquals(2, Regex("\\$\\$").findAll(page.text).count())
    }

    @Test fun aPictureIsSelectedWholeAndTypedUnder() {
        val page = NotePage(rule, "Before\n![Sea]($sea)\nAfter")
        val line = "![Sea]($sea)"
        page.cursorAfter("Before\n")
        assertEquals(TextRange(7, 7 + line.length), page.selection)
        assertFalse(sea in page.shown)
        page.press(Key.DirectionDown)
        assertEquals(TextRange("Before\n$line\n".length), page.selection)
        page.cursorAfter("Before\n").type("Under")
        assertEquals("Before\n$line\nUnder\nAfter", page.text)
        page.cursorAfter("Before\n").press(Key.Backspace)
        assertFalse(page.text, sea in page.text)
        page.undo()
        assertEquals("Before\n$line\nUnder\nAfter", page.text)
    }

    @Test fun aPicturesWidthIsWrittenInItAsOneStep() {
        val page = NotePage(rule, "Before\n![Sea]($sea)\nAfter")
        page.cursorAfter("Before\n")
        rule.onNodeWithContentDescription("Width of the picture").performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        rule.waitForIdle()
        assertEquals("Before\n![Sea]($sea) <!-- pallino: width=50% -->\nAfter", page.text)
        page.undo()
        assertEquals("Before\n![Sea]($sea)\nAfter", page.text)
        // two taps on the grip: as wide as the page again
        rule.onNodeWithContentDescription("Width of the picture").performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        rule.waitForIdle()
        assertTrue("width=50%" in page.text)
        rule.onNodeWithContentDescription("Width of the picture").performTouchInput { doubleClick() }
        rule.waitForIdle()
        assertFalse(page.text, "width=" in page.text)
    }

    @Test fun marksShowInTheParagraphWrittenOrSelected() {
        val body = "Some **bold** words\n\nand *more*"
        val page = NotePage(rule, body)
        page.cursorAfter("and ")
        assertEquals("Some bold words\n\nand *more*", page.shown)
        page.cursor(0, 4)
        assertEquals("Some **bold** words\n\nand more", page.shown)
        // over two paragraphs nothing moves
        page.cursor(0, body.length)
        assertEquals("Some **bold** words\n\nand more", page.shown)
    }

    @Test fun tabPutsTheLinesFurtherInAndShiftTabOut() {
        val page = NotePage(rule, "- one\n- two\nwords")
        page.cursorAfter("two").press(Key.Tab)
        assertEquals("- one\n  - two\nwords", page.text)
        page.type("!").press(Key.Tab, with = Key.ShiftLeft)
        assertEquals("- one\n- two!\nwords", page.text)
        // with nothing to take away, the keyboard stays in the text
        page.cursorAfter("words").press(Key.Tab, with = Key.ShiftLeft).type(".")
        assertEquals("- one\n- two!\nwords.", page.text)
    }

    @Test fun aBoxTickedLeavesTheCursorWhereItWas() {
        val page = NotePage(rule, "- [ ] Bread\n- [ ] Tea\n\nWords")
        page.cursorAfter("Words")
        rule.onNodeWithContentDescription("Note Markdown").performClick()
        assertTrue(page.text.endsWith("Words"))
    }

    @Test fun aChangeThatComesWhileWritingIsTakenInWhereItIs() {
        val page = NotePage(rule, "First\n\nSecond")
        page.cursorAfter("Second").type("!")
        val note = page.data.store.note(page.note.id)!!
        runBlocking { page.data.container.notes.update(note.copy(body = "First, from the phone\n\nSecond"), note.copy(body = "First\n\nSecond")) }
        rule.waitUntil(5_000) { "from the phone" in page.text }
        page.type("?")
        assertEquals("First, from the phone\n\nSecond!?", page.text)
        page.undo().undo()
        assertEquals("First, from the phone\n\nSecond", page.text)
        page.saved("First, from the phone\n\nSecond")
    }
}
