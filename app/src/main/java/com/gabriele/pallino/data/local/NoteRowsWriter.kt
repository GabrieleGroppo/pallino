package com.gabriele.pallino.data.local

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.fitNote

/**
 * Notes read and written a row at a time, without [com.gabriele.pallino.data.DataEditor]: what the sync applies of a
 * page, at the cost of the page and not of every note. The rules are the shared ones ([fitNote], the derived columns),
 * and nothing is marked to send: the sync writes its own bookkeeping. Only inside a transaction whose editor hasn't
 * read the notes (DataEditor.notesLoaded).
 */
internal object NoteRowsWriter {
    /** The notes [ids] here, whole. */
    fun read(dao: DataDao, ids: List<String>): Map<String, NoteRows> {
        val entities = ids.chunked(500).flatMap { dao.notes(it) }
        val bodies = ids.chunked(500).flatMap { dao.noteBodies(it) }.associate { it.noteId to it.body }
        val tags = ids.chunked(500).flatMap { dao.noteTags(it) }.groupBy { it.noteId }
        return entities.associate { it.id to NoteRows(it, bodies[it.id].orEmpty(), tags[it.id].orEmpty()) }
    }

    /** Writes [notes] over those here ([before]), in their place; a new one goes at the top, as one just made does. */
    fun write(dao: DataDao, notes: Collection<Note>, before: Map<String, NoteRows>, now: String) {
        if (notes.isEmpty()) return
        var top = dao.firstNotePosition() ?: 0L
        val written = notes.map { n ->
            val fitted = fitNote(n) { project -> dao.project(project.value)?.spaceId?.let(::SpaceId) }
            val old = before[n.id.value]
            val position = old?.note?.position ?: (top - ORDER_STEP).also { top = it }
            fitted.toRows(position).withDerived(fitted, now)
        }
        val ids = written.map { it.note.id }
        dao.upsertNotes(written.map { it.note })
        dao.upsertNoteBodies(written.filter { before[it.note.id]?.body != it.body }.map { NoteBodyEntity(it.note.id, it.body) })
        ids.chunked(500).forEach {
            dao.deleteNoteTags(it)
            dao.deleteNoteFilterTags(it)
            dao.deleteNoteAttachments(it)
        }
        dao.insertNoteTags(written.flatMap { it.tags })
        dao.insertNoteFilterTags(written.flatMap { it.filterTags.orEmpty() })
        dao.insertNoteAttachments(written.flatMap { attachmentsOf(it.note.id, it.body) })
    }

    fun model(rows: NoteRows): Note = rows.toModel()
}
