package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.SwipeAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

val SwipeAction.icon: ImageVector
    get() = when (this) {
        SwipeAction.Off -> AppIcons.Close
        SwipeAction.Complete -> AppIcons.CheckBold
        SwipeAction.Snooze -> AppIcons.Snooze
        SwipeAction.RemindLater -> AppIcons.Bell
        SwipeAction.Day -> AppIcons.Cal
        SwipeAction.Deadline -> AppIcons.Flag
        SwipeAction.Start -> AppIcons.InProgress
    }

/** How far a swipe has to go, as a share of the row's width, for its action to run. */
private const val SWIPE_AT = 0.4f

/** A drag moves the row only when it starts at least this many times more sideways than up or down (within ~27°). */
private const val SIDEWAYS = 2f

/**
 * A row that does [right] when swiped to the right and [left] when swiped to the left ([SwipeAction.Off]: that way
 * doesn't move). Only a clearly sideways drag moves it: a slanted one is the list scrolling. Past [SWIPE_AT] of the
 * width the action's colour fills in, with a tick; let go there and [onSwipe] runs, and the row comes back. A quick
 * flick that stops short does nothing. With TalkBack the two actions, or the [actions] given, are in the row's actions menu.
 */
@Composable
fun SwipeRow(
    right: SwipeAction, left: SwipeAction, color: Color, onSwipe: (SwipeAction) -> Unit,
    actions: List<SwipeAction> = listOf(right, left), content: @Composable () -> Unit,
) {
    val run by rememberUpdatedState(onSwipe)
    val r by rememberUpdatedState(right)
    val l by rememberUpdatedState(left)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // how far the row has moved: right is positive
    var dx by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    var back by remember { mutableStateOf<Job?>(null) }
    Box(
        Modifier
            .onSizeChanged { width = it.width }
            .semantics {
                customActions = actions.filter { it != SwipeAction.Off }.distinct().map { a ->
                    CustomAccessibilityAction(a.label) { run(a); true }
                }
            }
            .pointerInput(Unit) {
                fun towards(x: Float) = if (x > 0) r else l
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        val moved = change.position - down.position
                        if (towards(over) != SwipeAction.Off && abs(moved.x) >= abs(moved.y) * SIDEWAYS) {
                            change.consume()
                            back?.cancel()
                            dx = over
                        }
                    } ?: return@awaitEachGesture
                    val at = size.width * SWIPE_AT
                    var armed = false
                    val lifted = horizontalDrag(first.id) { change ->
                        val next = dx + change.positionChange().x
                        // not past the middle towards a side that is off
                        dx = if (towards(next) == SwipeAction.Off) 0f else next
                        change.consume()
                        val past = abs(dx) >= at
                        if (past && !armed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        armed = past
                    }
                    val action = towards(dx)
                    val from = dx
                    back = scope.launch { animate(from, 0f) { v, _ -> dx = v } }
                    // the finger let go past the threshold (not a gesture taken over by something else)
                    if (lifted && armed) run(action)
                }
            },
    ) {
        val action = when {
            dx > 0f -> right
            dx < 0f -> left
            else -> SwipeAction.Off
        }
        if (action != SwipeAction.Off) {
            val past = width > 0 && abs(dx) >= width * SWIPE_AT
            val fg = if (past) Color.White else Ink.Muted
            Row(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (past) color else Ink.Chip)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, if (dx > 0f) Alignment.Start else Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(action.icon, null, tint = fg, modifier = Modifier.size(20.dp))
                Text(action.label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        // opaque, so the action shows only where the row has moved away
        Box(Modifier.offset { IntOffset(dx.roundToInt(), 0) }.background(Ink.Surface)) { content() }
    }
}

/** A date picker for a task's day or deadline; it opens on [initial] (today when null). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initial: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = LocalToday.current
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (initial ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
