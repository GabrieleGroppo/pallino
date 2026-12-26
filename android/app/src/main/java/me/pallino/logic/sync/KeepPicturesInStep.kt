package me.pallino.logic.sync

import me.pallino.data.account.AccountRepository
import me.pallino.data.account.CloudAccount
import me.pallino.data.blobs.BlobRepository
import me.pallino.data.blobs.BlobScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * When the pictures of the notes go to Pallino Cloud and come from it, apart from the sync: as soon as one waits (a
 * picture added to a note, which then usually goes before the note's text has rested; one the account said it is
 * missing; one a note opened here asked for), and every one the account has, in advance, on Wi-Fi when the user chose
 * so. Signed out, nothing waits.
 */
class KeepPicturesInStep(
    private val account: AccountRepository,
    private val blobs: BlobRepository,
    private val scheduler: BlobScheduler,
    private val scope: CoroutineScope,
) {
    /** Starts following what waits; once, from the app. */
    fun start() {
        scope.launch {
            combine(account.observeAccount(), blobs.observeWaiting()) { a, waiting -> if (a is CloudAccount.SignedIn) waiting else null }
                .distinctUntilChanged()
                .collect { waiting ->
                    when {
                        waiting == null -> scheduler.cancel()
                        else -> {
                            if (waiting.transfers) scheduler.enqueue()
                            if (waiting.prefetch) scheduler.prefetch()
                        }
                    }
                }
        }
    }
}
