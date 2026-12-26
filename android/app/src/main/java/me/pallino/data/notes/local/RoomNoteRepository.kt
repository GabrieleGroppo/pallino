package me.pallino.data.notes.local

import me.pallino.data.local.RoomStore
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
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
    override suspend fun add(note: Note) = data.edit { addNote(note) }
    override suspend fun update(note: Note, from: Note?) = data.updateNote(note, from)
    override suspend fun moveToSpace(id: NoteId, space: SpaceId) = data.edit { moveNote(id, space) }
    override suspend fun commit(id: NoteId) = data.edit { commitNote(id) }
    override suspend fun archive(id: NoteId, archived: Boolean) = data.edit { archiveNote(id, archived) }
    override suspend fun delete(id: NoteId) = data.edit { deleteNote(id) }
    override suspend fun toggleTodo(id: NoteId, line: Int) = data.edit { toggleTodo(id, line) }
}
