package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.account.CloudError

/** What the Pallino Cloud account says about its spaces while the app listens. */
sealed interface SpaceEvent {
    /** Something may have changed (another phone, or the listening just started): time to sync. */
    data object Changed : SpaceEvent
    data class RevisionChanged(val revision: Long) : SpaceEvent

    /** The listening stopped on [error] (no network, the server down, the session ended); then the flow ends. */
    data class Lost(val error: CloudError) : SpaceEvent
}
