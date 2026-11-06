package com.gabriele.pallino.data.capture

/** The one draft of Add, kept on the phone so that it outlasts the app being closed. Writes are main-safe. */
interface CaptureDraftRepository {
    /** The draft last written; null when there is none, or it can't be read. */
    suspend fun read(): CaptureDraft?

    /** Takes the place of the last one, whole or not at all; if it can't be written, that one stays. */
    suspend fun write(draft: CaptureDraft)

    suspend fun clear()
}
