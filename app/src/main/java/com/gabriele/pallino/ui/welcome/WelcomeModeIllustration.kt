package com.gabriele.pallino.ui.welcome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.gabriele.pallino.R
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.common.DOTS
import com.gabriele.pallino.ui.common.DOT_COUNT

/** The same mascot on both choices; only the online one sends its dots up into a cloud. */
@Composable
internal fun WelcomeModeIllustration(online: Boolean, ink: Color, modifier: Modifier = Modifier, animate: Boolean = true) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val flight: State<Float>? = if (online && animate && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
        rememberInfiniteTransition(label = "cloud dots").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ascending dots",
        )
    } else null
    Box(modifier) {
        Image(painterResource(R.drawable.pallino_thinking_head), contentDescription = null, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val side = minOf(size.width, size.height)
            val origin = Offset((size.width - side) / 2f, (size.height - side) / 2f)
            // Match the existing mascot's 120 x 120 viewport, including on narrow cards.
            scale(side / 120f, pivot = origin) {
                fun dot(x: Float, y: Float, radius: Float, alpha: Float = 1f) =
                    drawCircle(ink.copy(alpha = alpha), radius, origin + Offset(x, y))
                if (online) {
                    for (i in 0..4) {
                        val progress = ((flight?.value ?: 0.35f) + i / 5f) % 1f
                        val x = 60f + (i - 2) * 9f * (1f - progress)
                        val alpha = (progress / 0.15f).coerceAtMost(1f) * ((1f - progress) / 0.22f).coerceAtMost(1f)
                        dot(x, 69f - progress * 37f, (3.6f - i * 0.35f) * (1f - progress * 0.35f), alpha)
                    }
                } else {
                    // the icon's thoughts (DOTS), a little fainter than the white one
                    for (i in 0 until DOT_COUNT) {
                        val b = i * 4
                        dot(DOTS[b], DOTS[b + 1], DOTS[b + 2], if (i == 0) 1f else DOTS[b + 3] * 0.8f)
                    }
                }
            }
        }
        if (online) Layout(content = { Icon(AppIcons.Cloud, contentDescription = null, tint = ink) }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
            val side = minOf(constraints.maxWidth, constraints.maxHeight)
            val cloud = measurables.single().measure(androidx.compose.ui.unit.Constraints.fixed(side * 60 / 120, side * 40 / 120))
            layout(constraints.maxWidth, constraints.maxHeight) {
                cloud.placeRelative((constraints.maxWidth - cloud.width) / 2, (constraints.maxHeight - side) / 2)
            }
        }
    }
}
