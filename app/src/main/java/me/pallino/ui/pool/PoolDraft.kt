package me.pallino.ui.pool

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** What is being typed on the pool: kept in its ViewModel, so it outlasts the screen, and followed by it at every key. */
@Stable
class PoolDraft {
    /** The line at the bottom. */
    var line by mutableStateOf(TextFieldValue(""))
    /** What is on it is a note, as it is written on their page; else a task. */
    var isNote by mutableStateOf(false)
    /** The open task, as the line it could be written in. */
    var edit by mutableStateOf(TextFieldValue(""))
}

/** [text] with the cursor at its end: what a tap wrote, to go on from there. */
internal fun written(text: String) = TextFieldValue(text, TextRange(text.length))
