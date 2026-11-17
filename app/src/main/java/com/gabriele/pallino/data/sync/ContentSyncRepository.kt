package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import kotlinx.coroutines.flow.Flow

/** One account sync for spaces and contents. All callers share the same serialization. */
interface ContentSyncRepository : SpaceSyncRepository {
    /** The account's revision this phone has reached. */
    suspend fun revision(): Long

    /** The projects the account refused as they are (and isn't sent until they change); again after every change. */
    fun observeRefused(): Flow<List<RefusedProject>>

    /**
     * Whether a sync is due, asking the account only for its revision: one small request, nothing downloaded beyond
     * it and nothing written here. Without a request at all when something here waits to be sent. [sync] asks the same
     * first when nothing waits, so there is no need to ask before it.
     */
    suspend fun check(): SyncCheck
}
