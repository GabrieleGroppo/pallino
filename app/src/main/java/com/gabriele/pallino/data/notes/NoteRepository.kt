package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** A merge: the note that stays, and the trash entry of the one that went (which puts it back). */
data class MergeResult(val kept: Note, val trashed: Long?)

/**
 * A note without its text: what a list of notes shows of it. Its [preview] is the start of the text a card is made
 * from, its [filterTags] every #tag it writes (its [tags] are three at most), [todoTotal] and [todoDone] its to-dos
 * outside code, [titleLine] the line of the heading its title is taken from. [updatedAt] is when its content last
 * changed; null for notes from before it was kept.
 */
data class NoteHeader(
    val id: NoteId,
    val space: SpaceId,
    val title: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val projectId: ProjectId? = null,
    val type: NoteType = NoteType.Note,
    val archived: Boolean = false,
    val createdAt: Instant? = null,
    val preview: String = "",
    val filterTags: List<String> = emptyList(),
    val todoTotal: Int = 0,
    val todoDone: Int = 0,
    val titleLine: Int? = null,
    val updatedAt: Instant? = null,
) {
    val isTemplate: Boolean get() = type == NoteType.Template
}

/** The notes, lists, bookmarks and templates of every space. */
interface NoteRepository {
    /** Every note, in list order, archived ones and templates included; emits again after every change. */
    fun observeNotes(): Flow<List<Note>>

    /** Every note, whole, as it is now, once: for an operation that needs their texts, not for a screen. */
    suspend fun getNotes(): List<Note>

    /**
     * Every note without its text ([NoteHeader]), in list order, archived ones and templates included: what a list of
     * them reads. Emits again after every change; one read right after a write sees it.
     */
    fun observeNoteHeaders(): Flow<List<NoteHeader>>

    /** The note [id], whole; null while there is none (never written, deleted, merged away). */
    fun observeNote(id: NoteId): Flow<Note?>

    /** The note [id] as it is now, or null. */
    suspend fun getNote(id: NoteId): Note?

    /** The templates of every space, whole, in list order: what "@" inserts while writing. */
    fun observeTemplates(): Flow<List<Note>>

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

    /** Pins several notes at the top of Notes, or unpins them with false, in one change; templates aren't pinned. */
    suspend fun pin(ids: List<NoteId>, pinned: Boolean = true)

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

    /**
     * Writes the block of [task] in note [id], on the line of place [at] of its text (that line when it is empty, else
     * under it); the task, made for the note on Add, belongs to it and takes its tags too.
     */
    suspend fun addTaskBlock(id: NoteId, at: Int, task: TaskId)
}
