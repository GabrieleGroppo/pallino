package me.pallino.ui.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.logic.notes.SeededRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is typed in a note is what is written, but for what the editor does by itself: the web's note-writing.spec.ts. */
class NoteTypingTest {
    /** What is typed ("\n" is Enter), and the text it makes when it isn't the same. */
    private val texts = listOf(
        Triple("words with accents and signs", "Perché così? È già l’ora: “sì”, 50% & più… 🙂 [x] (y) {z} <b> #tag @nobody a_b_c 2*3*4 ~x = y", null),
        Triple("slashes that open no list", "and/or 12/05/2026 1/2 km/h /usr/local/bin https://pallino.app/a/b?c=d#e // comment a / b", null),
        Triple("amounts", "It costs $5 today.\nFrom $5 to $10, or $1,000.50.\nJust $7\nUS$ 8 and \\$9", null),
        Triple("formulas in a line", "So \$x^2$, $\\frac{a}{b}$ and ($\\alpha$). Then \$\$E = mc^2\$\$ there, $2 + 3$ and $2x$ too.", null),
        Triple("a formula's block", "Before\n\n$$\\sum_{i=0}^n i", "Before\n\n$$\n\\sum_{i=0}^n i\n$$\n"),
        Triple("\"$\" in code", "`echo \$HOME` and `\$x`\n```sh\necho \$PATH /bin $1", null),
        Triple("bold and the others", "**bold** *it* _under_ ~~no~~ ==high== `code` [link](https://x.y) ![](z)", null),
        Triple("a list that goes on, and ends", "- one\ntwo\n\nout", "- one\n- two\nout"),
        Triple("to-dos", "- [ ] one\ntwo /x\n\nout", "- [ ] one\n- [ ] two /x\nout"),
        Triple("a numbered list", "1. one\ntwo\nthree \$x$\n\nout", "1. one\n2. two\n3. three \$x$\nout"),
        Triple("a quote", "> one $5\ntwo", "> one $5\n> two"),
        Triple("headings", "# One\n## Two \$x$\ntext\n### Three\n---\ntext", null),
        Triple("a table", "| a | b |\n| --- | --- |\n| \$x$ | 1/2 |", null),
        Triple("empty lines", "a\n\n\nb\n\nc", null),
    )

    @Test
    fun whatIsTypedIsWhatIsWritten() {
        for (live in listOf(true, false)) texts.forEach { (name, typed, made) ->
            val t = Typist(live = live).type(typed)
            assertEquals("$name, live $live", made ?: typed, t.text)
        }
    }

    @Test
    fun allOfItGoesByUndoAndComesBackByRedo() {
        for (pause in listOf(true, false)) texts.forEach { (name, typed, made) ->
            val t = Typist().type(typed, pause)
            while (t.undo()) Unit
            assertEquals("$name, undone", "", t.text)
            while (t.redo()) Unit
            assertEquals("$name, done again", made ?: typed, t.text)
        }
    }

    @Test
    fun aDollarClosesItselfAndBackspaceTakesBoth() {
        val t = Typist("Area ")
        assertEquals("Area $|$", t.type("$").shown)
        assertEquals("Area |", t.backspace().shown)
        assertEquals("Area \$x$|", t.type("\$x$").shown)
        // a pair of two, for a formula in the middle of the line
        assertEquals("Area \$x$ $$|$$", t.type(" $$").shown)
        assertEquals("Area \$x$ $|$", t.backspace().shown)
    }

    @Test
    fun twoDollarsOnALineOfTheirOwnAreABlock() {
        val t = Typist("Words\nunder").after("Words").type("\n$$")
        assertEquals("Words\n\n$$\n|\n$$\n\nunder", t.shown)
        assertTrue(t.undo())
        assertEquals("one step", "Words\n$|$\nunder", t.shown)
    }

    @Test
    fun theDollarPutForAnAmountGoesAndTheOnesWrittenStay() {
        assertEquals("It is $5 |", Typist("It is ").type("$5 ").shown)
        assertEquals("It is $5\n|", Typist("It is ").type("$5\n").shown)
        assertEquals("It is $5, |", Typist("It is ").type("$5, ").shown)
        // closed by hand, "$5$" is a formula
        assertEquals("It is $5$ |", Typist("It is ").type("$5$ ").shown)
        // one written before, with the cursor put there
        assertEquals("It is $5 |$", Typist("It is $5$").cursor(8).type(" ").shown)
        // away and back, it was left there
        assertEquals("$5 |$\nx", Typist("\nx").cursor(0).type("$5").cursor(5).cursor(2).type(" ").shown)
    }

    @Test
    fun aDollarInCodeIsOnlyADollar() {
        assertEquals("```\n$|\n```", Typist("```\n\n```").cursor(4).type("$").shown)
        assertEquals("$$\na $|\n$$", Typist("$$\na \n$$").cursor(5).type("$").shown)
    }

