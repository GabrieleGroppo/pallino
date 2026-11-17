package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.projects.PendingProject
import com.gabriele.pallino.data.spaces.LocalSpaces
import kotlinx.coroutines.flow.Flow

/**
 * What this phone keeps of the content sync: where it has reached on the account, what waits to be sent, and the
 * account's answers applied with the app's rules. Each operation is atomic. The sync engine works on this; the
 * database is behind it (data/sync/local).
 */
internal interface ContentSyncStore {
    /** Whether a project change here hasn't reached the account yet; emits again after every change. */
    fun pending(): Flow<Boolean>

    /** The account ("server|id") this phone was last in step with, or null. Reads nothing else. */
    suspend fun account(): String?

    /** The account's revision reached here: everything up to it has been applied. */
    suspend fun cursor(): Long

    /** Whether the first sync with this account has finished (the account's contents came before anything was sent). */
    suspend fun initialized(): Boolean

    /** The project changes to send, each with its id on the account (given here, once, to those without one). */
    suspend fun prepare(): List<PendingProject>

    /**
     * Applies [delta], the answer to [sentSpaces] and [sent], and moves the cursor, in one transaction; what changed
     * here since it was sent stays to be sent. False (and nothing applied) when the phone is no longer in step with
     * [account], or when something has to wait for a later answer.
     */
    suspend fun apply(account: String, sentSpaces: LocalSpaces, sent: List<PendingProject>, delta: SyncDelta, initial: Boolean): Boolean
}
