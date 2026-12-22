package me.pallino.ui.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Someone who writes in a note's text field a key at a time, as the phone's keyboard tells it: what each key makes of the
 * text goes through [NoteTyping] and is kept by [EditHistory], as on a note's page.
 */
internal class Typist(text: String = "", private val live: Boolean = true) {
    private val typing = NoteTyping()
    private var clock = 0L
    private val history = EditHistory(limit = 100_000, pauseMillis = 1_000) { clock }

    var value = TextFieldValue(text, TextRange(text.length))
        private set
    val text get() = value.text

    /** The text with its cursor or selection shown: "a ‹word›", "a |". */
    val shown: String
        get() = value.selection.let { s ->
            if (s.collapsed) text.substring(0, s.start) + "|" + text.substring(s.start)
            else text.substring(0, s.min) + "‹" + text.substring(s.min, s.max) + "›" + text.substring(s.max)
        }

    private fun put(new: TextFieldValue) {
        val made = typing.typed(value, new, live)
        history.changed(value, made.value, made.step)
        value = made.value
    }

    /** [words] in the place of what is selected, in one go: a paste, or a word of the keyboard. */
    fun paste(words: String) = apply {
        val s = value.selection
        put(TextFieldValue(text.replaceRange(s.min, s.max, words), TextRange(s.min + words.length)))
    }

    /** [words] a key at a time, "\n" being Enter; [pause]: after each one, long enough to be a step of its own. */
    fun type(words: String, pause: Boolean = false) = apply {
        words.forEach {
            if (pause) clock += 2_000
            paste(it.toString())
        }
    }

    fun backspace(times: Int = 1) = apply {
        repeat(times) {
            val s = value.selection
            if (!s.collapsed) paste("")
            else if (s.start > 0) put(TextFieldValue(text.removeRange(s.start - 1, s.start), TextRange(s.start - 1)))
        }
    }

    fun delete() = apply {
        val s = value.selection
        if (!s.collapsed) paste("")
        else if (s.start < text.length) put(TextFieldValue(text.removeRange(s.start, s.start + 1), TextRange(s.start)))
    }

    /** A tap, or an arrow: the cursor at [at]. */
    fun cursor(at: Int) = apply { put(value.copy(selection = TextRange(at.coerceIn(0, text.length)))) }
    fun select(from: Int, to: Int) = apply { put(value.copy(selection = TextRange(from.coerceIn(0, text.length), to.coerceIn(0, text.length)))) }

    /** The cursor before the first [words] of the text, or after them. */
    fun before(words: String) = cursor(text.indexOf(words).also { require(it >= 0) { "no “$words” in: $text" } })
    fun after(words: String) = cursor(text.indexOf(words).also { require(it >= 0) { "no “$words” in: $text" } } + words.length)
    fun select(words: String) = text.indexOf(words).let { select(it, it + words.length) }

    fun undo() = history.undo(value)?.also { value = it } != null
    fun redo() = history.redo(value)?.also { value = it } != null
}
