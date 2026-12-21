package me.pallino.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/**
 * A page's header that goes up as the page scrolls: the part of it given [collapsible] (the big title) leaves first,
 * before the page moves, and the rest of the header stays on top. The part comes back only when the page is back at
 * its start and is pulled further down. [connection] goes on a parent of what scrolls (`Modifier.nestedScroll`).
 */
@Stable
class CollapsingHeaderState(initial: Float = 0f) {
    /** How far up the part has gone, in pixels. */
    var offset by mutableFloatStateOf(initial)
        private set

    /** The part's whole height, as last measured: state too, so [collapsed] read before the first measure hears of it. */
    internal var height by mutableFloatStateOf(0f)

    /** 0 when the part is all there, 1 when it has gone. It reads both states, whatever their values, so its readers follow them. */
    val collapsed: Float
        get() {
            val gone = offset
            val whole = height
            return if (whole > 0f) (gone / whole).coerceIn(0f, 1f) else 0f
        }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        // going towards the end: the part goes up first, then the page scrolls
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f) return Offset.Zero
            // a part that got shorter since it went up (or since it was saved) is gone at its new height
            val now = offset.coerceIn(0f, height)
            val used = (-available.y).coerceAtMost(height - now)
            offset = now + used
            return if (used > 0f) Offset(0f, -used) else Offset.Zero
        }

        // towards the start: what the page can't scroll any more brings the part back
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0f) return Offset.Zero
            val now = offset.coerceIn(0f, height)
            val used = available.y.coerceAtMost(now)
            offset = now - used
            return Offset(0f, used)
        }
    }

    /** The part is all there again: the page was taken back to its start. */
    fun show() {
        offset = 0f
    }

    companion object {
        val Saver: Saver<CollapsingHeaderState, Float> = Saver(save = { it.offset }, restore = { CollapsingHeaderState(it) })
    }
}

/** A [CollapsingHeaderState] kept while the page is away (a task opened from the list) and the activity is recreated. */
@Composable
fun rememberCollapsingHeaderState(): CollapsingHeaderState = rememberSaveable(saver = CollapsingHeaderState.Saver) { CollapsingHeaderState() }

/**
 * The part of a header that goes up with [state]: it gets shorter from the top, its content sliding up out of sight
 * and fading as it goes.
 */
fun Modifier.collapsible(state: CollapsingHeaderState): Modifier = this
    .clipToBounds()
    .layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minHeight = 0))
        state.height = p.height.toFloat()
        val gone = state.offset.roundToInt().coerceIn(0, p.height)
        layout(p.width, p.height - gone) { p.placeRelative(0, -gone) }
    }
    .graphicsLayer { alpha = 1f - (state.collapsed * 1.4f).coerceAtMost(1f) }
