package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.account.CloudError

/** What [SpaceSyncRepository.sync] did. */
sealed interface SyncSpacesResult {
    data object Synced : SyncSpacesResult

    /** No Pallino Cloud session: nothing to do. */
    data object NotSignedIn : SyncSpacesResult

    /** Nothing changed here; the next sync tries again. */
    data class Failed(val error: CloudError) : SyncSpacesResult
}
