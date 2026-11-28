package com.gabriele.pallino.ui.common

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import com.gabriele.pallino.logic.focus.Mood
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** The colours of the official mascot (pallino-icon/README.md), and the few its moods add. */
internal object Mascot {
    /** The icon's night, and the eyes and mouth. */
    val Night = Color(0xFF3B2F25)
    val Head = Color(0xFFCBAE8B)
    /** The different dot. */
    val Dot = Color.White
    val Blush = Color(0xFFE8927C)
    val Drop = Color(0xFF8CCBEB)
    val Tongue = Color(0xFFD8705F)
}

/**
 * The thoughts above the head, as in pallino-icon/svg/icon.svg (a 120 × 120 box): x, y, radius and alpha of each; the
 * first is the white one.
 */
internal val DOTS = floatArrayOf(
    60f, 47f, 9f, 1f,
    42f, 52f, 5f, 1f,
    78f, 52f, 5f, 1f,
    50f, 30f, 4f, 1f,
    32f, 36f, 3.5f, 0.7f,
    88f, 36f, 3.5f, 0.7f,
    70f, 27f, 3f, 0.7f,
    60f, 17f, 2.5f, 0.5f,
)
internal const val DOT_COUNT = 8

/**
 * A face of Pallino's, in the units of the icon's 120 × 120 box. The mouth goes from corner to corner ([mouthWidth]
 * either side of the middle, [mouthLift] up) by an upper and a lower lip bulging up and down; [mouthFill] 0 leaves it
 * hollow, the icon's ring. [eyeSmile] pushes the cheeks up into the eyes; brows show with [browAlpha], their inner ends
 * [browTilt] up.
 */
internal data class Face(
    val mouthWidth: Float, val mouthLift: Float, val upperLip: Float, val lowerLip: Float, val mouthFill: Float,
    val eyeSize: Float, val eyeOpen: Float, val eyeSmile: Float,
    val browTilt: Float, val browAlpha: Float,
    val gazeX: Float, val gazeY: Float,
    val blush: Float,
    /** The thoughts sink (positive) or rise. */
    val dotsDrop: Float,
    val dotsAlpha: Float,
)

/** The icon's face: eyes wide open, a round mouth. */
internal val CalmFace = Face(3.2f, 0f, 3.2f, 3.2f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f)
internal val HappyFace = Face(7f, 2.2f, -1.2f, 6.5f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, -0.3f, 1f, -2f, 1f)
internal val WorriedFace = Face(3.4f, -0.6f, 1.4f, 2f, 1f, 1.12f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0.85f)
internal val SadFace = Face(5f, -2.6f, 2.4f, -1f, 1f, 0.95f, 0.72f, 0f, 0.7f, 1f, 0f, 1.3f, 0f, 5f, 0.5f)

internal fun faceOf(mood: Mood): Face = when (mood) {
    Mood.Happy -> HappyFace
    Mood.Calm -> CalmFace
    Mood.Worried -> WorriedFace
    Mood.Sad -> SadFace
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun mix(a: Face, b: Face, t: Float): Face = if (t <= 0f) a else if (t >= 1f) b else Face(
    mix(a.mouthWidth, b.mouthWidth, t), mix(a.mouthLift, b.mouthLift, t), mix(a.upperLip, b.upperLip, t),
    mix(a.lowerLip, b.lowerLip, t), mix(a.mouthFill, b.mouthFill, t),
    mix(a.eyeSize, b.eyeSize, t), mix(a.eyeOpen, b.eyeOpen, t), mix(a.eyeSmile, b.eyeSmile, t),
    mix(a.browTilt, b.browTilt, t), mix(a.browAlpha, b.browAlpha, t),
    mix(a.gazeX, b.gazeX, t), mix(a.gazeY, b.gazeY, t),
    mix(a.blush, b.blush, t), mix(a.dotsDrop, b.dotsDrop, t), mix(a.dotsAlpha, b.dotsAlpha, t),
)

/** The paths Pallino is drawn with, made once: a frame only resets the mouth's. */
internal class MascotPaths {
    /** M32 68 A28 28 0 0 0 88 68 Z, the icon's half dot. */
    val head = Path().apply {
        moveTo(88f, 68f)
        arcTo(Rect(32f, 40f, 88f, 96f), 0f, 180f, false)
        close()
    }
    val mouth = Path()
    /** A drop around the origin, its tip up. */
    val drop = Path().apply {
        moveTo(0f, -5f)
        cubicTo(1.2f, -3f, 2.2f, -1.6f, 2.2f, 0f)
        arcTo(Rect(-2.2f, -2.2f, 2.2f, 2.2f), 0f, 180f, false)
        cubicTo(-2.2f, -1.6f, -1.2f, -3f, 0f, -5f)
        close()
    }
}

private val MouthStroke = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val EYES = floatArrayOf(50f, 70f)

/**
 * Pallino in the square at [topLeft], [side] wide: the official mascot with [face], blinking ([blink] 1: shut),
 * looking aside by [gaze], [hop] up (1: its highest), stretched (positive) or squashed, a drop of [sweat] or a [tear]
 * on its way down (0 to 1, none at 0). [dots] scales each thought (null: all as in the icon).
 */
internal fun DrawScope.drawPallino(
    paths: MascotPaths, face: Face, topLeft: Offset, side: Float,
    blink: Float = 0f, gaze: Offset = Offset.Zero, hop: Float = 0f, stretch: Float = 0f,
    sweat: Float = 0f, tear: Float = 0f, dots: FloatArray? = null,
) {
    val u = side / 120f
    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(u, u, pivot = Offset.Zero)
    }) {
        val lift = -hop * 16f
        for (i in 0 until DOT_COUNT) {
            val s = dots?.get(i) ?: 1f
            if (s <= 0.01f) continue
            val b = i * 4
            // the thoughts are a little behind a hop
            drawCircle(
                if (i == 0) Mascot.Dot else Mascot.Head, DOTS[b + 2] * s, Offset(DOTS[b], DOTS[b + 1] + face.dotsDrop + lift * 0.75f),
                alpha = DOTS[b + 3] * face.dotsAlpha,
            )
        }
        withTransform({
            translate(0f, lift)
            scale(1f - stretch * 0.5f, 1f + stretch, pivot = Offset(60f, 96f))
        }) { drawFace(paths, face, blink, gaze, sweat, tear) }
    }
}

