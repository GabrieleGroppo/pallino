package com.gabriele.pallino.data.blobs

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.attachments.Picture
import kotlinx.coroutines.flow.Flow

/**
 * The pictures of the notes on Pallino Cloud (pallino-cloud's API.md, «Immagini»): each belongs to a space there, named
 * by its SHA-256. They go and come outside the sync, in the background with a network ([BlobScheduler]): a picture
 * added here goes before the note that shows it when it can; one shown by a note that came is downloaded when the note
 * is opened (or before, on a network that isn't metered, when [observePrefetch] says so). Each call is main-safe.
 */
interface BlobRepository {
    /** Whether this phone is signed in to a server that keeps the pictures of notes; again when it changes. */
    fun observeAvailable(): Flow<Boolean>

    /**
     * The pictures [files] ("<hash>.webp"): their size as far as known (from the picture here, or from what the note that
     * brought it declared) and whether each is on this phone; again when one arrives.
     */
    fun observePictures(files: List<String>): Flow<Map<String, Picture>>

    /**
     * Asks for those of [files], shown by a note of [space], that this phone hasn't: downloaded in the background, with a
     * network, when the account keeps pictures. Nothing for those already here or asked.
     */
    suspend fun request(space: SpaceId, files: Collection<String>)

    /** Whether every picture the account has and this phone hasn't comes before it is shown, on Wi-Fi; again when it changes. */
    fun observePrefetch(): Flow<Boolean>

    suspend fun setPrefetch(on: Boolean)

    /** What waits to go or to come; again when it changes. Nothing while signed out or with a server without pictures. */
    fun observeWaiting(): Flow<BlobWaiting>

    /**
     * Uploads the pictures that wait, then downloads those asked ([everything]: every one the account has and this phone
     * hasn't): what the worker runs. Pictures the account won't take (too big, of a type it doesn't take, no room in the
     * space) are set aside and not tried again.
     */
    suspend fun transfer(everything: Boolean = false): BlobTransfer
}

/** What [BlobRepository.observeWaiting] found: pictures to upload or asked for ([transfers]), others to download in advance ([prefetch]). */
data class BlobWaiting(val transfers: Boolean = false, val prefetch: Boolean = false)

/** How a [BlobRepository.transfer] went. */
enum class BlobTransfer {
    /** Nothing left that can be done now (or nothing to do: signed out, a server without pictures). */
    Done,

    /** The network or the server failed, or a picture the account doesn't have yet was asked: again later. */
    Retry,
}
