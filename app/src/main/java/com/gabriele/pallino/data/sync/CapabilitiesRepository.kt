package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.account.CloudResult
import kotlinx.coroutines.flow.Flow

/** What the server this phone is signed in to can do, asked once and kept while the app runs. */
interface CapabilitiesRepository {
    /** The signed-in server's; asked only the first time (or when it is another server). */
    suspend fun capabilities(): CloudResult<ServerCapabilities>

    /** The signed-in server's as last known, null while unknown or signed out; again when they become known. */
    fun observeCapabilities(): Flow<ServerCapabilities?>
}
