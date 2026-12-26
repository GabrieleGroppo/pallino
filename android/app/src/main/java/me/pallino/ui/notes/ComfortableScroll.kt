package me.pallino.ui.notes

import kotlin.math.roundToInt

/**
 * Where a page being written in scrolls to, so that the line with the cursor is comfortable to write at; null when it
 * is already. The line goes from [top] to [bottom] in the page's content, which shows from [scroll] down in a
 * [viewport] that high; the bottom [covered] of it is under the buttons floating there.
 *
 * Comfortable is at least [guard] under the top and no lower than the buttons, nor than [lowest] of the viewport: the
 * lines being written stay in the upper part, with room under them for the next ones. Writing ([jump] false), the page
 * moves only as far as needed, so the text goes up a line at a time as the cursor goes down; when the page is opened
 * for writing, or its room changes because the keyboard came ([jump]), the line goes to [at] of the viewport.
 */
internal fun comfortableScroll(
    top: Float, bottom: Float, scroll: Int, viewport: Int, covered: Float, guard: Float,
    jump: Boolean, lowest: Float = 0.5f, at: Float = 0.3f,
): Int? {
    if (viewport <= 0) return null
    val height = bottom - top
    // the lowest the line can end: above the buttons, unless they leave no room for it
    val clear = viewport - covered
    val limit = (if (clear >= guard + height) minOf(clear, viewport * lowest) else viewport * lowest).coerceAtLeast(guard + height)
    val shownTop = top - scroll
    val shownBottom = bottom - scroll
    if (shownTop >= guard && shownBottom <= limit) return null
    val wanted = when {
        jump -> (viewport * at).coerceIn(guard, limit - height)
        shownBottom > limit -> limit - height
        else -> guard
    }
    return (top - wanted).roundToInt().coerceAtLeast(0).takeIf { it != scroll }
}
