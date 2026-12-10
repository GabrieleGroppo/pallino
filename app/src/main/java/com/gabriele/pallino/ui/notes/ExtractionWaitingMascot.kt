package com.gabriele.pallino.ui.notes

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.AnimatedVectorDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gabriele.pallino.R
import com.gabriele.pallino.ui.AppIcons

/**
 * Native vector particles: no Compose frame clock, recomposition loop or bitmap frames. [inCloud] says the note is
 * being read in the cloud (Google AI Studio), not on the phone.
 */
@Composable
internal fun ExtractionWaitingMascot(colour: Color, inCloud: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PallinoThinking(colour, Modifier.size(140.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inCloud) Icon(AppIcons.Cloud, null, modifier = Modifier.size(20.dp))
            Text(if (inCloud) "Extracting in the cloud…" else "Extracting on this device…", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Pallino with its dots going round, in [colour]: while AI works (Extract, Prettify). Its size is [modifier]'s. */
@Composable
internal fun PallinoThinking(colour: Color, modifier: Modifier = Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    AndroidView(
        modifier = modifier.semantics { contentDescription = "Pallino thinking" },
        factory = { MascotView(it, lifecycle, colour.toArgb()) },
        update = { it.setColour(colour.toArgb()) },
        onRelease = { it.release() },
    )
}

/** Start only after ImageView owns the fully mutated/tinted drawable and is attached to a window. */
private class MascotView(context: Context, private val lifecycle: Lifecycle, colour: Int) : FrameLayout(context) {
    private val dots = (context.getDrawable(R.drawable.pallino_thinking_animated) as AnimatedVectorDrawable).apply { mutate() }
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> startIfVisible()
            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> dots.stop()
            else -> Unit
        }
    }

    init {
        dots.setTint(colour)
        addView(ImageView(context).apply { setImageResource(R.drawable.pallino_thinking_head) }, LayoutParams(-1, -1))
        addView(ImageView(context).apply { setImageDrawable(dots) }, LayoutParams(-1, -1))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        lifecycle.addObserver(observer)
    }

    fun setColour(colour: Int) { dots.setTint(colour) }

    private fun startIfVisible() {
        if (isAttachedToWindow && windowVisibility == View.VISIBLE && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && ValueAnimator.areAnimatorsEnabled()) {
            dots.start()
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); startIfVisible() }
    override fun onDetachedFromWindow() { dots.stop(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) startIfVisible() else dots.stop()
    }

    fun release() { dots.stop(); lifecycle.removeObserver(observer) }
}
