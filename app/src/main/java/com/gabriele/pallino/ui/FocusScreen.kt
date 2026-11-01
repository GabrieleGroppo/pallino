package com.gabriele.pallino.ui

import java.time.LocalDate
import com.gabriele.pallino.ui.theme.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.spaceOf
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.Bucket
import com.gabriele.pallino.logic.MeetingScripts
import com.gabriele.pallino.logic.Ranked
import com.gabriele.pallino.logic.rank
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.rankAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** Focus: open tasks grouped by the AI's sense of importance, plus a swipe review of today's tasks. */
@Composable
fun FocusScreen(
    store: AppStore,
    toaster: Toaster,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    onOpenMeeting: (String) -> Unit = {},
    startReview: Boolean = false,
    onReviewStarted: () -> Unit = {},
) {
    var reviewing by remember { mutableStateOf(false) }
    // the evening summary opens the review straight away
    LaunchedEffect(startReview) {
        if (startReview) {
            reviewing = true
            onReviewStarted()
        }
    }
    BackHandler(enabled = reviewing) { reviewing = false }
    if (reviewing) {
        ReviewDeck(store, toaster, onExit = { reviewing = false })
    } else {
        FocusList(store, toaster, onReview = { reviewing = true }, onNav = onNav, onOpenTask = onOpenTask, onOpenMeeting = onOpenMeeting)
    }
}

private fun focusTasks(store: AppStore) = store.tasks.filter { !store.sharedSpaceNavigation || store.sharedSpaceScope == null || it.space == store.sharedSpaceScope }
private fun todayQueue(store: AppStore) = rankAll(focusTasks(store), store.focusContext()).filter { dueByToday(it.task, store.today) }

