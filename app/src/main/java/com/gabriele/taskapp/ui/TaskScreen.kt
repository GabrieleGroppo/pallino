package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.People
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.data.dateLabel
import com.gabriele.taskapp.data.dayLabel
import com.gabriele.taskapp.logic.TaskParse
import com.gabriele.taskapp.logic.rank
import kotlin.math.max

/** Overview of one task. When it came from a to-do in a note, this is where the link shows. */
@Composable
fun TaskScreen(store: AppStore, taskId: Int, toaster: Toaster, onBack: () -> Unit, onOpenNote: (Int) -> Unit) {
    val t = store.tasks.firstOrNull { it.id == taskId }
    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = Spaces[t.space]
    val note = store.noteForTask(t.id)
    val reasons = rank(t).reasons

    Column(Modifier.fillMaxSize().background(c.main)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Back, "Back", onBack)
                Pill(onClick = null, background = OnColorFill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Box(Modifier.size(8.dp).background(Color.White, CircleShape))
                    Text(c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                RoundIconButton(AppIcons.Trash, "Delete task", {
                    store.removeTask(t.id)
                    toaster.show("Task deleted")
                    onBack()
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (t.done) Color.White else Color.Transparent)
                        .border(2.5.dp, Color.White, CircleShape)
                        .clickable(role = Role.Checkbox) { store.toggleTask(t.id) }
                        .semantics { contentDescription = if (t.done) "Mark as not done" else "Mark as done" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.done) Icon(AppIcons.CheckBold, null, tint = c.main, modifier = Modifier.size(18.dp))
                }
                Text(
                    t.title, color = Color.White, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
            }
            if (t.desc.isNotEmpty()) Text(t.desc, color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Detail(AppIcons.Cal, "When", dayLabel(t.day).let { d -> if (t.day > 1 || t.day < 0) "$d · ${dateLabel(t.day)}" else d } + if (t.time.isNotEmpty()) ", ${t.time}" else "")
            t.deadline?.let { Detail(AppIcons.Alarm, "Deadline", dateLabel(it)) }
            if (t.prio < 4) Detail(AppIcons.FlagFilled, "Priority", "P${t.prio} · ${TaskParse.PRIO_NAMES[t.prio]}")
            if (t.tags.isNotEmpty()) Detail(AppIcons.Tag, "Tags", t.tags.joinToString("  ") { "#$it" })
            if (t.who.isNotEmpty()) Detail(AppIcons.User, "Assigned to", People[t.who] ?: t.who)
            if (t.location.isNotEmpty()) Detail(AppIcons.Place, "Location", t.location)
            if (reasons.isNotEmpty()) Detail(AppIcons.Sparkle, "Why it ranks where it does", reasons.joinToString(" · "))

            // the link to the note this task came from
            if (note != null) {
                val nc = Spaces[note.space]
                Spacer(Modifier.height(12.dp))
                Text("Linked note", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                Row(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(nc.container)
                        .clickable(onClickLabel = "Open note") { onOpenNote(note.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(40.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Link, null, tint = nc.dark, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(note.title, color = nc.dark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "This task is a to-do in this note (^${t.id}). Ticking one ticks the other.",
                            color = nc.dark.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp,
                        )
                    }
                    // the back arrow, pointing forward
                    Icon(AppIcons.Back, null, tint = nc.dark, modifier = Modifier.size(18.dp).graphicsLayer { scaleX = -1f })
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(
                    onClick = { store.toggleTask(t.id) },
                    background = c.main,
                    height = 52.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Spacer(Modifier.weight(1f))
                    Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text(if (t.done) "Not done" else "Done", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
                if (!t.done) {
                    Pill(
                        onClick = {
                            store.updateTask(t.copy(day = max(t.day, 0) + 1))
                            toaster.show("Moved to " + dayLabel(max(t.day, 0) + 1).lowercase())
                        },
                        background = Ink.Chip,
                        height = 52.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Icon(AppIcons.Snooze, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                        Text("Tomorrow", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Ink.Muted, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column {
            Text(label, color = Ink.Muted, fontSize = 13.sp)
            Text(value, color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp)
        }
    }
}
