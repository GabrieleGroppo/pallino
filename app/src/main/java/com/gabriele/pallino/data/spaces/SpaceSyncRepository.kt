package com.gabriele.pallino.data.spaces

import kotlinx.coroutines.flow.Flow

/**
 * The spaces kept in step with the Pallino Cloud account. For each space the latest change wins, here or on another
 * phone, deletions included; a space only here goes to the account and is never dropped; one deleted on the account
 * after its last change here goes to the trash, where it can be restored (and goes back). Order and people stay here.
 */
interface SpaceSyncRepository {
    /** Whether a space change here hasn't reached the account yet; emits again after every change. */
    fun observePending(): Flow<Boolean>

    /** Brings the spaces here and on the account in step, one sync at a time. */
    suspend fun sync(): SyncSpacesResult

    /** Forgets what this phone knew of the account (it was deleted): the spaces stay, new to any account. */
    suspend fun forgetAccount()

    /**
     * What the account says while this is collected: [SpaceEvent.Changed] when listening starts and after every change
     * there. The flow ends when the account stops the listening (its token ended: listen again), after a
     * [SpaceEvent.Lost], or at once when there is no session.
     */
    fun observeEvents(): Flow<SpaceEvent>
}
