package com.gabriele.pallino.data.notes

import com.gabriele.pallino.data.NoteId
import kotlinx.coroutines.flow.Flow

/**
 * The versions of a note's text that Pallino Cloud keeps (its last 50): asked only when someone looks at them, never
 * kept on the phone. Each is main-safe.
 */
interface NoteVersionRepository {
    /** Whether this phone is signed in to a server that keeps versions; again when it changes. */
    fun observeAvailable(): Flow<Boolean>

    /** [note]'s versions, the latest first, without their text. */
    suspend fun versions(note: NoteId): VersionsResult<List<NoteVersion>>

    /** One version, with its text. */
    suspend fun version(note: NoteId, version: String): VersionsResult<NoteVersion>

    /**
     * Makes [version] the note's text again, as a change made now (the text it replaces becomes a version), and syncs
     * so that it shows here at once.
     */
    suspend fun restore(note: NoteId, version: String): VersionsResult<Unit>
}
