package me.pallino.data.spaces

import me.pallino.data.PALETTE_COUNT
import me.pallino.data.Space

/**
 * Keep every distinct choice. A backup or a shared space can bring a colour already in use.
 * Resolve those ties locally, in stable id order so moving a space never changes its colour.
 * Indices beyond the built-in choices are for display only, never sent to another account.
 */
internal fun List<Space>.withDistinctPalettes(): List<Space> {
    val reserved = mapNotNullTo(mutableSetOf()) { it.palette.takeIf { colour -> colour in 0 until PALETTE_COUNT } }
    if (reserved.size == size) return toList()

    val claimed = mutableSetOf<Int>()
    var next = 0
    val resolved = sortedBy { it.id.value }.associate { space ->
        val colour = space.palette
        space.id to if (colour in reserved && claimed.add(colour)) space else {
            while (next in reserved) next++
            space.copy(palette = next++)
        }
    }
    return map { resolved.getValue(it.id) }
}

/** A local addition takes a free colour inside the write transaction, even if its draft is stale. */
internal fun List<Space>.availablePalette(preferred: Int): Int {
    val used = withDistinctPalettes().mapTo(mutableSetOf()) { it.palette }
    val choices = 0 until PALETTE_COUNT
    return preferred.takeIf { it in choices && it !in used } ?: choices.firstOrNull { it !in used }
        ?: preferred.coerceIn(0, PALETTE_COUNT - 1)
}
