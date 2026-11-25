package com.gabriele.pallino.ui.spaces

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.ink
import kotlin.math.max
import kotlin.math.roundToInt

/** The dots' gap from the screen's edge; the rail of the overviews draws its pill around them, [RailInset] wider. */
private val DotsMargin = 12.dp
private val RailInset = 4.dp

/**
 * Where the space dots go, on Add and (Labs) on the overviews: at the right edge, their middle at the middle of the
 * screen, so that changing tab doesn't move them. This takes all the height it is given and keeps the dots in it,
 * [bottom] above its end: with less room (the keyboard up) they stay as near the middle of the screen as they can.
 * [inset]: the room the rail's pill leaves around them, taken from the gap so the dots stay where Add has them.
 */
internal fun Modifier.spaceDotsPlace(bottom: Dp = 0.dp, inset: Dp = 0.dp): Modifier = this
    .fillMaxHeight()
    .padding(end = DotsMargin - inset, bottom = bottom)
    .layout { measurable, constraints ->
        val dots = measurable.measure(constraints.copy(minHeight = 0))
        val room = constraints.maxHeight
        layout(dots.width, room) {
            // null only while alignment lines are worked out: then the middle of the room will do
            val here = coordinates
            val middle = if (here == null) room / 2f else {
                val screen = here.findRootCoordinates()
                screen.size.height / 2f - screen.localPositionOf(here, Offset.Zero).y
            }
            dots.place(0, (middle - dots.height / 2f).roundToInt().coerceIn(0, max(0, room - dots.height)))
        }
    }

/** A narrow, dedicated gesture target for the spaces: a tap or a slide picks one, what is around keeps its gestures. */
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
                // current -1: none picked (All spaces, chosen in the menu); next goes to the first, previous to the last
                contentDescription = if (current < 0) "Space: All spaces. Tap or slide to pick one of $count."
                else "Space: ${names.getOrNull(current)}, ${current + 1} of $count. Tap or slide to change."
                customActions = listOf(CustomAccessibilityAction("Previous space") {
                    latestPick(if (latestCurrent < 0) count - 1 else (latestCurrent - 1 + count) % count)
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

/**
 * Labs: the dots of the spaces on Tasks, Notes, Focus and Timeline too, in a pill where Add has them: a tap or a slide
 * shows another space in every overview. Only the spaces: All spaces is in the menu, and with it no dot is picked.
 */
@Composable
internal fun SpaceRail(spaces: List<Space>, current: SpaceId?, onPick: (SpaceId) -> Unit, modifier: Modifier = Modifier) {
    if (spaces.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val at = spaces.indexOfFirst { it.id == current }
    SpaceDots(
        count = spaces.size, current = at, color = spaces.getOrNull(at)?.ink ?: Ink.Accent, names = spaces.map { it.name },
        // the dots call this only for another dot: a slide back to where it started picks it again
        onPick = { i ->
            onPick(spaces[i].id)
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        },
        modifier = modifier.spaceDotsPlace(inset = RailInset).background(Ink.Elevated, RoundedCornerShape(24.dp))
            .border(1.dp, Ink.Line, RoundedCornerShape(24.dp)).padding(horizontal = RailInset, vertical = 8.dp),
    )
}
