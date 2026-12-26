package me.pallino.ui.common

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import me.pallino.ui.theme.Ink

/** What the desert adds to the mascot's colours: they read on a light page and on a dark one. */
private object Desert {
    val Sun = Color(0xFFEDB973)
    val Cactus = Color(0xFF809A72)
    val Weed = Color(0xFFA88A66)
}

/** The scene's box, and how far down its top is: the web draws the same one (web/src/lib/ui/components/EmptyDesert.svelte). */
private const val WIDTH = 320f
private const val HEIGHT = 130f
private const val TOP = 36f

/** Where Pallino's 120 x 120 box is, and where the tumbleweed stops. */
private val PALLINO = Offset(74f, 28f)
private const val PALLINO_SIDE = 141.6f
private val WEED = Offset(216f, 133f)
private const val WEED_RADIUS = 14f
/** How far to the right the tumbleweed starts. */
private const val ROLL = 84f

/** The tumbleweed's twigs: x, y and radius of each ring, from its middle. */
private val TWIGS = floatArrayOf(0f, 0f, 14f, 3f, -3f, 9.6f, -4f, 2f, 9f, 2f, 5f, 8f, -2f, -5f, 7f)

private class DesertPaths {
    val dunes = path("M14 142Q62 112 112 132T214 124T306 142Z")
    val sand = path("M4 150Q4 141 40 139Q160 131 280 139Q316 141 316 150Q316 163 160 163T4 150Z")
    val trunk = path("M66 142V82")
    val arms = path("M66 120H54Q48 120 48 114V103M66 110H78Q84 110 84 104V95")
    val farTrunk = path("M292 141V112")
    val farArms = path("M292 130H286Q282 130 282 126V121M292 126H298Q302 126 302 122V118")
    val wind = path("M238 127H250M241 136H258")

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
}

private fun round(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/**
 * A desert with nobody in it but Pallino, for a page with nothing to do: its white thought is the sun, and a tumbleweed
 * rolls in as it opens and stops there. Then it draws no frame, and with the phone's animations off it is still at once.
 */
@Composable
fun EmptyDesert(modifier: Modifier = Modifier) {
    val desert = remember { DesertPaths() }
    val mascot = remember { MascotPaths() }
    // every thought but the first, which is the sun here
    val thoughts = remember { FloatArray(DOT_COUNT) { if (it == 0) 0f else 1f } }
    val roll = remember { Animatable(if (ValueAnimator.areAnimatorsEnabled()) 1f else 0f) }
    LaunchedEffect(Unit) { roll.animateTo(0f, tween(2600, easing = LinearOutSlowInEasing)) }
    val far = Ink.Chip
    val sand = Ink.NeutralContainer
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT).semantics { contentDescription = "Nothing to do"; role = Role.Image }) {
        val unit = size.width / WIDTH
        withTransform({
            scale(unit, unit, pivot = Offset.Zero)
            translate(0f, -TOP)
        }) {
            drawPath(desert.dunes, far)
            drawPath(desert.sand, sand)
            drawPath(desert.trunk, Desert.Cactus, style = round(13f))
            drawPath(desert.arms, Desert.Cactus, style = round(8.5f))
            drawPath(desert.farTrunk, Desert.Cactus, style = round(8f))
            drawPath(desert.farArms, Desert.Cactus, style = round(5.5f))
            val scale = PALLINO_SIDE / 120f
            drawCircle(Desert.Sun, DOTS[2] * scale, PALLINO + Offset(DOTS[0], DOTS[1]) * scale)
            // it looks at the tumbleweed
            drawPallino(mascot, CalmFace, PALLINO, PALLINO_SIDE, gaze = Offset(2f, 0.4f), dots = thoughts)
            drawPath(desert.wind, Desert.Weed, alpha = 0.55f * (1f - roll.value), style = round(2f))
            drawWeed(roll.value * ROLL)
        }
    }
}

/** The tumbleweed, [away] to the right of where it stops, turned as much as it still has to roll. */
private fun DrawScope.drawWeed(away: Float) = withTransform({
    translate(WEED.x + away, WEED.y)
    rotate(Math.toDegrees((away / WEED_RADIUS).toDouble()).toFloat(), pivot = Offset.Zero)
}) {
    for (i in TWIGS.indices step 3) drawCircle(Desert.Weed, TWIGS[i + 2], Offset(TWIGS[i], TWIGS[i + 1]), style = Stroke(1.9f))
}
