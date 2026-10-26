package com.gabriele.taskapp.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Space
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.data.Task
import com.gabriele.taskapp.data.dateLabel
import com.gabriele.taskapp.logic.MeetingScripts
import com.gabriele.taskapp.logic.TaskParse
import com.gabriele.taskapp.logic.minutesMarkdown
import com.gabriele.taskapp.logic.taskMeta
import kotlinx.coroutines.delay

/**
 * Meeting mode: the AI listens, shows the transcript and pulls out tasks and minutes on its own;
 * at the end you review and save. Simulated here with a scripted meeting for the space.
 */
@Composable
fun MeetingScreen(
    store: AppStore,
    space: Int,
    pullTasks: Boolean,
    writeMinutes: Boolean,
    toaster: Toaster,
    onDone: () -> Unit,
) {
    val c = Spaces[space]
    val script = MeetingScripts[space]
    var heardCount by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(0) }
    var reviewing by remember { mutableStateOf(false) }
    val skipped = remember { mutableStateListOf<Int>() } // indices of tasks the user unticked in the recap

    LaunchedEffect(reviewing) {
        while (!reviewing) {
            delay(1000)
            seconds++
        }
    }
    LaunchedEffect(Unit) {
        delay(900)
        while (heardCount < script.lines.size) {
            heardCount++
            delay(2300)
        }
    }

    val heard = script.lines.take(heardCount)
    val tasks: List<Task> = if (pullTasks) heard.mapNotNull { it.task }.map { TaskParse(it).toTask(space) } else emptyList()
    val points = if (writeMinutes) heard.mapNotNull { it.decision ?: it.note } else emptyList()
    // what the AI picked up, newest first: a task, or a point for the minutes
    val picked: List<Pair<Task?, String?>> = heard.flatMap { l ->
        listOfNotNull(
            l.task?.takeIf { pullTasks }?.let { TaskParse(it).toTask(space) to null },
            (l.decision ?: l.note)?.takeIf { writeMinutes }?.let { null to it },
        )
    }.reversed()

    Column(
        Modifier
            .fillMaxSize()
            .background(c.main)
            .statusBarsPadding(),
    ) {
        // header
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Close, if (reviewing) "Discard meeting" else "Stop and discard", {
                    toaster.show("Meeting discarded")
                    onDone()
                })
                Pill(onClick = null, background = OnColorFill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(AppIcons.Sparkle, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Meeting · ${c.name}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                if (!reviewing) RecTimer(seconds)
            }
            Text(
                if (reviewing) "Meeting recap" else script.title,
                color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp,
            )
            Text(
                if (reviewing) "${tasks.size} " + (if (tasks.size == 1) "task" else "tasks") + (if (writeMinutes) " and the minutes, ready to save." else ", ready to save.")
                else "Listening. I’ll write down tasks and the minutes on my own.",
                color = Color.White, fontSize = 15.sp, lineHeight = 21.sp,
            )
        }

        if (!reviewing) {
            Transcript(script.lines.take(heardCount).map { it.speaker to it.text }, more = heardCount < script.lines.size, modifier = Modifier.weight(1f))
            PickedUpSheet(c, tasks.size, points.size, picked, onEnd = { reviewing = true })
        } else {
            RecapSheet(
                c, tasks, skipped, writeMinutes,
                minutes = minutesMarkdown(script, heard, tasks.filterIndexed { i, _ -> i !in skipped }),
                modifier = Modifier.weight(1f),
                onSave = {
                    val keep = tasks.filterIndexed { i, _ -> i !in skipped }
                    val saved = keep.map { store.addTask(it) }
                    if (writeMinutes) {
                        store.addNote(
                            Note(0, space, "${script.title} – ${dateLabel(0)}", minutesMarkdown(script, heard, saved), taskIds = saved.map { it.id }),
                        )
                    }
                    toaster.show(
                        "Saved " + keep.size + (if (keep.size == 1) " task" else " tasks") + if (writeMinutes) " + minutes" else "",
                    )
                    onDone()
                },
            )
        }
    }
}

