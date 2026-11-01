package com.gabriele.pallino.data.notes.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.MergeResult
import com.gabriele.pallino.data.notes.NoteRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [NoteRepository] on the [AppStore] the screens not yet moved still use; writes on the main thread, as theirs. */
class StoreNoteRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : NoteRepository {
    override fun observeNotes(): Flow<List<Note>> = snapshotFlow { store.notes.toList() }
    override suspend fun add(note: Note) = withContext(main) { store.addNote(note) }
    override suspend fun update(note: Note) = withContext(main) { store.updateNote(note) }
    override suspend fun commit(id: NoteId) = withContext(main) { store.commitNote(id) }
    override suspend fun archive(id: NoteId, archived: Boolean) = withContext(main) { store.archiveNote(id, archived) }
    override suspend fun delete(id: NoteId) = withContext(main) { store.deleteNote(id) }
    override suspend fun merge(keepId: NoteId, otherId: NoteId) = withContext(main) {
        store.mergeNotes(keepId, otherId)?.let { MergeResult(it, store.trash.firstOrNull()?.id) }
    }
    override suspend fun saveAsTemplate(id: NoteId) = withContext(main) { store.saveNoteAsTemplate(id) }
    override suspend fun useTemplate(id: NoteId) = withContext(main) { store.useTemplate(id) }
    override suspend fun toggleTodo(id: NoteId, line: Int) = withContext(main) { store.toggleTodo(id, line) }
}
