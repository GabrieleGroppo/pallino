package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.logic.TaskMark
import me.pallino.logic.prioLabel
import me.pallino.logic.projectSlug
import me.pallino.logic.reminderLabel
import me.pallino.logic.tasks.durationLabel
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.capture.hue
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import java.time.LocalDate

/**
 * A task that was said, as it will be: its title, what was said of it, each thing in the colour it has when it is written,
 * and at the bottom where it goes. The space is what was understood, so a tap corrects it; a tap anywhere else opens all of it,
 * to change. One that is part of another is under it, a step to the right, and goes where that does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RamblerCard(card: SpokenCard, spaces: List<Space>, modifier: Modifier = Modifier, onOpen: () -> Unit, onSpace: (SpaceId) -> Unit, onLeaveOut: () -> Unit) {
    val today = LocalToday.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val t = card.task.task
    val under = card.task.parent != null
    Surface(
        modifier.fillMaxWidth().padding(start = if (under) 28.dp else 0.dp), shape = RoundedCornerShape(18.dp), color = Ink.Elevated, border = BorderStroke(1.dp, Ink.Line), shadowElevation = 3.dp,
    ) {
        Box(Modifier.clickable(onClickLabel = "Change", onClick = onOpen)) {
            Row(Modifier.padding(start = 14.dp, top = 14.dp)) {
                SpaceMark(card.target.space, 24.dp, filled = false)
                Column(Modifier.weight(1f).padding(start = 12.dp, bottom = if (under) 14.dp else 0.dp)) {
                    Text(t.title, color = Ink.Text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 48.dp))
                    if (t.desc.isNotEmpty()) Text(t.desc, color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, end = 14.dp))
                    val details = detailsOf(card, today, hours24)
                    if (details.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { details.forEach { DetailMark(it) } }
                    if (!under) Goes(card, spaces, onSpace)
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) { LineButton("Leave out ${t.title}", filled = false, onLeaveOut) { Icon(AppIcons.Close, null, tint = Ink.Faint, modifier = Modifier.size(17.dp)) } }
        }
    }
}

private class Detail(val text: String, val icon: ImageVector, val mark: TaskMark)

@Composable
private fun DetailMark(detail: Detail) {
    val ink = lerp(detail.mark.hue(), Ink.Text, 0.38f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(detail.icon, null, tint = ink, modifier = Modifier.size(15.dp))
        Text(detail.text, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The space, to tap and choose another when there is one, and the project in it. */
@Composable
private fun Goes(card: SpokenCard, spaces: List<Space>, onSpace: (SpaceId) -> Unit) {
    val space = card.target.space
    var open by remember { mutableStateOf(false) }
    val many = spaces.size > 1
    Row(Modifier.heightIn(min = if (many) 48.dp else 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (many) Box(Modifier.weight(1f, fill = false)) {
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { open = !open }.semantics(mergeDescendants = true) { contentDescription = "Goes in ${space.name}" },
                contentAlignment = Alignment.Center,
            ) {
                Row(Modifier.padding(vertical = 8.dp).background(space.container, CircleShape).padding(start = 8.dp, end = 9.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpaceMark(space, 15.dp)
                    Text(space.name, color = space.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(AppIcons.ChevronDown, null, tint = space.ink, modifier = Modifier.size(13.dp))
                }
            }
            if (open) ChipMenu({ 0 }, onDismiss = { open = false }, under = true) {
                spaces.forEach { s -> MenuChoice(s.name, s.id == space.id) { open = false; onSpace(s.id) } }
            }
        }
        card.target.name?.let { name ->
            Text(
                "#" + projectSlug(name) + if (card.target.fresh) " (new)" else "", color = space.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp),
            )
        }
    }
    BackHandler(open) { open = false }
}

private fun detailsOf(card: SpokenCard, today: LocalDate, hours24: Boolean): List<Detail> = card.task.task.let { t ->
    fun hour(time: String) = clockLabel(time, hours24)
    listOfNotNull(
        t.prio.takeIf { it in 1..3 }?.let { Detail(prioLabel(it).substringAfter(' '), AppIcons.Flag, TaskMark.Priority) },
        whenOf(t.copy(deadline = null), today, hours24).takeIf { it.isNotEmpty() }?.let { Detail(it, AppIcons.Cal, TaskMark.Day) },
        t.recurrence?.let { Detail(it.label, AppIcons.Repeat, TaskMark.Repeat) },
        t.deadline?.let { Detail("by " + dayOf(it, today) + if (t.deadlineTime.isEmpty()) "" else " " + hour(t.deadlineTime), AppIcons.Deadline, TaskMark.Deadline) },
        t.duration?.let { Detail(durationLabel(it), AppIcons.Hourglass, TaskMark.Duration) },
    ) + t.reminders.map { Detail(reminderLabel(it, today, ::hour), AppIcons.Bell, TaskMark.Reminder) } + listOfNotNull(
        card.who.takeIf { it.isNotEmpty() && it != ME }?.let { Detail(it, AppIcons.Person, TaskMark.Person) },
        t.location.takeIf { it.isNotEmpty() }?.let { Detail(it, AppIcons.Place, TaskMark.Place) },
    )
}
