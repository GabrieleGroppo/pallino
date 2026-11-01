package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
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
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.spaceIndex
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.MeetingScripts
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.minutesMarkdown
import com.gabriele.pallino.logic.taskMeta
import kotlinx.coroutines.delay

/**
 * Meeting mode, recording: the phone only transcribes (Whisper, on device). When the meeting ends the
 * transcript goes to the remote AI, which pulls out tasks and minutes asynchronously; the result comes
 * back as a card in Focus to review ([MeetingReviewScreen]). Simulated with a scripted meeting per space.
 */
/** The sample meeting of a space (the prototype has one per position, the last for the spaces after). */
internal fun meetingScriptFor(space: SpaceId) = MeetingScripts[spaceIndex(space).coerceIn(0, MeetingScripts.lastIndex)]

@Composable
fun MeetingScreen(
    store: AppStore,
    space: SpaceId,
    pullTasks: Boolean,
    writeMinutes: Boolean,
    toaster: Toaster,
    onDone: () -> Unit,
) {
    val c = spaceFor(space)
    val h = c.header
    val script = meetingScriptFor(space)
    var heardCount by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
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

    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .statusBarsPadding(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Close, "Stop and discard", {
                    toaster.show("Meeting discarded")
                    onDone()
                }, background = h.fill, tint = h.fg)
                Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(16.dp))
                    Text("Meeting · ${c.name}", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                RecTimer(seconds, h)
            }
            Text(script.title, color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
            Text("Transcribing on this phone.", color = h.fg, fontSize = 15.sp, lineHeight = 21.sp)
        }

        Transcript(script.lines.take(heardCount).map { it.speaker to it.text }, more = heardCount < script.lines.size, h = h, modifier = Modifier.weight(1f))

        Column(
            Modifier
                .fillMaxWidth()
                .background(Ink.Surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(AppIcons.Sparkle, null, tint = c.main, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Text(
                    "When you end, the transcript goes to Pallino Cloud, which pulls out " + when {
                        pullTasks && writeMinutes -> "the tasks and the minutes"
                        pullTasks -> "the tasks"
                        else -> "the minutes"
                    } + ". It works in the background: you’ll find them in Focus.",
                    color = Ink.Text, fontSize = 14.sp, lineHeight = 20.sp,
                )
            }
            Pill(
                onClick = {
                    store.submitMeeting(space, heardCount, pullTasks, writeMinutes)
                    toaster.show("Sent. Tasks and minutes will show up in Focus")
                    onDone()
                },
                background = Ink.Toast,
                height = 56.dp,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "End meeting and send" },
            ) {
                Spacer(Modifier.weight(1f))
                Icon(AppIcons.Stop, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("End and send", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** What the remote AI sent back for a meeting: tasks to tick and the minutes, saved together. */
@Composable
fun MeetingReviewScreen(store: AppStore, jobId: String, toaster: Toaster, onDone: () -> Unit) {
    val job = store.meetingJobs.firstOrNull { it.id == jobId }
    if (job == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val c = spaceFor(job.space)
    val h = c.header
    val script = meetingScriptFor(job.space)
    val heard = script.lines.take(job.heard)
    val tasks = remember(job.id) { if (job.pullTasks) heard.mapNotNull { it.task }.map { TaskParse(it).toTask(job.space) } else emptyList() }
    val skipped = remember { mutableStateListOf<Int>() } // indices of tasks the user unticked

    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .statusBarsPadding(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Close, "Discard meeting", {
                    store.dismissMeeting(job.id)
                    toaster.show("Meeting discarded")
                    onDone()
                }, background = h.fill, tint = h.fg)
                Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(16.dp))
                    Text("Meeting · ${c.name}", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
            Text(script.title, color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
            Text(
                "${tasks.size} " + (if (tasks.size == 1) "task" else "tasks") + (if (job.writeMinutes) " and the minutes, ready to save." else ", ready to save."),
                color = h.fg, fontSize = 15.sp, lineHeight = 21.sp,
            )
        }
        RecapSheet(
            c, tasks, skipped, job.writeMinutes,
            minutes = minutesMarkdown(script, heard),
            modifier = Modifier.weight(1f),
            onSave = {
                val keep = tasks.filterIndexed { i, _ -> i !in skipped }
                // the minutes become a note, and the tasks are attached to it
                val note = if (job.writeMinutes) {
                    store.addNote(Note(NoteId.new(), job.space, "${script.title} – ${dateLabel(store.today)}", minutesMarkdown(script, heard)))
                } else null
                keep.forEach { store.addTask(it.copy(noteId = note?.id)) }
                store.dismissMeeting(job.id)
                toaster.show("Saved " + keep.size + (if (keep.size == 1) " task" else " tasks") + if (job.writeMinutes) " + minutes" else "")
                onDone()
            },
        )
    }
}

@Composable
private fun RecTimer(seconds: Int, h: Header) {
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.3f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recDot")
    Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
        Box(Modifier.size(10.dp).alpha(pulse).background(Color(0xFFFF5A5A), CircleShape))
        Text("%d:%02d".format(seconds / 60, seconds % 60), color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Transcript(lines: List<Pair<String, String>>, more: Boolean, h: Header, modifier: Modifier) {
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
                    Modifier.size(32.dp).background(h.fg.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initial(who), color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(who, color = h.fg.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(text, color = h.fg, fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
        }
        if (more) TypingDots(h)
    }
}

private fun initial(name: String) = name.removePrefix("Prof. ").first().uppercase()

@Composable
private fun TypingDots(h: Header) {
    val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(start = 42.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(500, delayMillis = i * 150), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(Modifier.size(8.dp).alpha(a).background(h.fg, CircleShape))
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
            .background(Ink.Surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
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
                        .background(c.header.bg, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                ) {
                    NotePreview(minutes, c.header, Modifier.heightIn(max = 2000.dp)) {}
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
