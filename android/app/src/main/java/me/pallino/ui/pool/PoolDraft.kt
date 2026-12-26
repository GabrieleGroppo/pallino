package me.pallino.ui.pool

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.data.settings.DayParts
import me.pallino.logic.pool.PoolLine
import java.time.LocalDateTime

/** What is being typed on the pool: kept in its ViewModel, so it outlasts the screen, and followed by it at every key. */
@Stable
class PoolDraft {
    /** The line at the bottom. */
    var line by mutableStateOf(TextFieldValue(""))
    /** A task is being written on the sheet for it, over the line. */
    var adding by mutableStateOf(false)
    /** The open task, as the line it could be written in. */
    var edit by mutableStateOf(TextFieldValue(""))
    /** The spoken task being changed, or null. */
    var card by mutableStateOf<CardDraft?>(null)
}

/** The spoken task [id] being changed: as it was, the line it could have been written in ([before]) and its description, and as they are now. */
data class CardDraft(
    val id: Int, val before: PoolLine, val descBefore: String, private val at: LocalDateTime, val dayParts: DayParts,
    // from their start: the cursor goes where the tap is
    val line: TextFieldValue = TextFieldValue(before.text), val desc: TextFieldValue = TextFieldValue(descBefore),
) {
    /** The line, read as at the moment it was opened. */
    val after: PoolLine by lazy { PoolLine(line.text, at, dayParts) }
}

/** [text] with the cursor at its end: what a tap wrote, to go on from there. */
internal fun written(text: String) = TextFieldValue(text, TextRange(text.length))
