package com.gabriele.pallino.data.blobs

/**
 * Durable background work for the pictures of the notes, apart from the sync's round: it outlasts the app's process,
 * waits for a network and is tried again, later each time, while it fails.
 */
interface BlobScheduler {
    /** Uploads what waits and downloads what was asked, as soon as there is a network; once however many ask. */
    fun enqueue()

    /** Downloads every picture the account has and this phone hasn't, on a network that isn't metered. */
    fun prefetch()

    /** Nothing waiting (signed out). */
    fun cancel()
}
