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
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceIndex
import com.gabriele.pallino.data.spaceOf

@Composable
internal fun SpaceDots(count: Int, current: Int, color: Color, names: List<String>, onPick: (Int) -> Unit, modifier: Modifier) {
    val slot = 24.dp
    val gap = 6.dp
    val latestCurrent by rememberUpdatedState(current)
    val latestPick by rememberUpdatedState(onPick)
    Column(
        modifier
            .width(36.dp)
            .pointerInput(count) {
                val step = (slot + gap).toPx()
                fun at(y: Float) = (y / step).toInt().coerceIn(0, count - 1)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var shown = latestCurrent
                    fun pick(y: Float) {
                        val i = at(y)
                        if (i != shown) {
                            shown = i
                            latestPick(i)
                        }
                    }
                    pick(down.position.y)
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        pick(c.position.y)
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
            },
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(count) { i ->
            Box(Modifier.height(slot).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val h by animateDpAsState(if (i == current) 24.dp else 8.dp, label = "dot")
                Box(
                    Modifier
                        .width(8.dp)
                        .height(h)
                        .background(if (i == current) color else color.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

/** A narrow, dedicated gesture target: list scrolling and task swipes outside it keep their usual meaning. */
@Composable
internal fun SpaceNavigationRail(
    scope: SpaceId?, onPick: (SpaceId?) -> Unit, modifier: Modifier = Modifier, includeAllSpaces: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val color = spaceOf(scope)?.ink ?: Ink.Accent
    val offset = if (includeAllSpaces) 1 else 0
    val current = spaceIndex(scope)
    SpaceDots(
        count = Spaces.size + offset, current = current + offset, color = color,
        names = (if (includeAllSpaces) listOf("All spaces") else emptyList()) + Spaces.map { it.name },
        onPick = { index ->
            val chosen = index - offset
            if (chosen != current) {
                onPick(Spaces.getOrNull(chosen)?.id)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        },
        modifier = modifier.background(Ink.Elevated, RoundedCornerShape(24.dp))
            .border(1.dp, Ink.Line, RoundedCornerShape(24.dp)).padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
