package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import kotlinx.coroutines.flow.Flow

/** A merge: the note that stays, and the trash entry of the one that went (which puts it back). */
data class MergeResult(val kept: Note, val trashed: Long?)

/** The notes, lists, bookmarks and templates of every space. */
interface NoteRepository {
    /** Every note, in list order, archived ones and templates included; emits again after every change. */
    fun observeNotes(): Flow<List<Note>>

    /** Adds [note] with a new id, the #tags it has written as its tags and an &project into its project; returns it as saved. */
    suspend fun add(note: Note): Note

    /** Saves a change to a note (its title, text, pin, tags, project); one that isn't there is ignored. */
    suspend fun update(note: Note)

    /** Settles a note after editing: the #tags written become its tags and stay in the text, an &project its project. */
    suspend fun commit(id: NoteId)

    /** Puts a note in the archive, or back with false; templates aren't archived. */
    suspend fun archive(id: NoteId, archived: Boolean = true)

    /** The same for several notes, in one change. */
    suspend fun archive(ids: List<NoteId>, archived: Boolean = true)

    /** Moves a note to the trash; its tasks stay, without the link. Returns the trash entry, or null if there was no note. */
    suspend fun delete(id: NoteId): Long?

    /** The same for several notes, in one change, each with an entry of its own; returns the entries. */
    suspend fun delete(ids: List<NoteId>): List<Long>

    /** Folds [otherId] into [keepId]: its tasks move to the kept note and it goes to the trash. Null for templates. */
    suspend fun merge(keepId: NoteId, otherId: NoteId): MergeResult?

    /** A template made from a note (the note stays as it is), or null for a template. */
    suspend fun saveAsTemplate(id: NoteId): Note?

    /** A new note from template [id], or null if it isn't a template. */
    suspend fun useTemplate(id: NoteId): Note?

    /** Ticks or unticks the to-do on [line] of a note's text; in a list, a ticked item goes to the bottom. */
    suspend fun toggleTodo(id: NoteId, line: Int)
}
