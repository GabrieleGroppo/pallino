package com.gabriele.pallino.data.notes.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.notes.MergeResult
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.data.notes.NoteRepository
import kotlinx.coroutines.flow.Flow

/**
 * [NoteRepository] on the [RoomStore]. A list of notes reads them without their text ([observeNoteHeaders]), a note's
 * page one note, and saving a note's text reads and writes that note only; the rest goes through [RoomStore.edit].
 */
class RoomNoteRepository(private val data: RoomStore) : NoteRepository {
    override fun observeNotes(): Flow<List<Note>> = data.observe { notes.toList() }
    override suspend fun getNotes(): List<Note> = data.get { notes.toList() }
    override fun observeNoteHeaders(): Flow<List<NoteHeader>> = data.observeNoteHeaders()
    override fun observeNote(id: NoteId): Flow<Note?> = data.observeNote(id)
    override suspend fun getNote(id: NoteId): Note? = data.getNote(id)
    override fun observeTemplates(): Flow<List<Note>> = data.observeTemplates()
    override suspend fun add(note: Note) = data.edit { addNote(note) }
    override suspend fun update(note: Note) = data.updateNote(note)
    override suspend fun commit(id: NoteId) = data.edit { commitNote(id) }
    override suspend fun archive(id: NoteId, archived: Boolean) = data.edit { archiveNote(id, archived) }
    override suspend fun archive(ids: List<NoteId>, archived: Boolean) = data.edit { archiveNotes(ids, archived) }
    override suspend fun pin(ids: List<NoteId>, pinned: Boolean) = data.edit { pinNotes(ids, pinned) }
    override suspend fun delete(id: NoteId) = data.edit { deleteNote(id) }
    override suspend fun delete(ids: List<NoteId>) = data.edit { deleteNotes(ids) }
    override suspend fun merge(keepId: NoteId, otherId: NoteId) = data.edit {
        mergeNotes(keepId, otherId)?.let { MergeResult(it, trash.firstOrNull()?.id) }
    }
    override suspend fun saveAsTemplate(id: NoteId) = data.edit { saveNoteAsTemplate(id) }
    override suspend fun useTemplate(id: NoteId) = data.edit { useTemplate(id) }
    override suspend fun toggleTodo(id: NoteId, line: Int) = data.edit { toggleTodo(id, line) }
    override suspend fun addTaskBlock(id: NoteId, at: Int, task: TaskId) = data.edit { addTaskBlock(id, at, task) }
}
