package me.pallino.data.local

import me.pallino.logic.notes.noteWords

/**
 * The marks a change to the notes leaves for the sync, written in the same transaction as the change: by
 * [RoomPersistence.saveNotes] and [RoomStore.updateNote], never by the sync's own writes. [before] and [after] are a
 * note's rows before and after (null: not there); a note only moved in its list, or whose derived columns were worked
 * out again, isn't a change.
 */
internal object NoteSyncMarks {
    fun mark(dao: DataDao, changes: List<Pair<NoteRows?, NoteRows?>>, now: String) {
        if (changes.isEmpty()) return
        val ids = changes.mapNotNull { (b, a) -> (a ?: b)?.note?.id }
        val rows = ids.chunked(500).flatMap { dao.noteSync(it) }.associateBy { it.noteId }
        val gone = mutableListOf<String>()
        val written = changes.mapNotNull { (before, after) ->
            val id = (after ?: before)?.note?.id ?: return@mapNotNull null
            val row = rows[id]
            when {
                after == null -> if (row?.onAccount == true) row.copy(deletedAt = now, pending = true, textPending = false, error = null, textBase = null) else {
                    if (row != null) gone += id
                    null
                }
                before == null || row == null || row.deletedAt != null ->
                    (row ?: NoteSyncEntity(id, updatedAt = now, textUpdatedAt = now)).copy(
                        updatedAt = now, textUpdatedAt = now, deletedAt = null, pending = true, textPending = true, error = null, textBase = null,
                    )
                else -> {
                    val header = headerOf(before) != headerOf(after)
                    val text = before.note.title != after.note.title || before.body != after.body
                    when {
                        !header && !text -> null
                        else -> row.copy(
                            updatedAt = if (header) now else row.updatedAt,
                            textUpdatedAt = if (text) now else row.textUpdatedAt,
                            // a text alone leaves the header as it was: a pin put elsewhere meanwhile stays
                            pending = row.pending || header, textPending = row.textPending || text, error = null,
                            // the first change since the account's text: that is what this one goes on from (a text the
                            // account refused was never its own)
                            textBase = if (text && !row.textPending && row.error == null && row.textBaseRevision > 0) noteWords(before.note.title, before.body) else row.textBase,
                        )
                    }
                }
            }
        }
        if (gone.isNotEmpty()) gone.chunked(500).forEach { dao.deleteNoteSync(it) }
        if (written.isNotEmpty()) dao.upsertNoteSync(written)
    }

    /** What of a note goes as its header: everything but its text, its place in the list and what the text gives. */
    private fun headerOf(rows: NoteRows) = listOf(
        rows.note.spaceId, rows.note.projectId, rows.note.pinned, rows.note.type, rows.note.archived, rows.note.createdAt,
    ) + rows.tags.map { it.tag }
}
