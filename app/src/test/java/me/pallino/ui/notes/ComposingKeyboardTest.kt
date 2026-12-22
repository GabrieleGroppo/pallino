package me.pallino.ui.notes

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A note written with a phone's keyboard, which composes: each word is put anew at every letter, underlined, and settled
 * with the space after it. The other tests type whole letters, as keys do; here it goes through the keyboard's own
 * connection to the text (the web's "a keyboard that composes", note-stress.spec.ts and tables.spec.ts).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ComposingKeyboardTest {
    @get:Rule val rule = createComposeRule()

    /** The keyboard on the field that has it. */
    private inner class Keyboard(private val page: NotePage) {
        private var on: String? = null
        private var connection: InputConnection? = null

        private fun edit(change: InputConnection.() -> Unit) {
            rule.runOnUiThread {
                // another field, another connection, as Android makes
                if (connection == null || on != page.writtenIn) {
                    val view = (page.editor.fetchSemanticsNode().root as ViewRootForTest).view
                    connection = checkNotNull(view.onCreateInputConnection(EditorInfo())) { "no field has the keyboard" }
                    on = page.writtenIn
                }
                connection!!.apply { beginBatchEdit(); change(); endBatchEdit() }
            }
            rule.waitForIdle()
        }

        /** [word] letter by letter, still being written. */
        fun write(word: String) = apply { for (n in 1..word.length) edit { setComposingText(word.take(n), 1) } }

        /** The words of [text], each settled by the space after it, corrected as [corrected] says; Enter for a new line. */
        fun type(text: String, corrected: Map<String, String> = emptyMap()) = apply {
            var word = ""
            fun settle(with: String) {
                val last = corrected[word] ?: word
                edit { if (last.isNotEmpty()) commitText(last, 1); if (with.isNotEmpty()) commitText(with, 1) }
                word = ""
            }
            for (c in text) if (c.isLetterOrDigit()) { word += c; edit { setComposingText(word, 1) } } else settle(c.toString())
            settle("")
        }

        /** Backspace while a word is being written, and after. */
        fun back(word: String) = apply { for (n in word.length - 1 downTo 0) edit { setComposingText(word.take(n), 1) } }
        fun delete() = apply { edit { finishComposingText(); deleteSurroundingText(1, 0) } }
        fun compose(vararg steps: String, settled: String) = apply { steps.forEach { edit { setComposingText(it, 1) } }; edit { commitText(settled, 1) } }
    }

    @Test fun wordsListsAndFormulasAreWritten() {
        val page = NotePage(rule, "")
        val keyboard = Keyboard(page)
        keyboard.type("Shoping list\n- milk\nbread\n\nThen \$x + y\$ and **bold** for \$5 ", corrected = mapOf("Shoping" to "Shopping"))
        assertEquals("Shopping list\n- milk\n- bread\nThen \$x + y\$ and **bold** for \$5 ", page.text)
        keyboard.type("\n3. three\nfour\n\n> [!TIP] Water\nbring it\n\nOutside\n[ ] ")
        assertTrue(page.text, page.text.endsWith("for \$5 \n3. three\n4. four\n> [!TIP] Water\n> bring it\nOutside\n[ ] "))
        page.saved(page.text)
    }

    @Test fun aWordTakenBackLeavesTheRestAsItWas() {
        val page = NotePage(rule, "1. one\n2. two")
        val keyboard = Keyboard(page)
        keyboard.type("\n").write("thre").back("thre")
        assertEquals("1. one\n2. two\n3. ", page.text)
        keyboard.delete()
        assertEquals("1. one\n2. two\n3.", page.text)
        page.cursor(6)
        keyboard.type("\nand")
        assertEquals("1. one\n2. and\n3. two\n4.", page.text)
    }

    @Test fun anAccentAndJapaneseAreComposedInFormulasListsAndAfterASlash() {
        val page = NotePage(rule, "")
        val keyboard = Keyboard(page)
        keyboard.type("- ").compose("´", settled = "é").compose("k", "か", "かn", "かんj", "かんじ", "漢字", settled = "漢字")
        assertEquals("- é漢字", page.text)
        keyboard.type("\n\n\$").compose("あ", "亜", settled = "亜")
        assertEquals("- é漢字\n\$亜\$", page.text)
        page.press(Key.MoveEnd)
        keyboard.type("\n/")
        assertTrue(page.has("Blocks"))
        // the block looked for while its name is being composed
        keyboard.write("tab")
        assertTrue(page.has("Blocks"))
        page.choose("Table")
        assertEquals("Header, column 1", page.writtenIn)
        assertTrue(page.text, page.text.startsWith("- é漢字\n\$亜\$\n\n| Column | Column |"))
    }

    @Test fun aCellIsWrittenAndEnterGoesDown() {
        val page = NotePage(rule, "| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |", focus = false)
        page.tap("Rome")
        val keyboard = Keyboard(page)
        keyboard.type(" wsa grandd ", corrected = mapOf("wsa" to "was", "grandd" to "grand")).compose("か", "化", settled = "化")
        assertEquals("| City | Days |\n| --- | --- |\n| Rome was grand 化 | 3 |\n| Milan | 1 |", page.text)
        // Enter with a word still being written settles it, and goes to the cell below
        keyboard.write("ok").type("\n")
        assertEquals("Row 2, City", page.writtenIn)
        assertEquals("| City | Days |\n| --- | --- |\n| Rome was grand 化ok | 3 |\n| Milan | 1 |", page.text)
        keyboard.write("o")
        assertEquals("| Milano | 1 |", page.text.lines().last())
    }

    @Test fun fromTheTextIntoACellAndBackEachWordGoesWhereItIsWritten() {
        val page = NotePage(rule, "Before\n\n| City |\n| --- |\n| Rome |\n\nAfter")
        val keyboard = Keyboard(page)
        page.cursorAfter("Before")
        keyboard.write("hand")
        page.tap("Rome")
        keyboard.write("s")
        page.cursorAfter("After")
        keyboard.type("wards")
        assertEquals("Beforehand\n\n| City |\n| --- |\n| Romes |\n\nAfterwards", page.text)
        page.saved(page.text)
    }
}
