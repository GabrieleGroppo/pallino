package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.spaces.SpaceSyncRepository

/** One account sync for spaces and contents. All callers share the same serialization. */
interface ContentSyncRepository : SpaceSyncRepository { suspend fun revision(): Long }
