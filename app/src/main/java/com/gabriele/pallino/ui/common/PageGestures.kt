package com.gabriele.pallino.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The gestures of a whole page with the Labs' side menu: a pull down at its top opens Search, a swipe to the right opens
 * the menu. They are [held] while something over the page has the finger (a sheet, the review's cards), or while leaving
 * the page would lose what is being written on it: a page says so with [HoldPageGestures].
 */
@Stable
class PageGestures {
    private var holds by mutableIntStateOf(0)

    val held: Boolean get() = holds > 0

    internal fun hold() {
        holds++
    }

    internal fun release() {
        holds--
    }
}

/** The app's [PageGestures]; a screen rendered on its own (a test, a preview) has nothing to hold. */
val LocalPageGestures = staticCompositionLocalOf { PageGestures() }

/** Keeps the page's gestures held while this is shown and [on]. */
@Composable
fun HoldPageGestures(on: Boolean = true) {
    val gestures = LocalPageGestures.current
    if (on) DisposableEffect(gestures) {
        gestures.hold()
        onDispose { gestures.release() }
    }
}
