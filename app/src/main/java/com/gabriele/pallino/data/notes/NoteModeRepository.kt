package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.NoteId

/**
 * How a note's page shows it: [locked], it is only read (its preview, where a to-do can still be ticked); else it is
 * written, [Writing.Live] rendered as it is typed or [Writing.Markdown] as it is written.
 */
data class NoteMode(val locked: Boolean, val writing: Writing = Writing.Live) {
    enum class Writing { Live, Markdown }
}

/**
 * The mode chosen for each note, kept on the phone: a way of looking at it, not the user's data, so not in backups nor
 * in Pallino Cloud; elsewhere the note opens in its kind's mode. Writes are main-safe.
 */
interface NoteModeRepository {
    /** The mode chosen for [note]; null when none was, or it can't be read. */
    suspend fun read(note: NoteId): NoteMode?

    /** Keeps [mode] for [note], in the place of the one before. */
    suspend fun write(note: NoteId, mode: NoteMode)
}
