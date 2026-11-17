package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.account.CloudError
import java.time.Instant

/**
 * A text a note had and doesn't any more, kept by Pallino Cloud: one that a later change replaced ([lost] false), or
 * one that arrived after a later change and lost to it. [body] only when one version is read; [author] the name its
 * writer had in the note's space, [writtenAt] when they wrote it, [savedAt] when the server set it aside.
 */
data class NoteVersion(
    val id: String,
    val title: String,
    val body: String?,
    val bytes: Long,
    val writtenAt: Instant,
    val savedAt: Instant,
    val lost: Boolean,
    val author: String?,
)

/** What an operation of [NoteVersionRepository] did. */
sealed interface VersionsResult<out T> {
    data class Done<out T>(val value: T) : VersionsResult<T>
    /** The note, or the version, isn't on the account (not synced yet, or deleted). */
    data object NotOnAccount : VersionsResult<Nothing>
    data class Failed(val error: CloudError) : VersionsResult<Nothing>
}