    @Test
    fun aMarkTypedOverWordsGoesAroundThem() {
        val t = Typist("buy milk now").select("milk")
        assertEquals("buy *‹milk›* now", t.type("*").shown)
        assertEquals("buy **‹milk›** now", t.type("*").shown)
        assertEquals("buy **==‹milk›==** now", t.type("=").shown)
        t.undo()
        assertEquals("each one a step", "buy **‹milk›** now", t.shown)
        assertEquals("see [‹docs›]", Typist("see docs").select("docs").type("[").shown)
        assertEquals("- `‹one`\n- `two›`", Typist("- one\n- two").select(0, 11).type("`").shown)
        // not a mark, or no words: in their place, as ever
        assertEquals("buy x| now", Typist("buy milk now").select("milk").type("x").shown)
        assertEquals("a*|b", Typist("a  b").select("  ").type("*").shown)
    }

    @Test
    fun enterOnAnEmptyItemLeavesTheListOnTheSameLine() {
        assertEquals("- one\n|", Typist("- one").type("\n\n").shown)
        assertEquals("- [x] one\n|", Typist("- [x] one").type("\n\n").shown)
        // an item under another one, whatever its indent
        assertEquals("- one\n|", Typist("- one\n  - ").type("\n").shown)
        assertEquals("a box with no space after it", "- [ ] one\n|", Typist("- [ ] one\n- [ ]").type("\n").shown)
        assertEquals("right under words", "Words\n|\nmore", Typist("Words\n- \nmore").cursor(8).type("\n").shown)
        // in a quote, the quote stays
        assertEquals("> - one\n> |", Typist("> - one").type("\n\n").shown)
        // what kept the ticked at the bottom goes with the only item
        assertEquals("a\n|", Typist("a\n<!-- pallino: done-last -->\n- [ ] ").type("\n").shown)
        assertEquals("```\n- \n|", Typist("```\n- ").type("\n").shown)
    }

    @Test
    fun leavingAListIsOneStepForUndo() {
        val t = Typist("- one").type("\n")
        t.type("\n")
        assertEquals("- one\n|", t.shown)
        t.undo()
        assertEquals("- one\n- |", t.shown)
    }

    @Test
    fun wordsSplitByEnterKeepAMarkEach() {
        assertEquals("- on\n- |e", Typist("- one").cursor(4).type("\n").shown)
        assertEquals("- \n- |one", Typist("- one").cursor(2).type("\n").shown)
        assertEquals("1. on\n2. |e\n3. two", Typist("1. one\n2. two").cursor(5).type("\n").shown)
        assertEquals("> on\n> |e", Typist("> one").cursor(4).type("\n").shown)
    }

    @Test
    fun aNumberedListCountsOnWhenAnItemComesOrGoes() {
        assertEquals("1. one\n2. x|\n3. two\n4. three", Typist("1. one\n2. two\n3. three").after("one").type("\nx").shown)
        // an item taken out, and the first one: the next counts from its number
        assertEquals("4. one\n5. three", Typist("4. one\n5. two\n6. three").select("5. two\n").paste("").text)
        assertEquals("4. two\n5. three", Typist("4. one\n5. two\n6. three").select("4. one\n").paste("").text)
        // a number written on the first: the others count from it
        assertEquals("7|. one\n8. two\n9. three", Typist("1. one\n2. two\n3. three").select(0, 1).type("7").shown)
        // the items under one of them count apart
        assertEquals("1. a\n   1. b\n2. x\n3. c", Typist("1. a\n   1. b\n2. c").after("b").paste("\n5. x").text)
        // words typed in an item change nothing, whatever the numbers
        assertEquals("1. one!\n1. two", Typist("1. one\n1. two").after("one").type("!").text)
        assertEquals("in code nothing counts", "```\n1. a\n\n1. b\n```", Typist("```\n1. a\n1. b\n```").after("1. a").type("\n").text)
    }

    @Test
    fun aPastedItemRenumbersInOneStep() {
        val t = Typist("4. First\n5. Last").before("5.").paste("9. New\n")
        assertEquals("4. First\n5. New\n6. Last", t.text)
        t.undo()
        assertEquals("4. First\n5. Last", t.text)
    }

    @Test
    fun theKeyboardsWordAndEnterTogetherGoOnWithTheList() {
        val old = TextFieldValue("- teh", TextRange(5), composition = TextRange(2, 5))
        assertEquals("- the\n- ", noteTextTyped(old, TextFieldValue("- the\n", TextRange(6))).text)
        // pasted, a line is a line
        assertEquals("- a\nb\n", noteTextTyped(TextFieldValue("- a\n", TextRange(4)), TextFieldValue("- a\nb\n", TextRange(6))).text)
    }

