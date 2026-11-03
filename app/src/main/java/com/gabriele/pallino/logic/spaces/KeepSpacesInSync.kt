package com.gabriele.pallino.logic.spaces

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * When the spaces go to Pallino Cloud and come back: on signing in, when the app comes to the front ([now]), and a
 * moment after a change here ([DEBOUNCE_MS], so that typing a name sends it once). A sync that
 * fails is tried again at the next of these.
 */
class KeepSpacesInSync(
    private val account: AccountRepository,
    private val sync: SpaceSyncRepository,
    private val scope: CoroutineScope,
) {
    /** Starts following the account and the changes here; once, from the app. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            // signing in; the app starting signed in syncs when it comes to the front (now)
            account.observeAccount().map { it is CloudAccount.SignedIn }.distinctUntilChanged().drop(1).filter { it }.collect { sync.sync() }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .debounce(DEBOUNCE_MS).filter { it }.collect { sync.sync() }
        }
    }

    /** A sync now (the app came back: another phone may have changed something). */
    fun now() {
        scope.launch { sync.sync() }
    }

    /** A sync, waiting for it. */
    suspend fun once(): SyncSpacesResult = sync.sync()

    companion object {
        const val DEBOUNCE_MS = 2_000L
    }
}
