package me.pallino.ui.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo and Redo while a note is written. */
class EditHistoryTest {
    /** A change that came from elsewhere is no step: Undo and Redo go back and forth with it in. */
    @Test fun aChangeMadeElsewhereStaysThroughUndoAndRedo() {
        val h = EditHistory(now = { 0L })
        fun v(t: String) = TextFieldValue(t, TextRange(t.length))
        h.changed(v("One\n\nTwo"), v("One\n\nTwo!"), step = true)
        h.joined("One\n\nTwo!", "One, there\n\nTwo!")
        h.changed(v("One, there\n\nTwo!"), v("One, there\n\nTwo!?"), step = true)
        val once = h.undo(v("One, there\n\nTwo!?"))!!
        assertEquals("One, there\n\nTwo!", once.text)
        val twice = h.undo(once)!!
        assertEquals("One, there\n\nTwo", twice.text)
        assertEquals(twice.text.length, twice.selection.end)
        assertEquals("One, there\n\nTwo!", h.redo(twice)!!.text)
    }

    private var clock = 0L
    private val history = EditHistory(pauseMillis = 1_000) { clock }

    private fun v(text: String) = TextFieldValue(text, TextRange(text.length))

    /** [texts] typed one after the other, [gap] milliseconds apart. */
    private fun type(vararg texts: String, gap: Long = 100): TextFieldValue {
        var now = v(texts.first())
        texts.drop(1).forEach { t ->
            clock += gap
            history.changed(now, v(t))
            now = v(t)
        }
        return now
    }

    @Test fun lettersTypedAndTakenBackAtOnceAreNoStep() {
        type("a", "ab")
        clock += 5_000
        val now = type("ab", "abc", "ab")
        // one press of Undo always changes something
        val back = history.undo(now)!!
        assertEquals("a", back.text)
        assertFalse(history.canUndo)
        assertEquals("ab", history.redo(back)!!.text)
    }

    @Test fun typingWithoutAPauseIsOneStep() {
        val now = type("", "a", "ab", "abc")
        assertTrue(history.canUndo)
        assertEquals("", history.undo(now)?.text)
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
    }

    @Test fun aPauseOrANewLineStartsAnotherStep() {
        var now = type("", "a", "ab")
        clock += 2_000
        history.changed(now, v("abc"))
        now = v("abc")
        assertEquals("ab", history.undo(now)?.text)

        history.clear()
        now = type("", "a", "a\n", "a\nb")
        assertEquals("a", history.undo(now)?.text)
    }

    @Test fun aCommandIsAStepOfItsOwnAndRedoGoesForwardAgain() {
        var now = type("", "a", "ab")
        history.changed(now, v("**ab**"), step = true)
        now = v("**ab**")
        val back = history.undo(now)!!
        assertEquals("ab", back.text)
        assertEquals("**ab**", history.redo(back)?.text)
        assertNull(history.redo(now))
    }

    @Test fun movingTheCursorIsNoStepAndANewChangeDropsRedo() {
        history.changed(v("a"), TextFieldValue("a", TextRange(0)))
        assertFalse(history.canUndo)
        val now = type("", "a")
        val back = history.undo(now)!!
        history.changed(back, v("b"))
        assertFalse(history.canRedo)
    }
}
