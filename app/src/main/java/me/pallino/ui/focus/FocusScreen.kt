package me.pallino.ui.focus

import android.text.format.DateFormat
import androidx.compose.ui.platform.LocalContext
import me.pallino.ui.pool.clockLabel

import me.pallino.ui.*
import me.pallino.ui.theme.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.deadlineLabel
import me.pallino.logic.Ranked
import me.pallino.logic.rank
import me.pallino.logic.prioMarks
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import me.pallino.logic.tasks.durationLabel

/** Focus: the tasks that can't wait, plus a swipe review of today's. */
@Composable
fun FocusRoute(
    viewModel: FocusViewModel,
    onOpenTask: (TaskId) -> Unit = {},
    startReview: Boolean = false,
    onReviewStarted: () -> Unit = {},
    /** Leaves Focus, which is a mode of the tasks and not a page of its own. */
    onExit: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var reviewing by remember { mutableStateOf(false) }
    // the evening summary opens the review straight away
    LaunchedEffect(startReview) {
        if (startReview) {
            reviewing = true
            onReviewStarted()
        }
    }
    BackHandler(enabled = reviewing) { reviewing = false }
    if (state.isLoading) return
    if (reviewing) ReviewDeck(state, viewModel, onExit = { reviewing = false })
    else FocusMode(state, viewModel::onAction, onReview = { reviewing = true }, onOpenTask, onExit)
}

// ---------------------------------------------------------------- swipe review

/** What letting a card go does: the review's three decisions, and Skip, which leaves the task as it is. */
private enum class Move(val label: String, val icon: ImageVector, val stampAt: Alignment, val decision: Decision?) {
    Done("Done", AppIcons.Check, Alignment.TopStart, Decision.Done),
    Discard("Discard", AppIcons.Close, Alignment.TopEnd, Decision.Discard),
    Tomorrow("Tomorrow", AppIcons.Snooze, Alignment.BottomCenter, Decision.Snooze),
    Skip("Skip", AppIcons.Skip, Alignment.TopCenter, null),
}

/**
 * Where a card dragged by [o] is going, and how far towards [threshold] (1: letting it go there decides). Across
 * the threshold sideways wins, as it always has; short of it, the way it moved most.
 */
private fun heading(o: Offset, threshold: Float): Pair<Move, Float>? {
    val sideways = abs(o.x) > threshold || (abs(o.y) <= threshold && abs(o.x) >= abs(o.y))
    val along = if (sideways) o.x else o.y
    if (abs(along) < 24f) return null
    val move = when {
        sideways -> if (along > 0) Move.Done else Move.Discard
        else -> if (along < 0) Move.Tomorrow else Move.Skip
    }
    return move to (abs(along) / threshold).coerceIn(0f, 1f)
}

/** A card dealt with: where the review was before it, and for a decision what undoes it. */
private class Step(val before: ReviewQueue, val decision: Decision?, val undo: Deferred<FocusViewModel.Undo>?)

