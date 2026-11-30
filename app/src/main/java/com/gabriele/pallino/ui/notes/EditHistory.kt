package com.gabriele.pallino.ui.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue

/**
 * What a note's text was while it was written, for Undo and Redo on the bar over the keyboard. Typing is one step up to
 * a pause ([pauseMillis]) or a new line; a command of the bar is a step of its own. Only the text counts: moving the
 * cursor is no step. It lasts while the note is being written.
 */
@Stable
internal class EditHistory(
    private val limit: Int = 200,
    private val pauseMillis: Long = 1_000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val back = ArrayDeque<TextFieldValue>()
    private val forward = ArrayDeque<TextFieldValue>()
    private var typing = false
    private var lastAt = 0L

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    /** [before] became [after]: by typing, or by a command of its own ([step]). */
    fun changed(before: TextFieldValue, after: TextFieldValue, step: Boolean = false) {
        if (before.text == after.text) return
        val at = now()
        val newLine = after.text.length > before.text.length && after.text.getOrNull(after.selection.start - 1) == '\n'
        val goesOn = !step && typing && at - lastAt < pauseMillis && !newLine
        if (!goesOn) {
            back.addLast(before)
            if (back.size > limit) back.removeFirst()
        }
        forward.clear()
        typing = !step
        lastAt = at
        update()
    }

    /** The text before the last step, with [current] kept for Redo; null when there is none. */
    fun undo(current: TextFieldValue): TextFieldValue? = move(back, forward, current)

    /** The text Undo went back from, with [current] kept for Undo; null when there is none. */
    fun redo(current: TextFieldValue): TextFieldValue? = move(forward, back, current)

    fun clear() {
        back.clear()
        forward.clear()
        typing = false
        update()
    }

    private fun move(from: ArrayDeque<TextFieldValue>, to: ArrayDeque<TextFieldValue>, current: TextFieldValue): TextFieldValue? {
        val v = from.removeLastOrNull() ?: return null
        to.addLast(current)
        typing = false
        update()
        return v
    }

    private fun update() {
        canUndo = back.isNotEmpty()
        canRedo = forward.isNotEmpty()
    }
}
