package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.account.CloudError

/** What [ContentSyncRepository.check] found. */
sealed interface SyncCheck {
    /** The account has nothing newer and nothing here waits: a sync would change nothing. */
    data object UpToDate : SyncCheck

    /** Something is newer on the account, waits here to be sent, or this phone was never in step with it. */
    data object Due : SyncCheck

    /** No Pallino Cloud session: nothing to do. */
    data object NotSignedIn : SyncCheck

    /** The account couldn't be asked; the next check tries again. */
    data class Failed(val error: CloudError) : SyncCheck
}
