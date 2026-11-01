package com.gabriele.pallino.data.trash

/** What has been deleted in the last 30 days. */
interface TrashRepository {
    /** Puts trash entry [id] back, with the links the deletion took; false when there is no such entry. */
    suspend fun restore(id: Long): Boolean
}
