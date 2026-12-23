package me.pallino.ui.notes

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.logic.deadlineLabel
import me.pallino.logic.isOverdue
import me.pallino.logic.prioMarks
import me.pallino.logic.whenLabel
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.pool.SpaceMark
import me.pallino.ui.pool.onThisClock
import me.pallino.ui.theme.Header

/** How wide a task block's box is, with the room around it that takes its taps. */
internal val TaskBoxReach = 44.dp

/**
 * A task in a note, drawn as the task it is: its box (done or not), the shape of its [space] as in the lists, its title, and under it when it is due, its
 * deadline, its priority and who it is for, when it has them. [kept]: the title its line keeps, shown when the task
 * isn't here (deleted, or not come yet from Pallino Cloud). With [onToggle] and [onOpen] it takes its own taps (the
 * preview); without, what holds it does (the text being written).
 */
@Composable
internal fun NoteTaskBlock(
    task: Task?,
    kept: String,
    h: Header,
    modifier: Modifier = Modifier,
    space: Space? = null,
    onToggle: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val today = LocalToday.current
    val done = task?.done == true
    val title = task?.title ?: kept
    val meta = task?.onThisClock()?.let { t ->
        listOfNotNull(
            whenLabel(t, today),
            deadlineLabel(t)?.let { "by $it" },
            prioMarks(t.prio).ifEmpty { null },
            t.who.takeIf { it.isNotEmpty() && it != ME },
        ).joinToString(" · ")
    }.orEmpty()
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(h.fill.copy(alpha = 0.55f))
            .then(if (onOpen != null && task != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open task", onClick = onOpen) else Modifier)
            .padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(TaskBoxReach)
                .then(
                    if (onToggle != null && task != null) Modifier.clip(CircleShape).clickable(role = Role.Checkbox, onClick = onToggle)
                        .semantics { contentDescription = (if (done) "Mark as not done: " else "Mark as done: ") + title }
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (space != null) {
                SpaceMark(space, 24.dp, filled = done)
                if (done) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(13.dp))
            } else Box(
                Modifier
                    .size(22.dp)
                    .background(if (done) h.fg else Color.Transparent, CircleShape)
                    .border(2.dp, h.fg.copy(alpha = if (task == null) 0.4f else 1f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                color = h.fg.copy(alpha = if (done || task == null) 0.7f else 1f),
                style = NoteText.body,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                fontStyle = if (task == null) FontStyle.Italic else null,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            val overdue = task?.isOverdue(today) == true
            when {
                task == null -> Text("Task not here", color = h.fg.copy(alpha = 0.6f), fontSize = 13.sp, lineHeight = 17.sp)
                meta.isNotEmpty() -> Text(
                    meta, color = if (overdue) h.accent else h.fg.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 17.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
