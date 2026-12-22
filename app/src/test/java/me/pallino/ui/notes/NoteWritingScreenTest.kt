package me.pallino.ui.notes

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import me.pallino.logic.notes.SeededRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Writing a note as one does, looking for what goes wrong: whole texts typed a key at a time, each in Live and in
 * Markdown, and keys at random, the same ones each time, after which the text is saved as it is shown and Undo takes
 * back all of it. The web's note-writing.spec.ts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteWritingScreenTest {
    @get:Rule val rule = createComposeRule()

    /** What is typed ("\n" is Enter), and the text it makes when it isn't the same. */
    private val texts: List<Pair<String, String?>> = listOf(
        "Perché così? È già l’ora: “sì”, 50% & più… 🙂 [x] (y) {z} <b> #tag @nobody a_b_c 2*3*4 ~x = y" to null,
        "and/or 12/05/2026 1/2 km/h /usr/local/bin https://pallino.app/a/b?c=d#e // comment a / b" to null,
        "It costs $5 today.\nFrom $5 to $10, or $1,000.50.\nJust $7\nUS$ 8 and \\$9" to null,
        "So \$x^2\$, \$\\frac{a}{b}\$ and (\$\\alpha\$). Then \$\$E = mc^2\$\$ there, $2 + 3$ and $2x$ too." to null,
        "Before\n\n\$\$\\sum_{i=0}^n i" to "Before\n\n\$\$\n\\sum_{i=0}^n i\n\$\$\n",
        "`echo \$HOME` and `\$x`\n```sh\necho \$PATH /bin $1" to null,
        "**bold** *it* _under_ ~~no~~ ==high== `code` [link](https://x.y) ![](z)" to null,
        "- one\ntwo\n\nout" to "- one\n- two\nout",
        "- [ ] one\ntwo /x\n\nout" to "- [ ] one\n- [ ] two /x\nout",
        "1. one\ntwo\nthree \$x\$\n\nout" to "1. one\n2. two\n3. three \$x\$\nout",
        "> one $5\ntwo" to "> one $5\n> two",
        "# One\n## Two \$x\$\ntext\n### Three\n---\ntext" to null,
        "| a | b |\n| --- | --- |\n| \$x\$ | 1/2 |" to null,
        "a\n\n\nb\n\nc" to null,
    )

    private fun typedIsWritten(markdown: Boolean) {
        val page = NotePage(rule, "")
        if (markdown) page.markdownMode()
        val callout = "> [!TIP] Plan\nmilk\ntea\n\nout" to "> [!TIP] Plan\n> milk\n> tea\nout"
        (if (markdown) texts else texts + callout).forEach { (typed, made) ->
            page.replace("").type(typed)
            assertEquals(made ?: typed, page.text)
            page.press(Key.Z, with = Key.CtrlLeft).press(Key.Y, with = Key.CtrlLeft)
            assertEquals(made ?: typed, page.text)
        }
    }

    @Test fun whatIsTypedIsWhatIsWrittenInLive() = typedIsWritten(markdown = false)
    @Test fun whatIsTypedIsWhatIsWrittenInMarkdown() = typedIsWritten(markdown = true)

    private val pieces = listOf(
        "word", " ", " ", "è", "$", "$$", "\$x\$", "$5 ", "/", "/h", " /tab", "**", "*", "_", "`", "```", "- ", "- [ ] ", "1. ", "> ", "> [!NOTE]",
        "# ", "| a | b |", "\n| - | - |\n", "---", "\\", "(", "[", "==", "https://a.b/c",
    )
    private val keys = listOf(
        Key.Enter to null, Key.Enter to null, Key.Backspace to null, Key.Backspace to null, Key.Backspace to null, Key.Delete to null, Key.Tab to null,
        Key.DirectionLeft to null, Key.DirectionRight to null, Key.DirectionUp to null, Key.DirectionDown to null, Key.MoveHome to null, Key.MoveEnd to null,
        Key.Escape to null, Key.DirectionLeft to Key.ShiftLeft, Key.DirectionUp to Key.ShiftLeft, Key.B to Key.CtrlLeft, Key.I to Key.CtrlLeft,
        Key.Z to Key.CtrlLeft, Key.Y to Key.CtrlLeft,
    )

    private fun atRandom(seed: Int, markdown: Boolean) {
        val page = NotePage(rule, "")
        if (markdown) page.markdownMode()
        page.replace("")
        val pick = SeededRandom(seed.toLong())
        val done = mutableListOf<String>()
        repeat(160) {
            val i = pick(5)
            if (i < 3) pieces[pick(pieces.size)].let { p -> done += p; page.type(p) }
            else keys[pick(keys.size)].let { (key, with) ->
                done += "$key"
                // a choice that leaves the text is tested apart
                if ((key == Key.Enter || key == Key.Tab) && page.has("Blocks")) page.press(Key.Escape)
                page.press(key, with = with)
            }
            assertTrue("the keyboard is in the text after ${done.takeLast(8)}", page.writtenIn != null)
            page.asLive(markdown, done)
        }
        val written = page.text
        page.saved(written)
    }

    /** What is drawn is the text's: every place of one is a place of the other. */
    private fun NotePage.asLive(markdown: Boolean, done: List<String>) {
        if (markdown) assertEquals("after ${done.takeLast(8)}", text, shown)
        else assertTrue("after ${done.takeLast(8)}", selection.max <= text.length)
    }

    @Test fun keysAtRandomInLiveSeed1() = atRandom(1, markdown = false)
    @Test fun keysAtRandomInLiveSeed2() = atRandom(2, markdown = false)
    @Test fun keysAtRandomInLiveSeed4() = atRandom(4, markdown = false)
    @Test fun keysAtRandomInLiveSeed5() = atRandom(5, markdown = false)
    @Test fun keysAtRandomInMarkdownSeed3() = atRandom(3, markdown = true)

    private fun allGoesAndComesBack(seed: Int) {
        val page = NotePage(rule, "The passport")
        page.replace("")
        val pick = SeededRandom(seed * 1000L)
        repeat(60) { page.type(pieces[pick(pieces.size)] + if (pick(4) == 0) "\n" else "") }
        page.press(Key.Escape)
        val written = page.text
        fun all(key: Key) {
            var last: String? = null
            while (last != page.text) { last = page.text; page.press(key, with = Key.CtrlLeft) }
        }
        all(Key.Z)
        assertEquals("The passport", page.text)
        all(Key.Y)
        assertEquals(written, page.text)
    }

    @Test fun allOfItGoesByUndoAndComesBackSeed1() = allGoesAndComesBack(1)
    @Test fun allOfItGoesByUndoAndComesBackSeed2() = allGoesAndComesBack(2)

    @Test fun liveMarkdownAndTheLockChangedWhileWritingLoseNothing() {
        val page = NotePage(rule, "One **two** three")
        page.cursorAfter("two").type("X")
        page.markdownMode()
        assertEquals("One **twoX** three", page.shown)
        assertEquals(TextRange("One **twoX".length), page.selection)
        page.type("Y")
        page.liveMode()
        assertEquals("One **twoXY** three", page.text)
        page.undo().undo()
        assertEquals("One **two** three", page.text)
    }
}
