package me.pallino.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/** How far a swipe down goes before it counts. */
internal val PullDistance = 72.dp

/**
 * A swipe down on this calls [onPull], once per swipe, when it has gone [distance]: on what doesn't scroll (a header, a
 * text that fits), and on a text that scrolls once it is at its top. A swipe that scrolled a text doesn't count, so
 * scrolling back to the top of a long note doesn't pull past it. [onPulled], to show it coming, is how much of [distance]
 * the finger has gone, and 0 when it is lifted.
 */
@Composable
internal fun Modifier.pullDown(enabled: Boolean, distance: Dp = PullDistance, onPulled: ((Float) -> Unit)? = null, onPull: () -> Unit): Modifier {
    if (!enabled) return this
    val threshold = with(LocalDensity.current) { distance.toPx() }
    val latest by rememberUpdatedState(onPull)
    val latestPulled by rememberUpdatedState(onPulled)
    val shown = onPulled != null
    val pull = remember(threshold, shown) { PullDown(threshold, shown, { latestPulled?.invoke(it) }) { latest() } }
    return this
        .nestedScroll(pull)
        // every swipe starts anew, whoever takes it
        .pointerInput(pull) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pull.reset()
                do { val event = awaitPointerEvent(PointerEventPass.Final) } while (event.changes.any { it.pressed })
                pull.lifted()
            }
        }
        // what nothing inside takes: the header, a text that fits
        .pointerInput(pull) {
            detectVerticalDragGestures { change, dy ->
                change.consume()
                pull.dragged(dy)
            }
        }
}

private class PullDown(private val threshold: Float, private val shown: Boolean, private val onPulled: (Float) -> Unit, private val onPull: () -> Unit) : NestedScrollConnection {
    private var pulled = 0f
    /** This swipe moved a text: it is scrolling, not pulling. */
    private var scrolled = false
    private var done = false

    fun reset() {
        pulled = 0f
        scrolled = false
        done = false
    }

    fun lifted() {
        if (pulled > 0f) onPulled(0f)
    }

    fun dragged(dy: Float) {
        if (scrolled || done) return
        pulled = (pulled + dy).coerceAtLeast(0f)
        onPulled((pulled / threshold).coerceAtMost(1f))
        if (pulled >= threshold) {
            done = true
            onPull()
        }
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (consumed.y != 0f) scrolled = true else if (available.y > 0f) {
                dragged(available.y)
                // shown as it comes: what is pulled doesn't stretch too
                if (shown && !scrolled) return Offset(0f, available.y)
            }
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        reset()
        return Velocity.Zero
    }
}
