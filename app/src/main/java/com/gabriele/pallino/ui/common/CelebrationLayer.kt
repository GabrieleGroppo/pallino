package com.gabriele.pallino.ui.common

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Between the celebrations and Focus's Pallino: it hops at each one, and leaves its square for the rockets. */
@Stable
class CelebrationStage {
    /** While Pallino is out shooting its rockets: Focus's square is empty. */
    var performing by mutableStateOf(false)
    /** How many celebrations there have been. */
    var cheers by mutableIntStateOf(0)
}

/** The [CelebrationStage] of the app, null where none is provided (a screen on its own in a test). */
val LocalCelebrationStage = staticCompositionLocalOf<CelebrationStage?> { null }

private const val MAX_PLAYING = 3

/**
 * The celebrations of [celebrations] over the whole app: confetti, or Pallino's rockets. They take no touch, so the
 * screen under them keeps working, and they are composed only while they play. None with the phone's animations off.
 */
@Composable
fun CelebrationLayer(celebrations: Celebrations, stage: CelebrationStage, modifier: Modifier = Modifier) {
    val current by celebrations.current.collectAsStateWithLifecycle()
    val playing = remember { mutableStateListOf<Celebration>() }
    LaunchedEffect(current) {
        val c = current ?: return@LaunchedEffect
        celebrations.shown(c.id)
        if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        stage.cheers++
        // one show of rockets at a time: another tick meanwhile has its confetti
        val rockets = c.rockets && playing.none { it.rockets }
        if (playing.size >= MAX_PLAYING) playing.removeAt(0)
        playing.add(c.copy(rockets = rockets))
    }
    if (playing.isEmpty()) return
    Box(modifier.fillMaxSize()) {
        playing.forEach { c ->
            key(c.id) {
                if (c.rockets) RocketShow(stage) { playing.remove(c) } else ConfettiBurst { playing.remove(c) }
            }
        }
    }
}

// ---------------------------------------------------------------- confetti

private val CONFETTI = arrayOf(
    Mascot.Head, Color(0xFFFF7A6B), Color(0xFFFFC94D), Color(0xFF3FCF9E), Color(0xFF58B4EE), Color(0xFFAE8BF0),
)

/** Air slows the confetti down: per second. */
private const val DRAG = 2.4f

/**
 * Confetti, worked out from the time alone: each piece starts at x, y with a speed, slowed by the air and pulled down
 * to a slow fall, swaying and turning over as it goes. Made once per burst; a frame allocates nothing.
 */
private class Confetti(val n: Int, random: Random, start: (Int, FloatArray) -> Unit) {
    val x = FloatArray(n); val y = FloatArray(n); val vx = FloatArray(n); val vy = FloatArray(n)
    val w = FloatArray(n); val h = FloatArray(n); val round = BooleanArray(n); val colour = IntArray(n)
    val rot = FloatArray(n); val spin = FloatArray(n); val flip = FloatArray(n); val phase = FloatArray(n)
    val sway = FloatArray(n); val swayRate = FloatArray(n); val delay = FloatArray(n); val life = FloatArray(n)
    /** Downwards, in pixels per second squared. */
    var gravity = 0f

    init {
        val s = FloatArray(4)
        for (i in 0 until n) {
            start(i, s)
            x[i] = s[0]; y[i] = s[1]; vx[i] = s[2]; vy[i] = s[3]
            round[i] = random.nextFloat() < 0.3f
            colour[i] = random.nextInt(CONFETTI.size)
            rot[i] = random.nextFloat() * 360f
            spin[i] = (120f + random.nextFloat() * 480f) * (if (random.nextBoolean()) 1 else -1)
            flip[i] = 4f + random.nextFloat() * 6f
            phase[i] = random.nextFloat() * 2f * PI.toFloat()
            swayRate[i] = 3f + random.nextFloat() * 4f
            life[i] = 2.2f + random.nextFloat() * 0.6f
        }
    }

