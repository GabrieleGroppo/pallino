package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.Note
import kotlinx.coroutines.flow.Flow

/** The notes, lists and templates of every space. Grows with the screens that move to it. */
interface NoteRepository {
    /** Every note, in list order, archived ones and templates included; emits again after every change. */
    fun observeNotes(): Flow<List<Note>>
}