@Composable
private fun ReviewDeck(state: FocusUiState, viewModel: FocusViewModel, onExit: () -> Unit) {
    // Fixed when the review starts, so the order doesn't reshuffle under the user's thumb.
    var queue by remember { mutableStateOf(ReviewQueue(state.todayQueue.map { it.task.id })) }
    val history = remember { mutableStateListOf<Step>() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun taskOf(id: TaskId?): Task? = id?.let { i -> state.tasks.firstOrNull { it.id == i } }
    // still for today: not done meanwhile (elsewhere, or a habit moved to its next day)
    fun isLeft(id: TaskId) = state.todayQueue.any { it.task.id == id }
    val current: Task? = taskOf(queue.current)
    val next: Task? = taskOf(queue.next)
    val offset = remember(current?.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var deckSize by remember { mutableStateOf(IntSize.Zero) }

    fun settle(m: Move) {
        val t = current ?: return
        val d = m.decision
        history.add(Step(queue, d, d?.let { scope.async { viewModel.decide(t, it) } }))
        queue = if (d == null) queue.skip() else queue.decided()
    }

    fun undo() {
        if (history.isEmpty() || busy) return
        val step = history.removeAt(history.lastIndex)
        queue = step.before
        // a skip changed nothing but the order
        step.undo?.let { u -> scope.launch { viewModel.undo(u.await()) } }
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
                Text(if (queue.pass > 1) "Skipped, most important first" else "Most important first", color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp)
            }
            if (history.isNotEmpty()) {
                Pill(onClick = { undo() }, background = h.fill, height = 40.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(AppIcons.Undo, null, tint = h.fg, modifier = Modifier.size(18.dp))
                    Text("Undo", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (current == null) {
            ReviewDone(
                history, queue.skipped.count(::isLeft), h, Modifier.weight(1f),
                onSkipped = { queue = queue.backToSkipped(::isLeft) }, onExit = onExit,
            )
        } else {
            val w = deckSize.width.toFloat()
            val deckH = deckSize.height.toFloat()
            val threshold = w * 0.28f

            fun fling(m: Move) {
                if (busy) return
                busy = true
                scope.launch {
                    val target = when (m) {
                        Move.Done -> Offset(w * 1.4f, offset.value.y)
                        Move.Discard -> Offset(-w * 1.4f, offset.value.y)
                        Move.Tomorrow -> Offset(offset.value.x, -deckH * 1.2f)
                        Move.Skip -> Offset(offset.value.x, deckH * 1.2f)
                    }
                    offset.animateTo(target, tween(220))
                    settle(m)
                    busy = false
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // a card dragged down passes over the buttons, not under them
                    .zIndex(1f)
                    .onSizeChanged { deckSize = it },
            ) {
                // the next card waits underneath
                if (next != null) {
                    TaskCard(
                        next, state.spaceOf(next.space), rank(next, state.context), queue.index + 2, queue.cards.size, queue.rankOf(next.id),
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
                val going = heading(offset.value, threshold)
                TaskCard(
                    current, state.spaceOf(current.space), rank(current, state.context), queue.index + 1, queue.cards.size, queue.rankOf(current.id),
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
                                    val (m, strength) = heading(offset.value, threshold) ?: (null to 0f)
                                    if (m != null && strength >= 1f) fling(m)
                                    else scope.launch { offset.animateTo(Offset.Zero, spring()) }
                                },
                                onDragCancel = { scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                            ) { change, drag ->
                                change.consume()
                                scope.launch { offset.snapTo(offset.value + drag) }
                            }
                        },
                    stamp = going?.let { (m, strength) -> Stamp(m.label, m.icon, strength, m.stampAt) },
                )
            }

            // the same four choices as buttons
            DeckButtons(
                onMove = ::fling,
                doneColor = state.spaceOf(current.space).main,
                h = h,
            )
            Text(
                "Swipe right when done, left to discard, up for tomorrow, down to skip.",
                color = h.fg.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private class Stamp(val label: String, val icon: ImageVector, val strength: Float, val where: Alignment)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(t: Task, c: Space, r: Ranked, position: Int, total: Int, place: Int, modifier: Modifier, stamp: Stamp? = null) {
    val h = c.header
    Box(
        modifier
            .shadow(16.dp, RoundedCornerShape(32.dp))
            .background(Ink.Elevated, RoundedCornerShape(32.dp))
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
                val hours24 = DateFormat.is24HourFormat(LocalContext.current)
                if (t.time.isNotEmpty()) CardMeta(AppIcons.Clock, clockLabel(t.time, hours24), h)
                t.duration?.let { CardMeta(AppIcons.Hourglass, durationLabel(it), h) }
                deadlineLabel(t.copy(deadlineTime = clockLabel(t.deadlineTime, hours24)))?.let { CardMeta(AppIcons.Deadline, "Deadline $it", h) }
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
                    Text("Why it’s #$place", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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

/** Discard · Tomorrow · Skip · Done, under the card. */
@Composable
private fun DeckButtons(onMove: (Move) -> Unit, doneColor: Color, h: Header) {
    // raised cards on the grey
    val bg = Ink.Elevated
    val fg = Ink.Text
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        DeckButton(Move.Discard, 60.dp, bg, fg, h, onMove)
        DeckButton(Move.Tomorrow, 52.dp, bg, fg, h, onMove)
        DeckButton(Move.Skip, 52.dp, bg, fg, h, onMove)
        DeckButton(Move.Done, 68.dp, doneColor, Color.White, h, onMove)
    }
}

@Composable
private fun DeckButton(m: Move, size: Dp, bg: Color, fg: Color, h: Header, onMove: (Move) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundIconButton(m.icon, m.label, { onMove(m) }, size = size, iconSize = 26.dp, background = bg, tint = fg)
        Text(m.label, color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** The end of a pass: what was decided, and the cards skipped for now, to go through again or leave. */
@Composable
private fun ReviewDone(history: List<Step>, skipped: Int, h: Header, modifier: Modifier, onSkipped: () -> Unit, onExit: () -> Unit) {
    val done = history.count { it.decision == Decision.Done }
    val snoozed = history.count { it.decision == Decision.Snooze }
    val discarded = history.count { it.decision == Decision.Discard }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(88.dp).background(h.strong, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (skipped > 0) AppIcons.Skip else AppIcons.CheckBold, null, tint = h.onStrong, modifier = Modifier.size(44.dp))
        }
        Text(
            if (skipped > 0) "$skipped " + (if (skipped == 1) "task" else "tasks") + " skipped" else "All clear for today",
            color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        )
        Text(
            "$done done · $snoozed moved to tomorrow · $discarded discarded",
            color = h.fg.copy(alpha = 0.85f), fontSize = 15.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        if (skipped > 0) {
            Pill(onClick = onSkipped, background = h.strong, height = 52.dp, startPad = 24.dp, endPad = 24.dp) {
                Text("Review skipped", color = h.onStrong, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
        Pill(onClick = onExit, background = if (skipped > 0) h.fill else h.strong, height = 52.dp, startPad = 24.dp, endPad = 24.dp) {
            Text("Back to Focus", color = if (skipped > 0) h.fg else h.onStrong, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** The space with [id] (the first one if it has gone meanwhile). */
internal fun FocusUiState.spaceOf(id: me.pallino.data.SpaceId): Space = spaces.firstOrNull { it.id == id } ?: spaces.first()