    /** Sizes, sway and delays in pixels and seconds. */
    fun sized(dp: Float, random: Random, maxDelay: Float): Confetti {
        for (i in 0 until n) {
            w[i] = (if (round[i]) 6.5f + random.nextFloat() * 2f else 7f + random.nextFloat() * 4f) * dp
            h[i] = if (round[i]) w[i] else (3.5f + random.nextFloat() * 1.5f) * dp
            sway[i] = (6f + random.nextFloat() * 12f) * dp
            delay[i] = random.nextFloat() * maxDelay
        }
        return this
    }

    val length: Float get() = (0 until n).maxOf { delay[it] + life[it] }

    fun draw(scope: DrawScope, t: Float) = with(scope) {
        val fall = gravity / DRAG
        for (i in 0 until n) {
            val s = t - delay[i]
            if (s <= 0f || s >= life[i]) continue
            val e = (1f - exp(-DRAG * s)) / DRAG
            val px = x[i] + vx[i] * e + sway[i] * sin(swayRate[i] * s + phase[i]) * min(1f, s * 1.6f)
            val py = y[i] + (vy[i] - fall) * e + fall * s
            val alpha = ((life[i] - s) / 0.5f).coerceIn(0f, 1f)
            val turn = abs(cos(flip[i] * s + phase[i])).coerceAtLeast(0.2f)
            val c = CONFETTI[colour[i]]
            if (round[i]) {
                drawCircle(c, w[i] * 0.5f, Offset(px, py), alpha = alpha)
            } else withTransform({
                rotate(rot[i] + spin[i] * s, Offset(px, py))
                scale(1f, turn, Offset(px, py))
            }) {
                drawRect(c, Offset(px - w[i] / 2f, py - h[i] / 2f), Size(w[i], h[i]), alpha = alpha)
            }
        }
    }
}

/** Two cannons in the bottom corners, shooting up and across. */
private fun cannons(size: Size, dp: Float, random: Random): Confetti {
    val height = size.height
    return Confetti(88, random) { i, s ->
        val left = i % 2 == 0
        val angle = (50f + random.nextFloat() * 28f) * PI.toFloat() / 180f
        val speed = height * (1.45f + random.nextFloat() * 0.9f)
        s[0] = if (left) -8f * dp else size.width + 8f * dp
        s[1] = height * 0.9f
        s[2] = cos(angle) * speed * (if (left) 1 else -1)
        s[3] = -sin(angle) * speed
    }.sized(dp, random, 0.15f).apply { gravity = height * 0.5f }
}

/** A burst from [at], every way and a little upwards. */
private fun burst(at: Offset, size: Size, dp: Float, random: Random, count: Int): Confetti {
    val height = size.height
    return Confetti(count, random) { _, s ->
        val angle = random.nextFloat() * 2f * PI.toFloat()
        val speed = height * (0.35f + random.nextFloat() * 0.55f)
        s[0] = at.x; s[1] = at.y
        s[2] = cos(angle) * speed
        s[3] = sin(angle) * speed - height * 0.3f
    }.sized(dp, random, 0.05f).apply { gravity = height * 0.45f }
}

/** A task done: confetti from both bottom corners. */
@Composable
private fun ConfettiBurst(onEnd: () -> Unit) {
    val time = remember { Animatable(0f) }
    val pieces = remember { arrayOfNulls<Confetti>(1) }
    val dp = LocalDensity.current.density
    LaunchedEffect(Unit) {
        time.animateTo(3.1f, tween(3100, easing = LinearEasing))
        onEnd()
    }
    Canvas(Modifier.fillMaxSize()) {
        val c = pieces[0] ?: cannons(size, dp, Random).also { pieces[0] = it }
        c.draw(this, time.value)
    }
}

// ---------------------------------------------------------------- rockets

/** When the show's moments come, in seconds. */
private object Show {
    const val RISE = 0.45f
    /** The thoughts that escape: the two beside the white one, then the white one. */
    val RUNAWAYS = intArrayOf(1, 2, 0)
    const val ESCAPE = 0.45f
    const val ESCAPE_FOR = 0.55f
    const val LAUNCH = 0.8f
    const val LAUNCH_EVERY = 0.17f
    const val FLIGHT = 0.48f
    val LAST_HIT = LAUNCH + LAUNCH_EVERY * 2 + FLIGHT
    const val REGROW = 2.2f
    const val LEAVE = 2.6f
    const val END = 3.05f
}

