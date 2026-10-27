package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.SwipeAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val SwipeAction.icon: ImageVector
    get() = when (this) {
        SwipeAction.Off -> AppIcons.Close
        SwipeAction.Complete -> AppIcons.CheckBold
        SwipeAction.Snooze -> AppIcons.Snooze
        SwipeAction.RemindLater -> AppIcons.Bell
        SwipeAction.Day -> AppIcons.Cal
        SwipeAction.Deadline -> AppIcons.Flag
    }

/**
 * A row that does [right] when swiped to the right and [left] when swiped to the left ([SwipeAction.Off]: that way
 * doesn't move). Past a third of the width the action's colour fills in; let go there and [onSwipe] runs, and the row
 * comes back. With TalkBack the two actions are in the row's actions menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRow(right: SwipeAction, left: SwipeAction, color: Color, onSwipe: (SwipeAction) -> Unit, content: @Composable () -> Unit) {
    val run by rememberUpdatedState(onSwipe)
    val r by rememberUpdatedState(right)
    val l by rememberUpdatedState(left)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            // called once, when the finger lets go past the threshold
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> run(r)
                SwipeToDismissBoxValue.EndToStart -> run(l)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // the row goes back: what changed shows in the list
        },
        positionalThreshold = { it / 3 },
    )
    SwipeToDismissBox(
        state,
        enableDismissFromStartToEnd = right != SwipeAction.Off,
        enableDismissFromEndToStart = left != SwipeAction.Off,
        modifier = Modifier.semantics {
            customActions = listOf(right, left).filter { it != SwipeAction.Off }.distinct().map { a ->
                CustomAccessibilityAction(a.label) { run(a); true }
            }
        },
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val action = when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> right
                SwipeToDismissBoxValue.EndToStart -> left
                SwipeToDismissBoxValue.Settled -> null
            }
            if (action != null) {
                val past = state.targetValue != SwipeToDismissBoxValue.Settled
                val fg = if (past) Color.White else Ink.Muted
                Row(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (past) color else Ink.Chip)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, if (toEnd) Alignment.Start else Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(action.icon, null, tint = fg, modifier = Modifier.size(20.dp))
                    Text(action.label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
    ) {
        // opaque, so the action shows only where the row has moved away
        Box(Modifier.background(Ink.Surface)) { content() }
    }
}

/** A date picker for a task's day or deadline, as days from today; it opens on [initial] (today when null). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initial: Int?, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = LocalDate.now().plusDays((initial ?: 0).toLong()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    onPick((Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() - LocalDate.now().toEpochDay()).toInt())
                }
                onDismiss()
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
