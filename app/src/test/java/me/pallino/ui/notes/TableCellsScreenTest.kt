package me.pallino.ui.notes

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.logic.notes.SeededRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A table written in its cells on the note's page: the web's tables.spec.ts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TableCellsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val table = "| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |"
    private val note = "Before\n\n$table\n\nAfter"
    private fun inNote(rows: String) = "Before\n\n$rows\n\nAfter"

    @Test fun aTapPutsTheCursorInACellAndWordsGoThere() {
        val page = NotePage(rule, note, focus = false)
        page.tap("Rome")
        assertEquals("Row 1, City", page.writtenIn)
        page.type("!")
        assertEquals("Rome!".length, page.text.substringAfter("| Rome").indexOf(" ") + 4)
        page.tap("1")
        assertEquals("Row 2, Days", page.writtenIn)
        page.press(Key.MoveEnd).type("0 | x")
        assertEquals(note.replace("Rome", "Rome!").replace("| 1 |", "| 10 \\| x |"), page.text)
        // out of the table, by the text around it
        page.cursorAfter("After").type("!")
        assertEquals("Note Markdown", page.writtenIn)
        assertTrue(page.text.endsWith("After!"))
        assertTrue(page.has("10 | x"))
        page.saved(note.replace("Rome", "Rome!").replace("| 1 |", "| 10 \\| x |") + "!")
        // locked, it is only read
        assertFalse(page.has("Add a row"))
    }

    @Test fun aTablePutInFromSlashIsWrittenAtOnceAndLeftFromItsEmptyLastRow() {
        val page = NotePage(rule, "")
        page.type("/table")
        assertTrue(page.has("Blocks"))
        page.choose("Table")
        assertEquals("Header, column 1", page.writtenIn)
        listOf("City", "Days", "Rome", "3", "Milan", "1").forEach { page.type(it).press(Key.Tab) }
        assertEquals("Row 3, City", page.writtenIn)
        page.press(Key.Enter)
        assertEquals("Note Markdown", page.writtenIn)
        page.type("Then the rest")
        val whole = "| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |\nThen the rest"
        assertEquals(whole, page.text)
        // all of it goes back, and comes again
        var steps = 0
        while (page.text != "/table" && steps < 40) { page.undo(); steps++ }
        assertEquals("/table", page.text)
        repeat(steps) { page.redo() }
        assertEquals(whole, page.text)
    }

    @Test fun enterGoesDownAndMakesARowTabGoesOnBackspaceTakesAnEmptyRow() {
        val page = NotePage(rule, note)
        page.tap("3").press(Key.Enter)
        assertEquals("Row 2, Days", page.writtenIn)
        // the keyboard of a phone writes a line break
        page.type("\n")
        assertEquals(inNote("$table\n|  |  |"), page.text)
        assertEquals("Row 3, Days", page.writtenIn)
        page.type("5")
        assertEquals(inNote("$table\n|  | 5 |"), page.text)
        page.press(Key.Tab, with = Key.ShiftLeft).press(Key.Tab, with = Key.ShiftLeft)
        assertEquals("Row 2, Days", page.writtenIn)
        // Tab has selected the words: what is typed takes their place
        page.press(Key.Tab).press(Key.Tab).press(Key.Backspace).press(Key.Tab, with = Key.ShiftLeft).press(Key.Backspace)
        assertEquals(note, page.text)
        assertEquals("Row 2, Days", page.writtenIn)
    }

    @Test fun theArrowsGoInATableThroughItsCellsAndOut() {
        val page = NotePage(rule, note)
        page.cursor(note.indexOf("City")).type("A")
        assertEquals("Header, column 1", page.writtenIn)
        page.press(Key.DirectionDown)
        assertEquals("Row 1, ACity", page.writtenIn)
        page.press(Key.DirectionDown).press(Key.MoveEnd).press(Key.DirectionRight).type("B")
        assertEquals(note.replace("City", "ACity").replace("| 1 |", "| B1 |"), page.text)
        page.press(Key.DirectionDown)
        assertEquals("Note Markdown", page.writtenIn)
        page.type("C")
        assertEquals(note.replace("City", "ACity").replace("| 1 |\n", "| B1 |\nC"), page.text)
        // Backspace after it goes in its last cell, never breaking it
        page.press(Key.Backspace)
        page.press(Key.Backspace)
        assertEquals("Row 2, Days", page.writtenIn)
        assertEquals(note.replace("City", "ACity").replace("| 1 |", "| B1 |"), page.text)
    }

    @Test fun rowsAndColumnsComeGoAndMoveEachAStepToUndo() {
        val page = NotePage(rule, note)
        val steps = mutableListOf(note)
        fun choose(handle: String, item: String, rows: String) {
            page.tap(handle).tap(item)
            steps += inNote(rows)
            assertEquals(steps.last(), page.text)
        }
        page.tap("Rome")
        choose("Row: row 1", "Insert row below", "| City | Days |\n| --- | --- |\n| Rome | 3 |\n|  |  |\n| Milan | 1 |")
        assertEquals("Row 2, City", page.writtenIn)
        choose("Row: row 2", "Delete row", table)
        choose("Column: City", "Insert column right", "| City |  | Days |\n| --- | --- | --- |\n| Rome |  | 3 |\n| Milan |  | 1 |")
        choose("Column: column 2", "Delete column", table)
        choose("Column: Days", "Right", "| City | Days |\n| --- | --: |\n| Rome | 3 |\n| Milan | 1 |")
        choose("Column: Days", "Move column left", "| Days | City |\n| --: | --- |\n| 3 | Rome |\n| 1 | Milan |")
        page.tap("Add a row")
        steps += inNote("| Days | City |\n| --: | --- |\n| 3 | Rome |\n| 1 | Milan |\n|  |  |")
        assertEquals(steps.last(), page.text)
        choose("Row: row 3", "Move row up", "| Days | City |\n| --: | --- |\n| 3 | Rome |\n|  |  |\n| 1 | Milan |")
        page.tap("Row: row 2").tap("Delete table")
        assertEquals("Before\n\n\n\nAfter", page.text)
        assertEquals("Note Markdown", page.writtenIn)
        steps.reversed().forEach { page.undo(); assertEquals(it, page.text) }
    }

    @Test fun aSlashInACellIsASlashAndTheBarMarksItsWords() {
        val page = NotePage(rule, note)
        page.tap("Rome").type(" /")
        assertFalse(page.has("Blocks"))
        assertEquals(note.replace("Rome", "Rome /"), page.text)
        page.tap("Milan")
        val at = page.text.indexOf("Milan")
        page.press(Key.A, with = Key.CtrlLeft)
        page.bar("Bold")
        assertEquals("**Milan**", page.text.substring(at, at + 9))
        assertEquals("Row 2, City", page.writtenIn)
        // a line stays a row, a block goes under the table
        page.bar("Heading", "Heading 1")
        assertTrue("| **Milan** | 1 |" in page.text)
        page.bar("More formatting", "Code block")
        assertTrue(page.text, "| **Milan** | 1 |\n\n```\n\n```\n\nAfter" in page.text)
        assertEquals("Note Markdown", page.writtenIn)
    }

    @Test fun aSpreadsheetIsPastedOverTheCellsAndWordsInTheCell() {
        val page = NotePage(rule, note)
        page.tap("1").press(Key.MoveEnd).paste("2\tNorth\n9\tSouth\n")
        assertEquals(inNote("| City | Days |  |\n| --- | --- | --- |\n| Rome | 3 |  |\n| Milan | 2 | North |\n|  | 9 | South |"), page.text)
        page.press(Key.MoveEnd).paste("two\nlines")
        assertTrue(page.text, "| 9 | Southtwo lines |" in page.text)
    }

    @Test fun aTableTypedByHandStaysItsMarkdownUntilItIsLeft() {
        val page = NotePage(rule, "")
        page.type("| a | b |\n| - | - |")
        assertEquals("| a | b |\n| - | - |", page.shown)
        assertFalse(page.has("Table") && page.has("Header, column 1"))
        page.type("\n| 1 | 2 |")
        assertEquals("| a | b |\n| - | - |\n| 1 | 2 |", page.shown)
        assertEquals("Note Markdown", page.writtenIn)
        page.type("\n\nend")
        assertFalse("|" in page.shown)
        // one pasted is drawn, and one can be written as Markdown again
        page.tap("1").tap("Row: row 1").tap("Write as Markdown")
        assertEquals("Note Markdown", page.writtenIn)
        assertTrue("| 1 | 2 |" in page.shown)
        page.cursorAfter("end")
        assertFalse("|" in page.shown)
    }

    @Test fun aNoteThatIsOnlyATableIsWrittenOverAndUnderIt() {
        val page = NotePage(rule, table)
        page.tap("City").press(Key.DirectionUp).type("Over")
        assertEquals("Over\n$table", page.text)
        page.tap("Milan").press(Key.DirectionDown).type("Under")
        assertEquals("Over\n$table\nUnder", page.text)
    }

    private val pieces = listOf("word", " ", "è", "$", "\$x\$", "|", "/", "**", "*", "`", "\\", "[", "==", "- ", "# ", "```", "$$", "a b")
    private val keys = listOf(
        Key.Enter to null, Key.Enter to null, Key.Tab to null, Key.Tab to null, Key.Tab to Key.ShiftLeft, Key.Backspace to null, Key.Backspace to null,
        Key.Delete to null, Key.DirectionLeft to null, Key.DirectionRight to null, Key.DirectionUp to null, Key.DirectionDown to null, Key.MoveHome to null,
        Key.MoveEnd to null, Key.DirectionLeft to Key.ShiftLeft, Key.B to Key.CtrlLeft, Key.I to Key.CtrlLeft, Key.Z to Key.CtrlLeft, Key.Z to Key.CtrlLeft,
        Key.Y to Key.CtrlLeft,
    )

    private val choices = listOf(
        "Insert column left", "Insert column right", "Move column left", "Move column right", "Delete column", "Insert row above", "Insert row below",
        "Move row up", "Move row down", "Delete row", "Left", "Center", "Right",
    )

    private fun handle(n: SemanticsNode): String? =
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.takeIf { it.startsWith("Row: ") || it.startsWith("Column: ") || it == "Add a row" }

    /** Keys and taps at random in a table: the keyboard is never lost, and the table drawn is always the one written. */
    private fun atRandom(seed: Int) {
        val page = NotePage(rule, note, focus = false)
        page.tap("Rome")
        val pick = SeededRandom(seed.toLong())
        val done = mutableListOf<String>()
        repeat(130) {
            val does = pick(10)
            if (does < 5) pieces[pick(pieces.size)].let { done += it; page.type(it) }
            else if (does < 8) keys[pick(keys.size)].let { (key, with) ->
                done += "$with $key"
                if (page.has("Blocks")) page.press(Key.Escape)
                page.press(key, with = with)
            } else {
                if (page.has("Blocks")) page.press(Key.Escape)
                // a handle of the row or the column written, and a choice of its menu
                val tools = rule.onAllNodes(SemanticsMatcher("a handle") { n -> handle(n) != null }).fetchSemanticsNodes().mapNotNull(::handle)
                if (tools.isNotEmpty()) {
                    val tool = tools[pick(tools.size)]
                    done += tool
                    page.tap(tool)
                    val choices = choices.filter { page.has(it) }
                    if (choices.isNotEmpty()) choices[pick(choices.size)].let { c -> done += c; page.tap(c) }
                }
            }
            val why = "after ${done.takeLast(8)}, in ${page.text}"
            assertTrue("the keyboard is lost $why", page.writtenIn != null)
            if (page.writtenIn != "Note Markdown") {
                // the cursor is in a table of the text, all its rows as wide as its header
                val lines = page.text.substring(0, page.selection.min.coerceAtMost(page.text.length)).count { it == '\n' }
                val all = page.text.lines()
                assertTrue("no table at line $lines $why", '|' in all[lines])
            }
        }
        if (page.has("Blocks")) page.press(Key.Escape)
        fun all(key: Key) {
            var last: String? = null
            while (last != page.text) { last = page.text; page.press(key, with = Key.CtrlLeft) }
        }
        // the last keys may have been Ctrl Z
        all(Key.Y)
        val written = page.text
        all(Key.Z)
        assertEquals(note, page.text)
        all(Key.Y)
        assertEquals("as written, after ${done.takeLast(8)}", written, page.text)
    }

    @Test fun keysAndTapsAtRandomSeed1() = atRandom(1)
    @Test fun keysAndTapsAtRandomSeed2() = atRandom(2)
    @Test fun keysAndTapsAtRandomSeed3() = atRandom(3)
}