/** Due today or overdue; tasks with no date aren't. */
private fun dueByToday(t: Task, today: LocalDate) = t.day?.let { !it.isAfter(today) } == true

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusList(store: AppStore, toaster: Toaster, onReview: () -> Unit, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit, onOpenMeeting: (String) -> Unit) {
    val scope = if (store.sharedSpaceNavigation) store.sharedSpaceScope else null
    val selectedSpace = spaceOf(scope)
    val ranked = rankAll(focusTasks(store), store.focusContext())
    val today = ranked.count { dueByToday(it.task, store.today) }

    val h = selectedSpace?.header ?: NeutralHeader
    Box(Modifier.fillMaxSize().background(h.bg)) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column {
                Text("Focus", color = h.title, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                if (store.sharedSpaceNavigation) Text(selectedSpace?.name ?: "All spaces", color = h.title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                    Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(14.dp))
                    Text("${ranked.size} open, ranked by importance", color = h.fg, fontSize = 14.sp)
                }
            }
            // meetings coming back from the remote AI
            store.meetingJobs.filter { scope == null || it.space == scope }.forEach { job ->
                val title = meetingScriptFor(job.space).title
                val jh = spaceFor(job.space).header
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (Appearance.lowColour) h.fill else jh.bg)
                        .clickable(enabled = job.ready, role = Role.Button) { onOpenMeeting(job.id) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(48.dp).background(jh.fg.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                        if (job.ready) {
                            Icon(AppIcons.Sparkle, null, tint = jh.fg, modifier = Modifier.size(24.dp))
                        } else {
                            CircularProgressIndicator(color = jh.fg, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, color = jh.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (job.ready) "Tasks and minutes are ready to review" else "Pallino Cloud is pulling out tasks and minutes…",
                            color = jh.fg.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 19.sp,
                        )
                    }
                    if (job.ready) {
                        Pill(onClick = { onOpenMeeting(job.id) }, background = jh.strong, height = 40.dp, startPad = 16.dp, endPad = 16.dp) {
                            Text("Review", color = jh.onStrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // review today, Tinder style
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(h.fill)
                    .clickable(enabled = today > 0, role = Role.Button, onClick = onReview)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(48.dp).background(h.strong, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.StarFilled, null, tint = h.onStrong, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Review today", color = h.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (today > 0) "$today " + (if (today == 1) "task" else "tasks") + ", most important first. Swipe through them."
                        else "Nothing left for today.",
                        color = h.fg.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 19.sp,
                    )
                }
                if (today > 0) {
                    Pill(onClick = onReview, background = h.strong, height = 40.dp, startPad = 16.dp, endPad = 16.dp) {
                        Text("Start", color = h.onStrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
        ) {
            if (ranked.isEmpty()) {
                Text(
                    "All done. Nothing needs you right now.",
                    color = Ink.Muted, fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                )
            }
            var n = 0
            Bucket.entries.forEach { b ->
                val items = ranked.filter { it.bucket == b }
                if (items.isNotEmpty()) {
                    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${b.title} · ${items.size}", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.size(8.dp))
                        Text(b.hint, color = Ink.Muted, fontSize = 13.sp)
                    }
                    items.forEach { r ->
                        n++
                        FocusRow(n, r, onOpen = { onOpenTask(r.task.id) }) {
                            val before = listOf(r.task) + store.descendants(r.task.id)
                            store.toggleTask(r.task.id)
                            toaster.show("“${r.task.title}” done", "Undo") { store.restoreTasks(before) }
                        }
                    }
                }
            }
            Text(
                "The ranking weighs priority, due dates, deadlines, who the task is assigned to and each space's prompt (Profile → a space).",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp),
            )
        }

        BottomNav(
            preferences = store.navigation,
            selected = NavTab.Focus,
            activeBg = selectedSpace?.container ?: Ink.NeutralContainer,
            activeFg = selectedSpace?.ink ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (store.sharedSpaceNavigation) SpaceNavigationRail(scope, store::selectSpaceScope, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusRow(n: Int, r: Ranked, onOpen: () -> Unit, onToggle: () -> Unit) {
    val t = r.task
    val c = spaceFor(t.space)
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "$n", color = Ink.Faint, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
            modifier = Modifier.padding(top = 14.dp).size(width = 20.dp, height = 20.dp),
        )
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .semantics { contentDescription = "Complete: " + t.title },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).background(c.container, CircleShape).border(2.dp, c.main, CircleShape))
        }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Open task", onClick = onOpen).padding(top = 11.dp, end = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(t.title, color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.height(24.dp).background(c.container, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.size(7.dp).background(c.main, CircleShape))
                    Text(c.name, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                r.reasons.forEach { reason ->
                    Box(
                        Modifier.height(24.dp).background(Ink.Chip, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(reason, color = Ink.Muted, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

// ---------------------------------------------------------------- swipe review

private enum class Decision { Done, Snooze, Discard }

private class Undo(val decision: Decision, val before: List<Task>, val trashed: Long?)

@Composable
private fun ReviewDeck(store: AppStore, toaster: Toaster, onExit: () -> Unit) {
    // Fixed when the review starts, so the order doesn't reshuffle under the user's thumb.
    val queue = remember { todayQueue(store).map { it.task.id } }
    var index by remember { mutableIntStateOf(0) }
    val history = remember { mutableStateListOf<Undo>() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val current: Task? = queue.getOrNull(index)?.let { id -> store.tasks.firstOrNull { it.id == id } }
    val next: Task? = queue.getOrNull(index + 1)?.let { id -> store.tasks.firstOrNull { it.id == id } }
    val offset = remember(current?.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var deckSize by remember { mutableStateOf(IntSize.Zero) }

    fun decide(d: Decision) {
        val t = current ?: return
        var trashed: Long? = null
        val before = listOf(t) + store.descendants(t.id)
        when (d) {
            Decision.Done -> store.setDone(t.id)
            Decision.Snooze -> store.updateTask(t.copy(day = maxOf(t.day ?: store.today, store.today).plusDays(1)))
            Decision.Discard -> trashed = store.deleteTask(t.id)
        }
        history.add(Undo(d, before, trashed))
        index++
    }

    fun undo() {
        if (history.isEmpty() || busy) return
        val u = history.removeAt(history.lastIndex)
        if (u.decision == Decision.Discard) store.restore(u.trashed) else store.restoreTasks(u.before)
        index--
        toaster.show("Undone")
    }

    val h = NeutralHeader
    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(AppIcons.Close, "Close review", onExit, background = h.fill, tint = h.fg)
            Column(Modifier.weight(1f)) {
                Text("Today", color = h.fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Most important first", color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp)
            }
            if (history.isNotEmpty()) {
                Pill(onClick = { undo() }, background = h.fill, height = 40.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(AppIcons.Undo, null, tint = h.fg, modifier = Modifier.size(18.dp))
                    Text("Undo", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (current == null) {
            ReviewDone(history, h, Modifier.weight(1f), onExit)
        } else {
            val w = deckSize.width.toFloat()
            val deckH = deckSize.height.toFloat()
            val threshold = w * 0.28f

            fun fling(d: Decision) {
                if (busy) return
                busy = true
                scope.launch {
                    val target = when (d) {
                        Decision.Done -> Offset(w * 1.4f, offset.value.y)
                        Decision.Discard -> Offset(-w * 1.4f, offset.value.y)
                        Decision.Snooze -> Offset(offset.value.x, -deckH * 1.2f)
                    }
                    offset.animateTo(target, tween(220))
                    decide(d)
                    busy = false
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { deckSize = it },
            ) {
                // the next card waits underneath
                if (next != null) {
                    TaskCard(
                        next, rank(next, store.focusContext()), index + 2, queue.size,
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 0.92f
                                scaleY = 0.92f
                                // its bottom edge peeks out under the top card
                                translationY = size.height * 0.04f - 4.dp.toPx()
                                alpha = 0.55f
                            },
                    )
                }
                TaskCard(
                    current, rank(current, store.focusContext()), index + 1, queue.size,
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = 16.dp)
                        .graphicsLayer {
                            translationX = offset.value.x
                            translationY = offset.value.y
                            rotationZ = offset.value.x / 28f
                        }
                        .pointerInput(current.id) {
                            detectDragGestures(
                                onDragEnd = {
                                    val o = offset.value
                                    when {
                                        o.x > threshold -> fling(Decision.Done)
                                        o.x < -threshold -> fling(Decision.Discard)
                                        o.y < -threshold && -o.y > abs(o.x) -> fling(Decision.Snooze)
                                        else -> scope.launch { offset.animateTo(Offset.Zero, spring()) }
                                    }
                                },
                                onDragCancel = { scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                            ) { change, drag ->
                                change.consume()
                                scope.launch { offset.snapTo(offset.value + drag) }
                            }
                        },
                    stamp = when {
                        offset.value.x > 24f -> Stamp("Done", AppIcons.Check, (offset.value.x / threshold).coerceIn(0f, 1f), Alignment.TopStart)
                        offset.value.x < -24f -> Stamp("Discard", AppIcons.Close, (-offset.value.x / threshold).coerceIn(0f, 1f), Alignment.TopEnd)
                        offset.value.y < -24f -> Stamp("Tomorrow", AppIcons.Snooze, (-offset.value.y / threshold).coerceIn(0f, 1f), Alignment.BottomCenter)
                        else -> null
                    },
                )
            }

            // the same three choices as buttons
            DeckButtons(
                onDiscard = { fling(Decision.Discard) },
                onSnooze = { fling(Decision.Snooze) },
                onDone = { fling(Decision.Done) },
                doneColor = spaceFor(current.space).main,
                h = h,
            )
            Text(
                "Swipe right when done, left to discard, up for tomorrow.",
                color = h.fg.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private class Stamp(val label: String, val icon: ImageVector, val strength: Float, val where: Alignment)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(t: Task, r: Ranked, position: Int, total: Int, modifier: Modifier, stamp: Stamp? = null) {
    val c = spaceFor(t.space)
    val h = c.header
    Box(
        modifier
            .shadow(16.dp, RoundedCornerShape(32.dp))
            .background(if (Appearance.lowColour) Ink.Elevated else h.bg, RoundedCornerShape(32.dp))
            .padding(24.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(onClick = null, background = h.fill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                    Box(Modifier.size(8.dp).background(h.accent, CircleShape))
                    Text(c.name, color = h.title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                Text("$position of $total", color = h.fg.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            Text(t.title, color = h.fg, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
            if (t.desc.isNotEmpty()) Text(t.desc, color = h.fg.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (t.time.isNotEmpty()) CardMeta(AppIcons.Clock, t.time, h)
                deadlineLabel(t)?.let { CardMeta(AppIcons.CalSmall, "Deadline $it", h) }
                if (t.prio < 4) CardMeta(AppIcons.FlagFilled, prioMarks(t.prio), h)
                t.tags.forEach { Text("#$it", color = h.fg, fontSize = 14.sp) }
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(h.fill, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                Column {
                    Text("Why it’s #$position", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(r.reasons.ifEmpty { listOf("Planned for today") }.joinToString(" · "), color = h.fg, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
        if (stamp != null) {
            Pill(
                onClick = null,
                background = h.strong,
                height = 44.dp,
                startPad = 14.dp,
                endPad = 18.dp,
                modifier = Modifier.align(stamp.where).alpha(stamp.strength),
            ) {
                Icon(stamp.icon, null, tint = h.onStrong, modifier = Modifier.size(20.dp))
                Text(stamp.label, color = h.onStrong, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CardMeta(icon: ImageVector, text: String, h: Header) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = h.fg, modifier = Modifier.size(15.dp))
        Text(text, color = h.fg, fontSize = 14.sp)
    }
}

/** Discard · Tomorrow · Done, under the card. */
@Composable
private fun DeckButtons(onDiscard: () -> Unit, onSnooze: () -> Unit, onDone: () -> Unit, doneColor: Color, h: Header) {
    // white on the charcoal; raised cards on the grey of low colour
    val bg = if (Appearance.lowColour) Ink.Elevated else Color.White
    val fg = if (Appearance.lowColour) Ink.Text else Ink.Neutral
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        DeckButton(AppIcons.Close, "Discard", 60.dp, bg, fg, h, onDiscard)
        DeckButton(AppIcons.Snooze, "Tomorrow", 52.dp, bg, fg, h, onSnooze)
        DeckButton(AppIcons.Check, "Done", 68.dp, doneColor, Color.White, h, onDone)
    }
}

@Composable
private fun DeckButton(icon: ImageVector, label: String, size: Dp, bg: Color, fg: Color, h: Header, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundIconButton(icon, label, onClick, size = size, iconSize = 26.dp, background = bg, tint = fg)
        Text(label, color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ReviewDone(history: List<Undo>, h: Header, modifier: Modifier, onExit: () -> Unit) {
    val done = history.count { it.decision == Decision.Done }
    val snoozed = history.count { it.decision == Decision.Snooze }
    val discarded = history.count { it.decision == Decision.Discard }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(88.dp).background(h.strong, CircleShape), contentAlignment = Alignment.Center) {
            Icon(AppIcons.StarFilled, null, tint = h.onStrong, modifier = Modifier.size(44.dp))
        }
        Text("All clear for today", color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium)
        Text(
            "$done done · $snoozed moved to tomorrow · $discarded discarded",
            color = h.fg.copy(alpha = 0.85f), fontSize = 15.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Pill(onClick = onExit, background = h.strong, height = 52.dp, startPad = 24.dp, endPad = 24.dp) {
            Text("Back to Focus", color = h.onStrong, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}
