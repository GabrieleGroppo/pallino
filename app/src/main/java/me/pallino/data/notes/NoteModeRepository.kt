package me.pallino.data.notes

import me.pallino.data.NoteId

/** How a note's page shows it: [locked], it is only read (a to-do can still be ticked); else it is written, rendered as it is typed. */
data class NoteMode(val locked: Boolean)

/**
 * Whether each note was locked, kept on the phone: a way of looking at it, not the user's data, so not in backups nor
 * in Pallino Cloud; elsewhere the note opens written in. Writes are main-safe.
 */
interface NoteModeRepository {
    /** The mode chosen for [note]; null when none was, or it can't be read. */
    suspend fun read(note: NoteId): NoteMode?

    /** Keeps [mode] for [note], in the place of the one before. */
    suspend fun write(note: NoteId, mode: NoteMode)
}
