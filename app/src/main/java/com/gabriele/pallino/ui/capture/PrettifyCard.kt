package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.notes.PallinoThinking
import com.gabriele.pallino.ui.theme.Header
import java.time.LocalDate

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
 * What Send adds ([result]): its title and what is read in it, [where] it goes (another space than Add's, its project),
 * and which reading it is ([aiWins]): the AI's, shown first, or the rules', the task as written. Only that: what both
 * say is not shown twice.
 */
@Composable
internal fun PrettifyCard(
    result: Task,
    aiWins: Boolean,
    h: Header,
    today: LocalDate,
    onChoice: (aiWins: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    where: String? = null,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(h.fill).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(result.title, color = h.fg, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            (summary(result, today) + listOfNotNull(where)).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                Text(it, color = h.fg.copy(alpha = 0.85f), fontSize = 14.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("AI", aiWins, h) { onChoice(true) }
            Choice("As written", !aiWins, h) { onChoice(false) }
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

/** When, by when, how urgent and where. */
private fun summary(t: Task, today: LocalDate): List<String> = listOfNotNull(
    whenLabel(t, today),
    deadlineLabel(t)?.let { "Deadline $it" },
    t.prio.takeIf { it in 1..3 }?.let(::prioLabel),
    t.location.ifBlank { null },
)
