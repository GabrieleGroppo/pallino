package com.gabriele.pallino.data.sync.local

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.BlobSyncEntity
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.sync.NoteBlob
import com.gabriele.pallino.logic.notes.imageFiles
import com.gabriele.pallino.logic.notes.imageHash

/**
 * The pictures of the notes as the content sync sees them, inside its transactions (blob_sync): what a text declares
 * when it goes, what a text that came shows that this phone hasn't, and what the account said it is missing. The files
 * themselves go and come outside the sync (BlobRepository).
 */
internal object NotePictureRows {
    /**
     * The pictures each text of [bodies] (by note) shows, as it declares them: the size of each from the picture here, or
     * from what the account said of it, 0 where neither knows.
     */
    fun declared(dao: DataDao, bodies: Map<String, String>): Map<String, List<NoteBlob>> {
        val files = bodies.mapValues { imageFiles(it.value) }.filterValues { it.isNotEmpty() }
        if (files.isEmpty()) return emptyMap()
        val hashes = files.values.flatten().map(::imageHash).distinct()
        val here = hashes.chunked(500).flatMap { dao.attachments(it) }.associateBy { it.hash }
        val told = hashes.chunked(500).flatMap { dao.blobSync(it) }.filter { it.width > 0 }.associateBy { it.hash }
        return files.mapValues { (_, list) ->
            list.map { f ->
                val h = imageHash(f)
                here[h]?.let { NoteBlob(f, it.width, it.height, it.bytes) } ?: told[h]?.let { NoteBlob(f, it.width, it.height, it.bytes) } ?: NoteBlob(f)
            }
        }
    }

    /**
     * Texts that came from the account in [space]: the pictures they show that this phone hasn't are the account's, to
     * download when a note shows them (with their size, when the text declared it, for their room until then).
     */
    fun came(dao: DataDao, texts: List<Pair<SpaceId, Pair<String, List<NoteBlob>>>>, now: String) {
        if (texts.isEmpty()) return
        val shown = texts.flatMap { (space, text) ->
            val declared = text.second.associateBy { imageHash(it.file) }
            (imageFiles(text.first).map { declared[imageHash(it)] ?: NoteBlob(it) } + text.second).distinctBy { imageHash(it.file) }.map { space to it }
        }
        if (shown.isEmpty()) return
        val hashes = shown.map { imageHash(it.second.file) }.distinct()
        val here = hashes.chunked(500).flatMap { dao.attachments(it) }.mapTo(HashSet()) { it.hash }
        val known = hashes.chunked(500).flatMap { dao.blobSync(it) }.associateBy { it.hash to it.spaceId }
        val rows = shown.filter { imageHash(it.second.file) !in here }.mapNotNull { (space, blob) ->
            val hash = imageHash(blob.file)
            val row = known[hash to space.value]
            when {
                row == null -> BlobSyncEntity(hash, space.value, blob.file, BlobSyncEntity.REMOTE, width = blob.width, height = blob.height, bytes = blob.bytes, updatedAt = now)
                // what was known of its size, now that it is told
                row.width == 0 && blob.width > 0 -> row.copy(width = blob.width, height = blob.height, bytes = blob.bytes)
                else -> null
            }
        }.distinctBy { it.hash to it.spaceId }
        if (rows.isNotEmpty()) dao.upsertBlobSync(rows)
    }

    /** The account says [space] hasn't the pictures [hashes] a note of it shows: they are to upload again. */
    fun missing(dao: DataDao, space: SpaceId, hashes: List<String>) {
        if (hashes.isNotEmpty()) hashes.chunked(500).forEach { dao.forgetHeldBlobs(space.value, it) }
    }
}
