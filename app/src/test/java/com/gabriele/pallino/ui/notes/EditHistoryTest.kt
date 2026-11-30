package com.gabriele.pallino.ui.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo and Redo while a note is written. */
class EditHistoryTest {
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