private val SMOKE = Color(0xFFD9CFC3)
private val FLAME = Color(0xFFFF9F43)
private val FLAME_CORE = Color(0xFFFFE066)
private val NOSE = Color(0xFFFF7A6B)
private val DONE = Color(0xFF3FCF9E)

private fun ease(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
private fun back(t: Float): Float {
    val c = 1.9f
    val p = t - 1f
    return 1f + (c + 1f) * p * p * p + c * p * p
}
private fun clamp01(t: Float) = t.coerceIn(0f, 1f)
private fun pulse(t: Float, length: Float) = if (t in 0f..length) sin(PI.toFloat() * t / length) else 0f

/** The rocket's shapes, pointing right, in dp: its body from -9 to 13. */
private class RocketPaths {
    val nose = Path().apply { moveTo(6f, -4f); quadraticTo(11f, -3f, 13f, 0f); quadraticTo(11f, 3f, 6f, 4f); close() }
    val fins = Path().apply {
        moveTo(-5f, -4f); lineTo(-11f, -8f); lineTo(-9f, -4f); close()
        moveTo(-5f, 4f); lineTo(-11f, 8f); lineTo(-9f, 4f); close()
    }
}

/**
 * Every few tasks: Pallino comes up from the bottom in its night square, the thoughts above its head (the tasks) try
 * to escape, it shoots a rocket from its head at each, and each one hit is done.
 */
@Composable
private fun RocketShow(stage: CelebrationStage, onEnd: () -> Unit) {
    val time = remember { Animatable(0f) }
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density).toFloat()
    val bottom = WindowInsets.navigationBars.getBottom(density).toFloat()
    val mascot = remember { MascotPaths() }
    val rocket = remember { RocketPaths() }
    val dots = remember { FloatArray(DOT_COUNT) { 1f } }
    val confetti = remember { arrayOfNulls<Confetti>(1) }
    DisposableEffect(Unit) {
        stage.performing = true
        onDispose { stage.performing = false }
    }
    LaunchedEffect(Unit) {
        time.animateTo(Show.END, tween((Show.END * 1000).toInt(), easing = LinearEasing))
        onEnd()
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val dp = density.density
        val w = size.width
        val h = size.height
        // Pallino comes up from the bottom, and goes back down; it stops above the bottom bar and a toast over it
        val side = 128f * dp
        val boxLeft = (w - side) / 2f
        val rest = h - bottom - 164f * dp - side
        val boxTop = rest + when {
            t < Show.RISE -> (1f - back(t / Show.RISE)) * (h - rest)
            t > Show.LEAVE -> clamp01((t - Show.LEAVE) / (Show.END - Show.LEAVE - 0.05f)).let { it * it } * (h - rest + 8f * dp)
            else -> 0f
        }
        val u = side / 120f
        val head = Offset(boxLeft + 60f * u, boxTop + 66f * u)

        // where the runaways go: up and around Pallino, below the toast
        val sky = maxOf(h * 0.3f, top + 190f * dp)
        fun goal(k: Int): Offset = when (k) {
            0 -> Offset(w * 0.2f, sky + (h - sky) * 0.32f)
            1 -> Offset(w * 0.8f, sky + (h - sky) * 0.18f)
            else -> Offset(w * 0.5f, sky)
        }
        fun hitAt(k: Int) = Show.LAUNCH + Show.LAUNCH_EVERY * k + Show.FLIGHT
        /** Where runaway [k] is at [now]. */
        fun runaway(k: Int, now: Float = t): Offset {
            val i = Show.RUNAWAYS[k]
            val home = Offset(boxLeft + DOTS[i * 4] * u, boxTop + DOTS[i * 4 + 1] * u)
            val begin = Show.ESCAPE + k * 0.06f
            if (now < begin) {
                // trembling, about to go
                val shake = if (now > 0.25f) sin(now * 90f + k * 2f) * 1.3f * dp else 0f
                return home + Offset(shake, 0f)
            }
            val p = clamp01((now - begin) / Show.ESCAPE_FOR)
            val to = goal(k)
            val away = to - home
            val across = Offset(-away.y, away.x) / (away.getDistance().coerceAtLeast(1f))
            val zigzag = across * (sin(p * PI.toFloat() * 3f) * 16f * dp * (1f - p))
            // there, it still tries to get away
            val hover = Offset(sin(now * 6f + k) * 6f * dp, cos(now * 5f + k * 1.7f) * 5f * dp) * p
            return home + away * ease(p) + zigzag + hover
        }
        fun runawayRadius(k: Int): Float {
            val i = Show.RUNAWAYS[k]
            val p = ease(clamp01((t - Show.ESCAPE - k * 0.06f) / Show.ESCAPE_FOR))
            val big = (if (i == 0) 18f else 13f) * dp
            return DOTS[i * 4 + 2] * u + (big - DOTS[i * 4 + 2] * u) * p
        }

        // the night square it comes up in, as on the icon
        drawRoundRect(Color.Black.copy(alpha = 0.16f), Offset(boxLeft, boxTop + 4f * dp), Size(side, side), CornerRadius(side * 0.225f))
        drawRoundRect(Mascot.Night, Offset(boxLeft, boxTop), Size(side, side), CornerRadius(side * 0.225f))

        // Pallino: surprised, then worried as its thoughts run away, aiming, and happy once they are all done
        val face = when {
            t < 0.3f -> CalmFace
            t < 0.75f -> mix(CalmFace, WorriedFace, clamp01((t - 0.3f) / 0.12f))
            t < Show.LAST_HIT -> mix(WorriedFace, CalmFace, clamp01((t - 0.75f) / 0.12f))
            else -> mix(CalmFace, HappyFace, clamp01((t - Show.LAST_HIT) / 0.15f))
        }
        val next = (0 until 3).firstOrNull { t < hitAt(it) }
        val gaze = next?.let { k ->
            val d = runaway(k) - head
            d / d.getDistance().coerceAtLeast(1f) * 2.2f
        } ?: Offset.Zero
        var stretch = 0f
        for (k in 0 until 3) stretch -= 0.14f * pulse(t - (Show.LAUNCH + Show.LAUNCH_EVERY * k), 0.18f)
        val hop = pulse(t - Show.LAST_HIT - 0.05f, 0.45f)
        for (k in 0 until 3) {
            val i = Show.RUNAWAYS[k]
            dots[i] = if (t < Show.REGROW) 0f else back(clamp01((t - Show.REGROW - k * 0.08f) / 0.3f)).coerceAtLeast(0f)
        }
        drawPallino(mascot, face, Offset(boxLeft, boxTop), side, gaze = gaze, hop = hop, stretch = stretch, dots = dots)

        for (k in 0 until 3) {
            val i = Show.RUNAWAYS[k]
            val hit = hitAt(k)
            if (t < hit) {
                // the runaway, with a frightened look back
                val at = runaway(k)
                val r = runawayRadius(k)
                drawCircle(if (i == 0) Mascot.Dot else Mascot.Head, r, at, alpha = DOTS[i * 4 + 3])
                if (r > 5f * dp) {
                    val look = (head - at).let { it / it.getDistance().coerceAtLeast(1f) } * (r * 0.12f)
                    drawCircle(Mascot.Night, r * 0.13f, at + Offset(-r * 0.32f, -r * 0.08f) + look)
                    drawCircle(Mascot.Night, r * 0.13f, at + Offset(r * 0.32f, -r * 0.08f) + look)
                }
                // its rocket
                val launch = Show.LAUNCH + Show.LAUNCH_EVERY * k
                if (t >= launch) drawRocket(rocket, head, at, (t - launch) / Show.FLIGHT, k, t, dp * 1.2f)
            } else {
                drawDone(hit, t, runaway(k, hit), if (i == 0) 20f * dp else 14f * dp, dp, i == 0)
            }
        }
        // the white one goes up in confetti
        val last = Show.LAST_HIT
        if (t >= last) {
            val c = confetti[0] ?: burst(runaway(2, last), size, dp, Random, 48).also { confetti[0] = it }
            c.draw(this, t - last)
        }
    }
}