    @Test
    fun enterInACalloutGoesOnAndLeavesItFromAnEmptyLine() {
        val t = Typist("> [!TIP] Supplies").type("\n")
        assertEquals("> [!TIP] Supplies\n> |", t.shown)
        assertEquals("> [!TIP] Supplies\n> Tea\n> |", t.type("Tea\n").shown)
        // an empty line between: what comes next isn't read as the callout's
        assertEquals("> [!TIP] Supplies\n> Tea\nOutside|", t.type("\nOutside").shown)
        // an empty line in the middle is one of its own
        assertEquals("> [!TIP]\n> \n> |\n> b", Typist("> [!TIP]\n> \n> b").cursor(11).type("\n").shown)
        // a list in it goes on as one
        assertEquals("> [!TIP]\n> - a\n> - |", Typist("> [!TIP]\n> - a").type("\n").shown)
        assertEquals("> [!TIP]\n> - a\n> |", Typist("> [!TIP]\n> - a").type("\n\n").shown)
    }

    @Test
    fun backspaceAndDeleteJoinACalloutsLinesWithTheirMark() {
        assertEquals("> [!TIP]\n> a|b", Typist("> [!TIP]\n> a\n> b").before("b").backspace().shown)
        assertEquals("> [!TIP]\n> a|b", Typist("> [!TIP]\n> a\n> b").after("> a").delete().shown)
        // the first line under the head: only the cursor goes up, the head's line stays its own
        assertEquals("> [!TIP] Tea|\n> x", Typist("> [!TIP] Tea\n> x").before("x").backspace().shown)
        assertEquals("> [!TIP] Tea|\n> x", Typist("> [!TIP] Tea\n> x").after("Tea").delete().shown)
        // a last empty line goes whole
        assertEquals("> [!TIP]\n> a\n|", Typist("> [!TIP]\n> a\n> ").backspace().shown)
        // one with nothing at all goes with its mark
        assertEquals("|", Typist("> [!TIP] ").backspace().shown)
        // as written, in Markdown, a ">" is a character like the others
        assertEquals("> [!TIP]\n> a\n>|b", Typist("> [!TIP]\n> a\n> b", live = false).before("b").backspace().shown)
    }

    @Test
    fun theCursorStaysAfterACalloutsMark() {
        val t = Typist("> [!TIP] Head\n> a\n> b")
        val line = t.text.indexOf("> b")
        assertEquals("a tap by the margin", line + 2, t.cursor(line).value.selection.start)
        assertEquals("back from there, the line above", line - 1, t.cursor(line + 1).value.selection.start)
        // the head's Markdown can be changed
        assertEquals(3, t.cursor(3).value.selection.start)
        // a quote that is no callout is as written
        assertEquals(0, Typist("> a").cursor(0).value.selection.start)
    }

    @Test
    fun linesPastedInACalloutStayInIt() {
        val t = Typist("> [!NOTE]\n> Keep old").select("old").paste("this\nnext\nlast")
        assertEquals("> [!NOTE]\n> Keep this\n> next\n> last", t.text)
        t.undo()
        assertEquals("> [!NOTE]\n> Keep old", t.text)
        assertEquals("a line that has its mark keeps it", "> [!NOTE]\n> a\n> b", Typist("> [!NOTE]\n> ").paste("a\n> b").text)
    }

    @Test
    fun keysAtRandomNeverBreakTheEditor() {
        val pieces = listOf(
            "word", " ", " ", "è", "$", "$$", "\$x$", "$5 ", "/", "/h", " /tab", "**", "*", "_", "`", "```", "- ", "- [ ] ", "1. ", "> ", "> [!NOTE]", "# ",
            "| a | b |", "---", "\\", "(", "[", "==", "https://a.b/c", "\n", "\n", "\n",
        )
        for (seed in 1L..60L) {
            val pick = SeededRandom(seed * 1_000)
            val t = Typist(live = seed % 3 != 0L)
            val done = ArrayList<String>()
            try {
                repeat(350) {
                    when (pick(12)) {
                        in 0..6 -> pieces[pick(pieces.size)].let { p -> done += p; t.type(p, pause = pick(4) == 0) }
                        7 -> { done += "⌫"; t.backspace() }
                        8 -> { done += "⌦"; t.delete() }
                        9 -> { done += "tap"; t.cursor(pick(t.text.length + 1)) }
                        10 -> { done += "select"; t.select(pick(t.text.length + 1), pick(t.text.length + 1)) }
                        else -> { done += "undo"; if (pick(2) == 0) t.undo() else t.redo() }
                    }
                    assertTrue(t.value.selection.max <= t.text.length)
                }
            } catch (e: Throwable) {
                throw AssertionError("seed $seed, after ${done.takeLast(12).joinToString(" · ")}: ${t.shown}", e)
            }
            val written = t.text
            while (t.undo()) Unit
            assertEquals("seed $seed", "", t.text)
            while (t.redo()) Unit
            assertTrue("seed $seed", t.text == written || written.isEmpty() || t.text.isNotEmpty())
        }
    }
}