@Composable
private fun RecTimer(seconds: Int) {
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.3f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recDot")
    Pill(onClick = null, background = OnColorFill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
        Box(Modifier.size(10.dp).alpha(pulse).background(Color(0xFFFF5A5A), CircleShape))
        Text("%d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Transcript(lines: List<Pair<String, String>>, more: Boolean, modifier: Modifier) {
    val scroll = rememberScrollState()
    // follow the conversation: stay at the bottom as new lines arrive
    LaunchedEffect(Unit) { snapshotFlow { scroll.maxValue }.collect { scroll.animateScrollTo(it) } }
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lines.forEachIndexed { i, (who, text) ->
            val latest = i == lines.size - 1
            Row(Modifier.alpha(if (latest) 1f else 0.72f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(32.dp).background(Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initial(who), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(who, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(text, color = Color.White, fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
        }
        if (more) TypingDots()
    }
}

private fun initial(name: String) = name.removePrefix("Prof. ").first().uppercase()

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(start = 42.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(500, delayMillis = i * 150), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(Modifier.size(8.dp).alpha(a).background(Color.White, CircleShape))
        }
    }
}

@Composable
private fun PickedUpSheet(c: Space, taskCount: Int, pointCount: Int, picked: List<Pair<Task?, String?>>, onEnd: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Sparkle, null, tint = c.main, modifier = Modifier.size(18.dp))
            Text("Picked up so far", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("$taskCount tasks · $pointCount points", color = Ink.Muted, fontSize = 13.sp)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (picked.isEmpty()) {
                Text("Tasks and decisions will appear here as people talk.", color = Ink.Muted, fontSize = 14.sp)
            }
            picked.forEach { (task, point) ->
                if (task != null) PickedTask(c, task) else PickedPoint(c, point.orEmpty())
            }
        }
        Pill(
            onClick = onEnd,
            background = Ink.Toast,
            height = 56.dp,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "End meeting" },
        ) {
            Spacer(Modifier.weight(1f))
            Icon(AppIcons.Stop, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text("End meeting", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PickedTask(c: Space, t: Task) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.bg, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.padding(top = 1.dp).size(18.dp).background(c.container, CircleShape).border(2.dp, c.main, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
            Text("Task · " + taskMeta(t), color = Ink.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PickedPoint(c: Space, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Ink.Chip, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.NoteDoc, null, tint = c.dark, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(text, color = Ink.Text, fontSize = 15.sp, lineHeight = 20.sp)
            Text("Minutes", color = Ink.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RecapSheet(
    c: Space,
    tasks: List<Task>,
    skipped: MutableList<Int>,
    writeMinutes: Boolean,
    minutes: String,
    modifier: Modifier,
    onSave: () -> Unit,
) {
    Column(
        modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tasks.isNotEmpty()) {
                Text("Tasks", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                tasks.forEachIndexed { i, t ->
                    val on = i !in skipped
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) c.bg else Ink.Chip)
                            .clickable(role = Role.Checkbox) { if (on) skipped.add(i) else skipped.remove(i) }
                            .semantics { contentDescription = (if (on) "Included: " else "Not included: ") + t.title }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(if (on) c.main else Color.Transparent, RoundedCornerShape(6.dp))
                                .border(2.dp, if (on) c.main else Ink.Faint, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = if (on) Ink.Text else Ink.Faint, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
                            Text(taskMeta(t) + t.tags.joinToString("") { "  #$it" }, color = Ink.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            if (writeMinutes) {
                Spacer(Modifier.size(4.dp))
                Text("Minutes · saved to Notes", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(c.main, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                ) {
                    NotePreview(minutes, c.main, Modifier.heightIn(max = 2000.dp)) {}
                }
            }
        }
        val kept = tasks.size - skipped.size
        Pill(
            onClick = onSave,
            background = c.main,
            height = 56.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(
                "Save $kept " + (if (kept == 1) "task" else "tasks") + if (writeMinutes) " + minutes" else "",
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
        }
    }
}
