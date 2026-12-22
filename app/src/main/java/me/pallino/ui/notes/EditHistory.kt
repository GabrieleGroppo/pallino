package me.pallino.ui.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.logic.notes.mergeText
import me.pallino.logic.notes.placeAfter
import me.pallino.logic.notes.textChanges

/**
 * What a note's text was while it was written, for Undo and Redo on the bar over the keyboard. Typing is one step up to
 * a pause ([pauseMillis]) or a new line; a command of the bar is a step of its own. Only the text counts: moving the
 * cursor is no step. It lasts while the note is being written.
 */
@Stable
internal class EditHistory(
    private val limit: Int = 1_000,
    private val pauseMillis: Long = 1_000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** A text as it was, after the first [joins] of the changes made elsewhere. */
    private class Kept(val value: TextFieldValue, val joins: Int)
    private val back = ArrayDeque<Kept>()
    private val forward = ArrayDeque<Kept>()
    private val joins = ArrayList<Pair<String, String>>()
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
            back.addLast(Kept(before, joins.size))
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

    /**
     * The text took in a change made elsewhere (the sync, another page), that made [from] into [to]: no step, the ones
     * there are go back and come again with it in.
     */
    fun joined(from: String, to: String) {
        joins += from to to
        typing = false
    }

    fun clear() {
        back.clear()
        forward.clear()
        joins.clear()
        typing = false
        update()
    }

    private fun move(from: ArrayDeque<Kept>, to: ArrayDeque<Kept>, current: TextFieldValue): TextFieldValue? {
        var next: TextFieldValue? = null
        while (next == null) {
            val kept = from.removeLastOrNull() ?: break
            // only now, for the one step asked: the changes made elsewhere since
            next = joins.drop(kept.joins).fold(kept.value) { v, (was, now) -> v.become(mergeText(was, v.text, now)) }
                // letters typed and taken back at once: a step that changes nothing is gone past
                .takeIf { it.text != current.text }
        }
        if (next != null) to.addLast(Kept(current, joins.size))
        typing = false
        update()
        return next
    }

    private fun update() {
        canUndo = back.isNotEmpty()
        canRedo = forward.isNotEmpty()
    }
}

/** The text made [next], the cursor where it was among its words. */
internal fun TextFieldValue.become(next: String): TextFieldValue {
    if (next == text) return this
    val changes = textChanges(text, next)
    return TextFieldValue(next, TextRange(placeAfter(changes, selection.start), placeAfter(changes, selection.end)))
}
