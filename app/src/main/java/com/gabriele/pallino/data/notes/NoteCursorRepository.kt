package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.NoteId

/**
 * Where the cursor was left in a note: in its text, at [offset]; in a list, in its [item]-th item (from 0) at [offset]
 * in that item's text.
 */
data class NoteCursor(val offset: Int, val item: Int? = null)

/**
 * Where the cursor was left in each note, kept on the phone so that writing goes on from there, also after the app was
 * closed. A help, not the user's data: not in backups nor in Pallino Cloud. Writes are main-safe.
 */
interface NoteCursorRepository {
    /** The cursor last left in [note]; null when there is none, or it can't be read. */
    suspend fun read(note: NoteId): NoteCursor?

    /** Keeps [cursor] for [note], in the place of the one before. Only the notes written in last are kept. */
    suspend fun write(note: NoteId, cursor: NoteCursor)
}
