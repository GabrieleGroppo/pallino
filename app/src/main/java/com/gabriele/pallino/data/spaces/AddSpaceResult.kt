package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId

/** What [SpaceRepository.add] did. */
sealed interface AddSpaceResult {
    data class Added(val id: SpaceId) : AddSpaceResult

    /** There are already [MAX_SPACES] spaces (or more, from an import or a restore): none was made. */
    data object Full : AddSpaceResult
}
