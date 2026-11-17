package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/**
 * The spaces here as the sync sees them: the spaces themselves and what this phone knows of them on its account.
 * Each operation is atomic. The sync engines work on this; the database is behind it (data/spaces/local).
 */
internal interface SpaceSyncStore {
    /** Whether a space change here hasn't reached the account yet; emits again after every change to the spaces. */
    fun observePending(): Flow<Boolean>

    /**
     * The spaces here are in step with [account] from now on. Another account (or none before): what was known of the
     * last one is forgotten, so every space here is new to this one; the spaces themselves stay.
     */
    suspend fun forAccount(account: String)

    /** Nothing known of any account: every space here is new to the next one, and no deletion is left to tell. */
    suspend fun forget()

    suspend fun read(): LocalSpaces

    /**
     * Gives the spaces in [ids] their id on the account, before they are sent (so that a retry sends the same). An empty
     * space that takes one of the [account]'s has nothing to say about it: the account's colour and prompt stay.
     */
    suspend fun assign(ids: Map<SpaceId, String>, account: List<RemoteSpace> = emptyList())

    /** What the account answered to [sent], applied to the spaces as they are now (they may have changed since). */
    suspend fun apply(sent: LocalSpaces, remote: RemoteSpaces)
}