private fun DrawScope.drawFace(paths: MascotPaths, face: Face, blink: Float, gaze: Offset, sweat: Float, tear: Float) {
    drawPath(paths.head, Mascot.Head)
    val r = 3.5f * face.eyeSize
    val open = (face.eyeOpen * (1f - blink)).coerceAtLeast(0.1f)
    val gx = face.gazeX + gaze.x
    val gy = face.gazeY + gaze.y
    for (ex in EYES) {
        val cx = ex + gx
        val cy = 78f + gy
        drawOval(Mascot.Night, Offset(cx - r, cy - r * open), Size(2 * r, 2 * r * open))
        // happy: the cheeks push the eyes up into arches
        if (face.eyeSmile > 0.01f) drawCircle(Mascot.Head, r * 1.3f, Offset(cx, cy + r * (2.35f - 1.35f * face.eyeSmile)))
    }
    if (face.blush > 0.01f) {
        drawCircle(Mascot.Blush, 3.6f, Offset(42.5f, 86f), alpha = 0.55f * face.blush)
        drawCircle(Mascot.Blush, 3.6f, Offset(77.5f, 86f), alpha = 0.55f * face.blush)
    }
    if (face.browAlpha > 0.01f) {
        val y = 71.6f + gy * 0.4f
        val t = face.browTilt * 1.4f
        val brow = Mascot.Night.copy(alpha = face.browAlpha)
        drawLine(brow, Offset(45.5f + gx, y + t), Offset(54.5f + gx, y - t), strokeWidth = 1.8f, cap = StrokeCap.Round)
        drawLine(brow, Offset(65.5f + gx, y - t), Offset(74.5f + gx, y + t), strokeWidth = 1.8f, cap = StrokeCap.Round)
    }
    val m = paths.mouth
    m.reset()
    val w = face.mouthWidth
    val cy = 88f - face.mouthLift
    val left = 60f - w * 0.75f
    val right = 60f + w * 0.75f
    m.moveTo(60f - w, cy)
    m.cubicTo(left, cy - face.upperLip * 1.33f, right, cy - face.upperLip * 1.33f, 60f + w, cy)
    m.cubicTo(right, cy + face.lowerLip * 1.33f, left, cy + face.lowerLip * 1.33f, 60f - w, cy)
    m.close()
    if (face.mouthFill > 0.01f) {
        drawPath(m, Mascot.Night, alpha = face.mouthFill)
        val tongue = ((face.lowerLip - 3f) / 3f).coerceIn(0f, 1f) * face.mouthFill
        if (tongue > 0.01f) clipPath(m) { drawCircle(Mascot.Tongue, 3.4f, Offset(60f, cy + face.lowerLip + 2f), alpha = tongue) }
    }
    drawPath(m, Mascot.Night, style = MouthStroke)
    if (sweat > 0f && sweat < 1f) translate(85f - sweat * 1.5f, 70f + sweat * 9f) {
        drawPath(paths.drop, Mascot.Drop, alpha = sin(PI.toFloat() * sweat))
    }
    if (tear > 0f && tear < 1f) translate(48.5f + gx, 83f + gy + tear * 9f) {
        drawPath(paths.drop, Mascot.Drop, alpha = sin(PI.toFloat() * tear))
    }
}

