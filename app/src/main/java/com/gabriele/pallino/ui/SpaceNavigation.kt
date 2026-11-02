package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId

@Composable
internal fun SpaceDots(
    count: Int, current: Int, color: Color, names: List<String>, onPick: (Int) -> Unit, modifier: Modifier, horizontal: Boolean = false,
) {
    val slot = 24.dp
    val gap = 6.dp
    val latestCurrent by rememberUpdatedState(current)
    val latestPick by rememberUpdatedState(onPick)
    // the same dots in a row (Labs: at the bottom), picked by sliding sideways
    val dots: @Composable () -> Unit = {
        repeat(count) { i ->
            val long by animateDpAsState(if (i == current) 24.dp else 8.dp, label = "dot")
            val tint = if (i == current) color else color.copy(alpha = 0.6f)
            if (horizontal) {
                Box(Modifier.width(slot).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Box(Modifier.height(8.dp).width(long).background(tint, RoundedCornerShape(4.dp)))
                }
            } else {
                Box(Modifier.height(slot).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(8.dp).height(long).background(tint, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
    val gestures = modifier
            .then(if (horizontal) Modifier.height(36.dp) else Modifier.width(36.dp))
            .pointerInput(count, horizontal) {
                val step = (slot + gap).toPx()
                fun at(p: androidx.compose.ui.geometry.Offset) = ((if (horizontal) p.x else p.y) / step).toInt().coerceIn(0, count - 1)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var shown = latestCurrent
                    fun pick(p: androidx.compose.ui.geometry.Offset) {
                        val i = at(p)
                        if (i != shown) {
                            shown = i
                            latestPick(i)
                        }
                    }
                    pick(down.position)
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        pick(c.position)
                        c.consume()
                        if (!c.pressed) break
                    }
                }
            }
            .semantics {
                contentDescription = "Space: ${names.getOrNull(current)}, ${current + 1} of $count. Tap or slide to change."
                customActions = listOf(CustomAccessibilityAction("Previous space") {
                    latestPick((latestCurrent - 1 + count) % count)
                    true
                })
                onClick(label = "Next space") {
                    latestPick((latestCurrent + 1) % count)
                    true
                }
            }
    if (horizontal) {
        Row(gestures, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) { dots() }
    } else {
        Column(gestures, verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) { dots() }
    }
}

/** A narrow, dedicated gesture target: list scrolling and task swipes outside it keep their usual meaning. */
@Composable
internal fun SpaceNavigationRail(
    spaces: List<Space>, scope: SpaceId?, onPick: (SpaceId?) -> Unit, modifier: Modifier = Modifier, includeAllSpaces: Boolean = true,
    horizontal: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val current = spaces.indexOfFirst { it.id == scope }
    val color = spaces.getOrNull(current)?.ink ?: Ink.Accent
    val offset = if (includeAllSpaces) 1 else 0
    SpaceDots(
        count = spaces.size + offset, current = current + offset, color = color,
        names = (if (includeAllSpaces) listOf("All spaces") else emptyList()) + spaces.map { it.name },
        onPick = { index ->
            val chosen = index - offset
            if (chosen != current) {
                onPick(spaces.getOrNull(chosen)?.id)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        },
        modifier = modifier.background(Ink.Elevated, RoundedCornerShape(24.dp))
            .border(1.dp, Ink.Line, RoundedCornerShape(24.dp))
            .padding(horizontal = if (horizontal) 10.dp else 4.dp, vertical = if (horizontal) 4.dp else 8.dp),
        horizontal = horizontal,
    )
}
