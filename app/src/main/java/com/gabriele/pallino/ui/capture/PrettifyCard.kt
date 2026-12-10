package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.formatTime
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.tasks.Prettified
import com.gabriele.pallino.logic.tasks.TaskField
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.notes.PallinoThinking
import com.gabriele.pallino.ui.theme.Header
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** While AI tidies the task: Pallino thinking, where it is done, and Cancel (the task stays as written). */
@Composable
internal fun PrettifyWaiting(h: Header, inCloud: Boolean, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(h.fill).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PallinoThinking(h.fg, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Text("Prettifying…", color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(if (inCloud) "In the cloud, with your key" else "On this phone", color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp)
        }
        Pill(onClick = onCancel, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 12.dp) {
            Text("Cancel", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * What the task becomes when it is sent ([result]): its title and what is read in it. Where the AI and the rules
 * disagree, both readings, and which one this task gets ([aiWins], from Profile until it is picked here); × keeps it
 * as written.
 */
@Composable
internal fun PrettifyCard(
    prettified: Prettified,
    result: Task,
    aiWins: Boolean,
    h: Header,
    today: LocalDate,
    onChoice: (aiWins: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(h.fill).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Prettified · Send adds it like this", color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss, modifier = Modifier.semantics { contentDescription = "Keep it as written" }) {
                Icon(AppIcons.Close, null, tint = h.fg, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(result.title, color = h.fg, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            summary(result, today).takeIf { it.isNotEmpty() }?.let { Text(it, color = h.fg.copy(alpha = 0.9f), fontSize = 14.sp) }
            if (prettified.disagreements.isNotEmpty()) {
                Text("The AI reads it otherwise than the rules:", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                prettified.disagreements.forEach { field ->
                    Text(
                        "${fieldName(field)}: AI ${value(prettified.ai, field, today)} · rules ${value(prettified.rules, field, today)}",
                        color = h.fg.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                    Choice("AI’s reading", aiWins, h) { onChoice(true) }
                    Choice("As written", !aiWins, h) { onChoice(false) }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, h: Header, onClick: () -> Unit) {
    Pill(
        onClick = onClick, background = if (on) h.strong else h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp,
        modifier = Modifier.semantics { role = Role.RadioButton; selected = on },
    ) {
        if (on) Icon(AppIcons.Check, null, tint = h.onStrong, modifier = Modifier.size(16.dp))
        Text(label, color = if (on) h.onStrong else h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** When, by when, how urgent and where, as one line. */
private fun summary(t: Task, today: LocalDate): String = listOfNotNull(
    whenLabel(t, today),
    deadlineLabel(t)?.let { "Deadline $it" },
    t.prio.takeIf { it in 1..3 }?.let(::prioLabel),
    t.location.ifBlank { null },
).joinToString(" · ")

private fun fieldName(field: TaskField) = when (field) {
    TaskField.Day -> "Day"
    TaskField.Time -> "Time"
    TaskField.Deadline -> "Deadline"
    TaskField.DeadlineTime -> "Deadline time"
    TaskField.Priority -> "Priority"
    TaskField.Location -> "Place"
}

private fun value(reading: TaskReading, field: TaskField, today: LocalDate): String = when (field) {
    TaskField.Day -> reading.day?.let { day -> dayLabel(day, today).let { if (it == dateLabel(day)) it else "$it, ${dateLabel(day)}" } }
    TaskField.Time -> reading.time?.let(::clock)
    TaskField.Deadline -> reading.deadline?.let(::dateLabel)
    TaskField.DeadlineTime -> reading.deadlineTime?.let(::clock)
    TaskField.Priority -> reading.priority?.let(::prioLabel)
    TaskField.Location -> reading.location
} ?: "none"

private fun clock(time: LocalTime) = formatTime(String.format(Locale.ROOT, "%d:%02d", time.hour, time.minute))