/**
 * Pallino, alive: it shows [mood] (changing face smoothly), blinks and looks around now and then, sweats when
 * worried, sheds a tear when sad, hops when happy and every time [cheers] goes up. Between those moments it draws no
 * frame at all, and with the phone's animations off it keeps still. [hidden] leaves it out (while the rockets are
 * drawn over it).
 */
@Composable
fun PallinoMascot(mood: Mood, modifier: Modifier = Modifier, cheers: Int = 0, hidden: () -> Boolean = { false }) {
    val paths = remember { MascotPaths() }
    val target = faceOf(mood)
    val from = remember { mutableStateOf(target) }
    val to = remember { mutableStateOf(target) }
    val blend = remember { Animatable(1f) }
    val blink = remember { Animatable(0f) }
    val gaze = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val hop = remember { Animatable(0f) }
    val stretch = remember { Animatable(0f) }
    val sweat = remember { Animatable(0f) }
    val tear = remember { Animatable(0f) }
    val moving = remember { ValueAnimator.areAnimatorsEnabled() }

    LaunchedEffect(target) {
        if (target == to.value) return@LaunchedEffect
        from.value = mix(from.value, to.value, blend.value)
        to.value = target
        if (moving) {
            blend.snapTo(0f)
            blend.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        } else blend.snapTo(1f)
    }
    val firstCheers = remember { cheers }
    LaunchedEffect(cheers) { if (moving && cheers != firstCheers) hop(hop, stretch) }
    LaunchedEffect(mood) {
        if (!moving) return@LaunchedEffect
        endless {
            while (true) {
                delay(Random.nextLong(2200, 5200))
                blink.animateTo(1f, tween(70))
                blink.animateTo(0f, tween(110))
                val chance = Random.nextFloat()
                when (mood) {
                    Mood.Calm -> if (chance < 0.4f) glance(gaze)
                    Mood.Happy -> if (chance < 0.35f) hop(hop, stretch) else if (chance < 0.6f) glance(gaze)
                    Mood.Worried -> coroutineScope {
                        launch { glance(gaze) }
                        if (chance < 0.6f) {
                            sweat.snapTo(0f)
                            sweat.animateTo(1f, tween(1400, easing = LinearEasing))
                            sweat.snapTo(0f)
                        }
                    }
                    Mood.Sad -> if (chance < 0.45f) {
                        tear.snapTo(0f)
                        tear.animateTo(1f, tween(1600, easing = LinearEasing))
                        tear.snapTo(0f)
                    }
                }
            }
        }
    }
    Canvas(modifier) {
        if (hidden()) return@Canvas
        val side = size.minDimension
        drawPallino(
            paths, mix(from.value, to.value, blend.value), Offset((size.width - side) / 2f, (size.height - side) / 2f), side,
            blink.value, gaze.value, hop.value, stretch.value, sweat.value, tear.value,
        )
    }
}

/** A look to one side, then back. */
private suspend fun glance(gaze: Animatable<Offset, *>) {
    val side = if (Random.nextBoolean()) 2.2f else -2.2f
    gaze.animateTo(Offset(side, Random.nextFloat() * 1.2f - 0.6f), tween(180))
    delay(Random.nextLong(600, 1200))
    gaze.animateTo(Offset.Zero, tween(220))
}

/** A hop: down to gather, up, and a squash on landing. */
internal suspend fun hop(hop: Animatable<Float, *>, stretch: Animatable<Float, *>) = coroutineScope {
    stretch.animateTo(-0.16f, tween(100))
    launch {
        stretch.animateTo(0.12f, tween(150))
        stretch.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 400f))
    }
    hop.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
    hop.animateTo(0f, tween(240, easing = { it * it }))
    stretch.animateTo(-0.12f, tween(70))
    stretch.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
}

/**
 * Runs [block], which never ends, as an infinite animation: in tests, which wait for the screen to be still, it is
 * left out as Compose's own infinite animations are.
 */
private suspend fun endless(block: suspend () -> Unit) {
    val policy = coroutineContext[InfiniteAnimationPolicy]
    if (policy == null) block() else policy.onInfiniteOperation(block)
}
