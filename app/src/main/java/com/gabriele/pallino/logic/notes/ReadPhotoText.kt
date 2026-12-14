package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.data.settings.SettingsRepository

// compiled once, not at every call
private val TRAILING_SPACES = Regex("[ \\t]+\n")
private val BLANK_RUNS = Regex("\n{3,}")

/**
 * The text of a photo, for a note: on the phone, or with Gemini when the user chose AI in the cloud in Profile.
 * Shared by the note's page (at the cursor), Notes (a new note) and Add (in the note being written).
 */
class ReadPhotoText(private val settings: SettingsRepository, private val ai: AiProvider?) {
    /** Where a photo goes now: the phone, or the cloud. With AI off it is read on the phone. */
    suspend fun engine(): AiEngine = settings.getSettings().let { it.aiEngine(AiStep.PhotoText) ?: AiEngine.OnDevice(it.localModel) }

    suspend operator fun invoke(photo: String): PhotoReading = when (val read = ai?.readPhoto(engine(), photo) ?: PhotoReading.Unavailable) {
        is PhotoReading.Read -> photoNoteText(read.text).let { if (it.isEmpty()) PhotoReading.NoText else PhotoReading.Read(it) }
        else -> read
    }
}

/** [text] as a note holds it: lines ended alike, no spaces at their ends, at most one empty line in a row. */
fun photoNoteText(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n').replace(TRAILING_SPACES, "\n").replace(BLANK_RUNS, "\n\n").trim()

/**
 * [read] written in [text] in place of [start]..[end] (the cursor, or what is selected), on lines of its own: after a
 * line break if the cursor is after some text, and with one after it unless one follows already. The cursor goes after
 * it, on the next line.
 */
fun insertPhotoText(text: String, start: Int, end: Int, read: String): TextEdit {
    val after = text.substring(end.coerceIn(0, text.length))
    return insertBlock(text, start, end, if (after.startsWith('\n')) read else read + "\n")
}