/**
 * A rocket [p] of the way (0 to 1, gathering speed) from Pallino's [head] to [to], [k]th of three: they spread out
 * and come back on their runaway. Behind it, its flame and smoke.
 */
private fun DrawScope.drawRocket(paths: RocketPaths, head: Offset, to: Offset, p: Float, k: Int, t: Float, unit: Float) {
    val dist = (to - head).getDistance()
    val bend = head + Offset((k - 1) * dist * 0.35f, -dist * 0.55f)
    fun at(s: Float): Offset {
        val e = 0.2f * s + 0.8f * s * s
        val a = 1f - e
        return head * (a * a) + bend * (2f * a * e) + to * (e * e)
    }
    val s = clamp01(p)
    // smoke where it has been
    for (j in 7 downTo 1) {
        val back = s - j * 0.045f
        if (back <= 0f) continue
        drawCircle(SMOKE, (2f + j * 0.9f) * unit, at(back), alpha = 0.32f * (1f - j / 8f))
    }
    val here = at(s)
    val ahead = at(min(1f, s + 0.02f))
    val dir = if (ahead == here) to - head else ahead - here
    val angle = atan2(dir.y, dir.x) * 180f / PI.toFloat()
    // out of the head: it comes up small
    val grow = 0.4f + 0.6f * clamp01(s / 0.12f)
    val flicker = 0.75f + 0.25f * sin(t * 70f + k * 2f)
    withTransform({
        translate(here.x, here.y)
        rotate(angle, Offset.Zero)
        scale(unit * grow, unit * grow, Offset.Zero)
    }) {
        drawOval(FLAME, Offset(-9f - 10f * flicker, -2.8f), Size(10f * flicker + 2f, 5.6f))
        drawOval(FLAME_CORE, Offset(-9f - 6f * flicker, -1.6f), Size(6f * flicker + 1f, 3.2f))
        drawPath(paths.fins, Mascot.Head)
        drawRoundRect(Color.White, Offset(-9f, -4f), Size(16f, 8f), CornerRadius(4f))
        drawPath(paths.nose, NOSE)
        drawCircle(Mascot.Night, 1.9f, Offset(1f, 0f))
    }
}

