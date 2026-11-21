package com.gabriele.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * What this phone knows of a picture of the notes in a space of its Pallino Cloud account (version 15): pictures
 * belong to the space there, so the same one in two spaces is two rows. [spaceId] is the local space's id; [file]
 * the picture's name as the notes write it ("<hash>.webp").
 *
 * [state] is [HELD] (the space on the account has it: uploaded from here, or downloaded from there), [REMOTE] (a note
 * from the account shows it and this phone hasn't its file) or [REFUSED] (the account won't take it: too big, of a
 * type it doesn't take, no room left in the space; [error] says which, and it isn't tried again). A picture this phone
 * has and the space hasn't has no row: it is to upload. [wanted]: a note showing it was opened here, so it is to
 * download. [width], [height] and [bytes] are what the note that brought it declared, for its room before it comes
 * (0: not known). [error] of a [REMOTE] one: why the last download found nothing.
 */
@Entity(tableName = "blob_sync", primaryKeys = ["hash", "space_id"])
data class BlobSyncEntity(
    val hash: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val file: String,
    val state: String,
    val wanted: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val bytes: Long = 0,
    val error: String? = null,
    /** ISO-8601 instant of the last change of [state] or of a try. */
    @ColumnInfo(name = "updated_at") val updatedAt: String,
) {
    companion object {
        const val HELD = "held"
        const val REMOTE = "remote"
        const val REFUSED = "refused"
    }
}

/** A picture to upload: shown by a note of [spaceId] (the account's [remoteSpace]), its file here, unknown there. */
data class BlobUploadRow(
    @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "remote_space") val remoteSpace: String,
    val hash: String,
)
