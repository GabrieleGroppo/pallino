package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.LocalToday
import com.gabriele.pallino.ui.RoundIconButton
import com.gabriele.pallino.ui.theme.Header

/**
 * A task of a note, shown in the panel coming down from the top of the page as a list's or a table's does ([task];
 * null: closed): its box to tick ([onToggle]), its title, its description and what is set on it, to read. Edit changes
 * it ([onEdit]), Open goes to its page ([onOpen]), Take off the note takes its block away, the task staying ([onRemove]);
 * Back, its tick and a tap under it close it ([onDismiss]).
 */
@Composable
internal fun NoteTaskPanel(
    task: Task?, spaces: List<Space>, projects: List<Project>, h: Header,
    onToggle: (Task) -> Unit, onEdit: (Task) -> Unit, onOpen: (Task) -> Unit, onRemove: (Task) -> Unit, onDismiss: () -> Unit,
) {
    // the last one shown, so that it goes away as it came
    var last by remember { mutableStateOf(task) }
    if (task != null) last = task
    val t = last ?: return
    val space = spaces.firstOrNull { it.id == t.space }
    val project = projects.firstOrNull { it.id == t.projectId }
    TopPanel(open = task != null, h, onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.TaskCircle, null, tint = h.fg, modifier = Modifier.size(20.dp))
            // space · project; a long name is cut short rather than pushing the buttons off
            Text(
                listOfNotNull(space?.name, project?.name).joinToString(" · ").ifEmpty { "Task" },
                color = h.fg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            RoundIconButton(AppIcons.Edit, "Edit task", { onEdit(t) }, size = 40.dp, iconSize = 18.dp, background = h.fill, tint = h.fg)
            RoundIconButton(AppIcons.ChevronRight, "Open task", { onOpen(t) }, size = 40.dp, iconSize = 18.dp, background = h.fill, tint = h.fg)
            RoundIconButton(AppIcons.Check, "Done", onDismiss, size = 40.dp, iconSize = 18.dp, background = h.strong, tint = h.onStrong)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (t.done) h.accent else Color.Transparent)
                        .border(2.5.dp, h.accent, CircleShape)
                        .clickable(role = Role.Checkbox) { onToggle(t) }
                        .semantics { contentDescription = if (t.done) "Mark as not done" else "Mark as done" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(16.dp))
                }
                Text(
                    t.title, color = h.fg, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
            }
            if (t.desc.isNotEmpty()) Text(
                t.desc, color = h.fg.copy(alpha = 0.9f), fontSize = 15.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(start = 42.dp, top = 8.dp),
            )
            Column(Modifier.padding(top = 8.dp)) {
                val today = LocalToday.current
                t.day?.let { day ->
                    // "Overdue" says which day too; the others are the day already
                    val d = dayLabel(day, today).let { if (daysFrom(today, day) < 0) "$it · ${dateLabel(day)}" else it }
                    PanelDetail(AppIcons.Cal, "When", d + if (t.time.isNotEmpty()) ", ${t.time}" else "", h)
                }
                t.duration?.let { PanelDetail(AppIcons.Hourglass, "Duration", durationLabel(it), h) }
                t.recurrence?.let { PanelDetail(AppIcons.Repeat, "Repeat", it.label, h) }
                deadlineLabel(t)?.let { PanelDetail(AppIcons.Deadline, "Deadline", it, h) }
                if (t.prio < 4) PanelDetail(AppIcons.FlagFilled, "Priority", prioLabel(t.prio), h)
                if (t.tags.isNotEmpty()) PanelDetail(AppIcons.Tag, "Tags", t.tags.joinToString("  ") { "#$it" }, h)
                if (t.who.isNotEmpty()) PanelDetail(AppIcons.Person, "Assigned to", whoLabel(t.who), h)
                if (t.location.isNotEmpty()) PanelDetail(AppIcons.Place, "Location", t.location, h)
            }
        }
        // the block goes, the task stays: in Tasks, and in the other notes it is in
        Row(
            Modifier
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(h.fill)
                .clickable(role = Role.Button) { onRemove(t) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(AppIcons.Minus, null, tint = h.fg, modifier = Modifier.size(16.dp))
            Text("Take off the note", color = h.fg, fontSize = 14.sp)
        }
    }
}

@Composable
private fun PanelDetail(icon: ImageVector, label: String, value: String, h: Header) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = h.fg.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp, top = 2.dp).size(20.dp))
        Column {
            Text(label, color = h.fg.copy(alpha = 0.7f), fontSize = 13.sp)
            Text(value, color = h.fg, fontSize = 16.sp, lineHeight = 22.sp)
        }
    }
}
