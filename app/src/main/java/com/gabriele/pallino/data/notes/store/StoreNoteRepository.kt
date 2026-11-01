package com.gabriele.pallino.data.notes.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.notes.NoteRepository
import kotlinx.coroutines.flow.Flow

/** [NoteRepository] on the [AppStore] the screens not yet moved still use. */
class StoreNoteRepository(private val store: AppStore) : NoteRepository {
    override fun observeNotes(): Flow<List<Note>> = snapshotFlow { store.notes.toList() }
}
