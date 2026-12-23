package me.pallino.logic.pool

import me.pallino.data.Space

/** Where a line goes: a [space] and, in it, the project called [name] ([fresh]: not there yet), or none. */
data class PoolTarget(
    val space: Space,
    val name: String? = null,
    val fresh: Boolean = false,
    /** The names written after the first: plain tags. */
    val tags: List<String> = emptyList(),
)