private val CheckStroke = StrokeCap.Round

/**
 * A runaway hit at [hit]: a ring and sparks where it was, and a tick that pops up and fades. [big] for the white one.
 */
private fun DrawScope.drawDone(hit: Float, t: Float, at: Offset, radius: Float, dp: Float, big: Boolean) {
    val q = t - hit
    if (q < 0f || q > 1.05f) return
    if (q < 0.32f) {
        val f = q / 0.32f
        drawCircle(Color.White, radius * (1f + f * 1.4f), at, alpha = 0.8f * (1f - f), style = Stroke(width = 3f * dp))
        for (j in 0 until 8) {
            val a = j * PI.toFloat() / 4f + (if (big) 0.2f else 0f)
            val d = radius + 36f * dp * ease(f)
            drawCircle(if (j % 2 == 0) FLAME_CORE else Mascot.Head, 3f * dp * (1f - f), at + Offset(cos(a) * d, sin(a) * d))
        }
    }
    val pop = if (q < 0.25f) back(q / 0.25f) else 1f
    val alpha = 1f - clamp01((q - 0.75f) / 0.3f)
    val r = radius * pop
    drawCircle(DONE, r, at, alpha = alpha)
    val stroke = (if (big) 4.5f else 3.2f) * dp
    val a = at + Offset(-r * 0.42f, r * 0.02f)
    val b = at + Offset(-r * 0.1f, r * 0.34f)
    val c = at + Offset(r * 0.45f, -r * 0.3f)
    drawLine(Color.White, a, b, strokeWidth = stroke, cap = CheckStroke, alpha = alpha)
    drawLine(Color.White, b, c, strokeWidth = stroke, cap = CheckStroke, alpha = alpha)
}
