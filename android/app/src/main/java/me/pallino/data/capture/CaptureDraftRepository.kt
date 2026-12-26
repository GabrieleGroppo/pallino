package me.pallino.data.capture

/** The one draft left on Add, by a version before 0.31, on the phone: it becomes a note (`logic/pool/LeftOnAdd`). */
interface CaptureDraftRepository {
    /** The draft last written; null when there is none, or it can't be read. */
    suspend fun read(): CaptureDraft?

    /** Takes the place of the last one, whole or not at all; if it can't be written, that one stays. */
    suspend fun write(draft: CaptureDraft)

    suspend fun clear()
}
