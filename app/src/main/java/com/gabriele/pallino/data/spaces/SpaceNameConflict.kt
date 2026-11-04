package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId

/**
 * Two spaces made apart turned out to have one name: [kept] still has it ([keptName]); [renamed] took a number
 * ([renamedName]), here and on the account.
 */
data class SpaceNameConflict(val kept: SpaceId, val keptName: String, val renamed: SpaceId, val renamedName: String)
