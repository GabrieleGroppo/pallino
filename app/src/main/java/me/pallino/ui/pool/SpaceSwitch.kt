package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main

private val Step = 52.dp
private val ColumnPadding = 6.dp

/** What the line and the button leave over and under themselves; the spaces come out over it. */
internal val LinePadding = 10.dp

/** The spaces over their button, from it up: all of them together ([Space] null), then each one. */
@Stable
internal class SpaceSwitch {
    var open by mutableStateOf(false)
        private set

    /** The one under the finger, counted from the button; null while it is on the button. */
    var at by mutableStateOf<Int?>(null)

    /** How tall each one is: less when there is little room. */
    var step by mutableStateOf(Step)

    fun show() { at = null; open = true }
    fun close() { at = null; open = false }
}

/**
 * The space one is in, or the line goes to: held, the spaces come out over it and the finger goes up to one and lets go;
 * tapped, they stay for another tap, and tapped twice quickly it is all of them again. [here] is null for all of them.
 */
@Composable
internal fun SpaceButton(switch: SpaceSwitch, spaces: List<Space>, here: Space?, said: String, onPick: (Space?) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val pick by rememberUpdatedState(onPick)
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(here?.container ?: Ink.Elevated).border(1.5.dp, here?.main ?: Ink.Outline, CircleShape)
            .pointerInput(spaces) {
                val gap = (LinePadding + ColumnPadding).toPx()
                var tapped = Long.MIN_VALUE / 2
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val was = switch.open
                    val again = down.uptimeMillis - tapped < viewConfiguration.doubleTapTimeoutMillis
                    var ended = down.uptimeMillis
                    switch.show()
                    var lost = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        // taken by the system, for a gesture of its own
                        if (c == null || c.isConsumed) { lost = true; break }
                        val up = -c.position.y - gap
                        val at = if (up < 0) null else (up / switch.step.toPx()).toInt().coerceAtMost(spaces.size)
                        if (at != switch.at) {
                            switch.at = at
                            if (at != null) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        c.consume()
                        if (!c.pressed) { ended = c.uptimeMillis; break }
                    }
                    val at = switch.at
                    if (lost || at != null || was) switch.close()
                    if (lost) return@awaitEachGesture
                    if (at != null) return@awaitEachGesture pick(spaces.getOrNull(at - 1))
                    // the first tap has them out at once, as ever: it doesn't wait to see if there is another
                    tapped = if (again) Long.MIN_VALUE / 2 else ended
                    if (again) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        pick(null)
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = said
                onClick("Change space") { if (switch.open) switch.close() else switch.show(); true }
                if (here != null) customActions = listOf(CustomAccessibilityAction(ALL_SPACES) { switch.close(); pick(null); true })
            },
        contentAlignment = Alignment.Center,
    ) { SpaceOrAll(here, 26.dp) }
}

/** The spaces over [SpaceButton], at the bottom of the room given, when it has them out; [none] is what no space is called. */
@Composable
internal fun SpaceColumn(switch: SpaceSwitch, spaces: List<Space>, here: Space?, none: String, onPick: (Space?) -> Unit) {
    if (!switch.open) return
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { switch.close() } }) {
        val step = min(Step, (maxHeight - ColumnPadding * 4) / (spaces.size + 1))
        SideEffect { switch.step = step }
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 12.dp).width(IntrinsicSize.Max).widthIn(max = 300.dp)
                .clip(shape).background(Ink.Elevated).border(1.dp, Ink.Outline, shape).padding(vertical = ColumnPadding),
        ) {
            for (i in spaces.size downTo 0) {
                val s = spaces.getOrNull(i - 1)
                SpaceChoice(s, s?.name ?: none, step, chosen = s?.id == here?.id, under = i == switch.at) { switch.close(); onPick(s) }
            }
        }
    }
}

@Composable
private fun SpaceChoice(space: Space?, name: String, height: Dp, chosen: Boolean, under: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().height(height).background(if (under) space?.container ?: Ink.Chip else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { selected = chosen }.padding(start = 15.dp, end = 24.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    SpaceOrAll(space, 26.dp)
    Text(name, color = space?.ink ?: Ink.Text, fontSize = 17.sp, fontWeight = if (chosen || under) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SpaceOrAll(space: Space?, size: Dp) {
    if (space != null) SpaceMark(space, size) else Box(Modifier.size(size), contentAlignment = Alignment.Center) { Icon(AppIcons.Layers, null, tint = Ink.Text, modifier = Modifier.size(size * 0.86f)) }
}
