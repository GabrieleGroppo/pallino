package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** The spaces here and their ids on the account, as the last sync left them (data/keys/local keeps it). */
internal interface KeySpaces {
    /** Each space on this phone that is on the account, with its id there; again after every change. */
    fun observeOnAccount(): Flow<Map<SpaceId, String>>
}
