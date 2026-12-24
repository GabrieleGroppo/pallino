package me.pallino.ui.pool

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin

private const val TURN = (2 * PI).toFloat()

/** Pallino's voice, still: its dots in columns, one, two, three and back, as a sound is drawn. */
@Composable
internal fun VoiceDots(color: Color, modifier: Modifier = Modifier) = Canvas(modifier) { columns(5) { i, x, step -> dots(color, x, step, 3f - abs(i - 2), half = i % 2 == 1) } }

/** The same while it listens: the columns run, and grow with how loud one speaks ([level], from 0 to 1). */
@Composable
internal fun VoiceDots(color: Color, level: Float, modifier: Modifier = Modifier, columns: Int = 13, most: Int = 7) {
    val loud by animateFloatAsState(level.coerceIn(0f, 1f), tween(120), label = "loud")
    val turn = rememberInfiniteTransition(label = "voice").animateFloat(0f, TURN, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "voice")
    Canvas(modifier) {
        val middle = (columns - 1) / 2f
        columns(columns) { i, x, step ->
            // lower at the sides
            val room = (most - 1) * (1 - abs(i - middle) / (middle + 1))
            dots(color, x, step, 1 + room * (0.3f + 0.7f * loud) * (0.5f + 0.5f * sin(turn.value - i * 0.9f)), half = i % 2 == 1)
        }
    }
}

private inline fun DrawScope.columns(count: Int, draw: (Int, Float, Float) -> Unit) {
    val step = size.width / count
    repeat(count) { draw(it, step * (it + 0.5f), step) }
}

/** [many] dots around the middle; the ones at the two ends are as big as the part of them there is. A column in two is half a step lower, as in a honeycomb. */
private fun DrawScope.dots(color: Color, x: Float, step: Float, many: Float, half: Boolean) {
    val rows = ceil(many / 2).toInt() + 1
    for (row in -rows..rows) {
        val far = row + if (half) 0.5f else 0f
        val part = (many / 2 + 0.5f - abs(far)).coerceIn(0f, 1f)
        if (part > 0) drawCircle(color, step * 0.38f * part, Offset(x, size.height / 2 + far * step))
    }
}
