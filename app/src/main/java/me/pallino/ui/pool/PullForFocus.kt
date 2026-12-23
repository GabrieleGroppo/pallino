package me.pallino.ui.pool

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.common.pullDown
import me.pallino.ui.theme.Ink

/** How far the list is pulled for Focus: more than twice what a pull to refresh takes, so scrolling back up never does it. */
private val FocusPull = 180.dp

/** The room the list leaves for the word, when it has been pulled all the way. */
private val Room = 72.dp

/** The list ([content]), pulled down from its top and on: it makes room for the word Focus and then, with a tick, only what can't wait is left. */
@Composable
internal fun PullForFocus(on: Boolean, onFocus: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val haptic = LocalHapticFeedback.current
    var pulled by remember { mutableFloatStateOf(0f) }
    // under the finger as it moves, back on its own when it is lifted
    val at by animateFloatAsState(pulled, if (pulled > 0f) snap() else spring(), label = "pulled for focus")
    Box(modifier.pullDown(enabled = on, distance = FocusPull, onPulled = { pulled = it }) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); pulled = 0f; onFocus() }) {
        if (at > 0f) Row(
            Modifier.align(Alignment.TopCenter).height(Room).graphicsLayer { alpha = at; translationY = (at - 1f) * size.height / 2; scaleX = 0.8f + at * 0.2f; scaleY = scaleX },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Focus, null, tint = Ink.Text, modifier = Modifier.size(24.dp))
            Text("Focus", color = Ink.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = at * Room.toPx() }, content = content)
    }
}
