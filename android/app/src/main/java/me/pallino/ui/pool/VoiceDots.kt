package me.pallino.ui.pool

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** How long, in seconds, the dots take to grow with a voice, and to settle after it: at once, and slowly. */
private const val RISE = 0.09f
private const val FALL = 0.38f

/**
 * Pallino's voice while it listens: a field of its dots, with a wave through them as high as one is loud ([level], from 0
 * to 1). The level comes in steps, a few in a second, and is followed smoothly; the time only ever goes on, faster with
 * the voice. So nothing jumps. With the animations of the phone off it doesn't run, and still grows with the voice.
 */
@Composable
internal fun VoiceDots(color: Color, level: () -> Float, modifier: Modifier = Modifier) {
    val now by rememberUpdatedState(level)
    var time by remember { mutableFloatStateOf(0f) }
    var loud by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val runs = coroutineContext[MotionDurationScale]?.scaleFactor != 0f
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { frame ->
            // after a pause of the phone it goes on from where it was
            val gone = if (last == 0L) 0f else ((frame - last) / 1e9f).coerceAtMost(0.05f)
            last = frame
            val to = now().coerceIn(0f, 1f)
            loud += (to - loud) * (1 - exp(-gone / if (to > loud) RISE else FALL))
            if (runs) time += gone * (1f + 1.2f * loud)
        }
    }
    Canvas(modifier) { voiceDots(color, time, loud) }
}

private const val COLUMNS = 19

/**
 * The dots at a [time] in seconds. They stay where they are, in a honeycomb, and what moves is how high the wave is over
 * each column: a dot grows as the wave comes to it, and is never there all at once.
 */
internal fun DrawScope.voiceDots(color: Color, time: Float, loud: Float) {
    val step = size.width / COLUMNS
    val middle = (COLUMNS - 1) / 2f
    val most = size.height / 2 / step - 0.5f
    repeat(COLUMNS) { i ->
        // it dies out towards the sides
        val near = cos((i - middle) / (middle + 1) * PI.toFloat() / 2)
        // two waves that go through each other: it never looks the same twice
        val wave = 0.5f + 0.3f * sin(time * 3.4f - i * 0.62f) + 0.2f * sin(time * 2.1f + i * 0.41f)
        val high = near * (0.5f + 0.7f * wave + loud * (most - 1.2f) * (0.3f + 0.7f * wave))
        val half = if (i % 2 == 1) 0.5f else 0f
        val rows = ceil(most).toInt()
        for (row in -rows..rows) {
            val far = row + half
            if (abs(far) > most) continue
            val part = smooth((high - abs(far)) / 1.5f + 0.5f)
            // the middle is always there, however quiet: smaller towards the sides
            val big = maxOf(part, if (abs(far) <= 0.5f) 0.2f * near else 0f)
            if (big > 0.02f) drawCircle(color.copy(alpha = color.alpha * (big * 2.5f).coerceAtMost(1f)), step * 0.36f * big, Offset(step * (i + 0.5f), size.height / 2 + far * step))
        }
    }
}

/** From 0 to 1 with no corner at either end. */
private fun smooth(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
