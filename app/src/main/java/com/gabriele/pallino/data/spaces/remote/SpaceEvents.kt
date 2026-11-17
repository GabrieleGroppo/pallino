package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.spaces.SpaceEvent
import kotlinx.coroutines.flow.Flow

/** What the account says while someone listens; [SseSpaceEvents] hears it from the server. */
internal fun interface SpaceEvents {
    /**
     * One event when the listening starts and one after every change to the account. The flow ends when the account
     * stops the listening (its token ended: listen again) or after a [SpaceEvent.Lost].
     */
    fun events(): Flow<SpaceEvent>
}
