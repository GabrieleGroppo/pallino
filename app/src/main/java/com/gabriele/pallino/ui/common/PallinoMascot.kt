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
    /** The head's shadow, low on the right, and the light on its cut. */
    val Shade = Color(0xFFB5946F)
    val Light = Color(0xFFDCC4A4)
    /** The different dot. */
    val Dot = Color.White
    /** The white dot's own shadow, under it. */
    val DotShade = Color(0xFFEFE5D8)
    val Blush = Color(0xFFE8927C)
    val Drop = Color(0xFF8CCBEB)
    val Tongue = Color(0xFFD8705F)
}

/**
 * The thoughts above the head, as in pallino-icon/svg/icon.svg (the icon Pop, a 120 × 120 box): x, y, radius and
 * alpha of each, on three arcs around the head; the first is the white one.
 */
internal val DOTS = floatArrayOf(
    60f, 40f, 10.5f, 1f,
    38.81f, 55.73f, 5.2f, 1f,
    81.19f, 55.73f, 5.2f, 1f,
    30.84f, 44.22f, 3.9f, 0.85f,
    89.16f, 44.22f, 3.9f, 0.85f,
    41.9f, 26.35f, 3.1f, 0.7f,
    78.1f, 26.35f, 3.1f, 0.7f,
    60f, 16f, 2.5f, 0.55f,
)
internal const val DOT_COUNT = 8

/**
 * A face of Pallino's, in the units of the icon's 120 × 120 box. The mouth goes from corner to corner ([mouthWidth]
 * either side of the middle, [mouthLift] up) by an upper and a lower lip bulging up and down; [mouthFill] 0 leaves it
 * hollow, 1 fills it as in the icon. [eyeSmile] pushes the cheeks up into the eyes; brows show with [browAlpha], their
 * inner ends [browTilt] up.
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

/** The icon's face: eyes wide open, looking up at the white dot, a small round mouth, open. */
internal val CalmFace = Face(1.65f, 0f, 2.25f, 2.25f, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f)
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
    /** The icon's half dot: centre (60, 73), radius 28.5, its corners rounded by 2.6. */
    val head = Path().apply {
        moveTo(34.1f, 73f)
        lineTo(85.9f, 73f)
        quadraticTo(88.5f, 73f, 88.38f, 75.6f)
        arcTo(Rect(31.5f, 44.5f, 88.5f, 101.5f), 5.23f, 169.54f, false)
        quadraticTo(31.5f, 73f, 34.1f, 73f)
        close()
    }
    /** The white dot's shadow: the bottom of the dot (60, 40, 10.5) out of a larger circle. */
    val dotShade = Path().apply {
        moveTo(50.23f, 43.78f)
        arcTo(Rect(49.5f, 29.5f, 70.5f, 50.5f), 158.84f, -137.68f, false)
        arcTo(Rect(46.88f, 21.9f, 73.12f, 48.14f), 41.88f, 96.24f, false)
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
/** Where the eyes, the mouth and the cheeks are in the icon Pop. */
private const val EYE_Y = 80.5f
private const val MOUTH_Y = 92.5f
private const val CHEEK_Y = 89.4f
private val CHEEKS = floatArrayOf(42.8f, 77.2f)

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
            val at = Offset(DOTS[b], DOTS[b + 1] + face.dotsDrop + lift * 0.75f)
            drawCircle(if (i == 0) Mascot.Dot else Mascot.Head, DOTS[b + 2] * s, at, alpha = DOTS[b + 3] * face.dotsAlpha)
            if (i == 0) withTransform({
                translate(at.x - DOTS[0], at.y - DOTS[1])
                scale(s, s, pivot = Offset(DOTS[0], DOTS[1]))
            }) { drawPath(paths.dotShade, Mascot.DotShade, alpha = face.dotsAlpha) }
        }
        withTransform({
            translate(0f, lift)
            scale(1f - stretch * 0.5f, 1f + stretch, pivot = Offset(60f, 101.5f))
        }) { drawFace(paths, face, blink, gaze, sweat, tear) }
    }
}

private fun DrawScope.drawFace(paths: MascotPaths, face: Face, blink: Float, gaze: Offset, sweat: Float, tear: Float) {
    drawPath(paths.head, Mascot.Head)
    clipPath(paths.head) {
        // the shadow, low on the right: the head again, a little up and left, over it
        drawRect(Mascot.Shade, Offset(31f, 73f), Size(58f, 29f))
        drawCircle(Mascot.Head, 28f, Offset(58f, 69.4f))
        drawRect(Mascot.Light, Offset(31f, 73f), Size(58f, 1.73f), alpha = 0.75f)
    }
    val r = 3.6f * face.eyeSize
    val ry = 4.2f * face.eyeSize
    val open = (face.eyeOpen * (1f - blink)).coerceAtLeast(0.1f)
    val gx = face.gazeX + gaze.x
    val gy = face.gazeY + gaze.y
    for (ex in EYES) {
        val cx = ex + gx
        val cy = EYE_Y + gy
        drawOval(Mascot.Night, Offset(cx - r, cy - ry * open), Size(2 * r, 2 * ry * open))
        // the shine, while the eye is open and not smiling
        val shine = ((open - 0.6f) / 0.4f).coerceIn(0f, 1f) * (1f - face.eyeSmile).coerceIn(0f, 1f)
        if (shine > 0.01f) drawCircle(Mascot.Dot, 1.25f * face.eyeSize, Offset(cx + 1.3f, cy - 1.6f * open), alpha = shine)
        // happy: the cheeks push the eyes up into arches
        if (face.eyeSmile > 0.01f) drawCircle(Mascot.Head, r * 1.3f, Offset(cx, cy + r * (2.35f - 1.35f * face.eyeSmile)))
    }
    // the cheeks are always pink; happy, they glow wider
    val cheek = Size(6.8f, 4.6f) * (1f + 0.25f * face.blush)
    for (x in CHEEKS) drawOval(Mascot.Blush, Offset(x - cheek.width / 2, CHEEK_Y - cheek.height / 2), cheek, alpha = 0.55f)
    if (face.browAlpha > 0.01f) {
        val y = 74.6f + gy * 0.4f
        val t = face.browTilt
        val brow = Mascot.Night.copy(alpha = face.browAlpha)
        drawLine(brow, Offset(45.5f + gx, y + t), Offset(54.5f + gx, y - t), strokeWidth = 1.8f, cap = StrokeCap.Round)
        drawLine(brow, Offset(65.5f + gx, y - t), Offset(74.5f + gx, y + t), strokeWidth = 1.8f, cap = StrokeCap.Round)
    }
    val m = paths.mouth
    m.reset()
    val w = face.mouthWidth
    val cy = MOUTH_Y - face.mouthLift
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
    if (sweat > 0f && sweat < 1f) translate(86f - sweat * 1.5f, 75f + sweat * 9f) {
        drawPath(paths.drop, Mascot.Drop, alpha = sin(PI.toFloat() * sweat))
    }
    if (tear > 0f && tear < 1f) translate(48.5f + gx, 86.5f + gy + tear * 9f) {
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
