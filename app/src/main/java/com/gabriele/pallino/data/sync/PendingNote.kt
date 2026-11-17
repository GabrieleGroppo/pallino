package com.gabriele.pallino.data.sync

/**
 * A note change ready to go, its ids already the account's: written ([header] and the text), or deleted
 * ([deletedAt]). [withText]: its text goes too (it changed here, or the account doesn't have the note). The instants
 * and bases are those of note_sync when it was read, which tell, when the answer comes, whether it changed since.
 */
internal data class PendingNote(
    val id: String,
    val spaceId: String?,
    val projectId: String?,
    val header: NoteHeaderData?,
    val title: String,
    val body: String,
    val updatedAt: String,
    val textUpdatedAt: String,
    val baseRevision: Long,
    val textBaseRevision: Long,
    val deletedAt: String?,
    val raw: String?,
    val withText: Boolean,
    /** The pictures its text shows, declared with it. */
    val blobs: List<NoteBlob> = emptyList(),
) {
    /** About what it weighs in a request: its text, when it goes. */
    val bytes: Int get() = 300 + if (withText) title.length * 3 + body.toByteArray(Charsets.UTF_8).size else 0
}
