package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.spaces.SpaceSyncRepository

/** One account sync for spaces and contents. All callers share the same serialization. */
interface ContentSyncRepository : SpaceSyncRepository {
    /** The account's revision this phone has reached. */
    suspend fun revision(): Long

    /**
     * Whether a sync is due, asking the account only for its revision: one small request, nothing downloaded beyond
     * it and nothing written here. Without a request at all when something here waits to be sent.
     */
    suspend fun check(): SyncCheck
}
