package com.gabriele.pallino.ui.focus

import com.gabriele.pallino.ui.menu.MenuActions
import com.gabriele.pallino.ui.menu.MenuBar
import com.gabriele.pallino.ui.menu.BarPlace
import com.gabriele.pallino.ui.spaces.SpaceRail
import com.gabriele.pallino.ui.spaces.allSpacesBackground

import com.gabriele.pallino.ui.common.rememberCollapsingHeaderState
import com.gabriele.pallino.ui.common.collapsible
import com.gabriele.pallino.ui.common.HoldPageGestures
import com.gabriele.pallino.ui.common.OverviewTitle
import androidx.compose.ui.input.nestedscroll.nestedScroll
import java.time.LocalDate
import com.gabriele.pallino.ui.*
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
import androidx.compose.ui.zIndex
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.tasks.statusAt
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.Bucket
import com.gabriele.pallino.logic.Ranked
import com.gabriele.pallino.logic.rank
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.rankAll
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.max
import com.gabriele.pallino.logic.tasks.durationLabel

/** Focus: open tasks grouped by the AI's sense of importance, plus a swipe review of today's tasks. */
@Composable
fun FocusRoute(
    viewModel: FocusViewModel,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    startReview: Boolean = false,
    onReviewStarted: () -> Unit = {},
    pomodoro: PomodoroViewModel? = null,
    onOpenPomodoro: () -> Unit = {},
    menu: MenuActions,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val timer = pomodoro?.uiState?.collectAsStateWithLifecycle()
    // read by the tomato alone: its countdown doesn't redraw the page
    val pomodoroState = { timer?.value ?: PomodoroUiState(isLoading = false) }
    FocusScreen(state, viewModel, onNav, onOpenTask, startReview, onReviewStarted, menu, pomodoroState, onOpenPomodoro)
}

@Composable
fun FocusScreen(
    state: FocusUiState,
    viewModel: FocusViewModel,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    startReview: Boolean = false,
    onReviewStarted: () -> Unit = {},
    /** ☰ and Search at the top; Focus has no +, Add is on Tasks and Notes. */
    menu: MenuActions,
    pomodoro: () -> PomodoroUiState = { PomodoroUiState(isLoading = false) },
    onOpenPomodoro: () -> Unit = {},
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
    // the review's cards are swiped every way
    HoldPageGestures(reviewing)
    if (state.isLoading) return
    if (reviewing) {
        ReviewDeck(state, viewModel, onExit = { reviewing = false })
    } else {
        FocusList(state, viewModel::onAction, onReview = { reviewing = true }, onNav = onNav, onOpenTask = onOpenTask, menu = menu, pomodoro = pomodoro, onOpenPomodoro = onOpenPomodoro)
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusList(
    state: FocusUiState, onAction: (FocusAction) -> Unit, onReview: () -> Unit, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit,
    menu: MenuActions, pomodoro: () -> PomodoroUiState, onOpenPomodoro: () -> Unit,
) {
    val selectedSpace = state.space
    val ranked = state.ranked
    val today = state.todayQueue.size

    val h = selectedSpace?.header ?: NeutralHeader
    val place = BarPlace(selectedSpace, state.spaces, "${ranked.size} open, most important first")
    // scrolling the ranking takes the title up; Review today stays
    val collapsing = rememberCollapsingHeaderState()
    Box(Modifier.fillMaxSize()) {
    // all the spaces: their colours behind the header, in high colour
    val spectrum = if (selectedSpace == null) allSpacesBackground(state.spaces) else null
    Column(Modifier.fillMaxSize().then(if (spectrum != null) Modifier.background(spectrum) else Modifier.background(h.bg)).nestedScroll(collapsing.connection)) {
        Box(Modifier.statusBarsPadding()) {
            // the pomodoro next to Search, in the bar that stays: its countdown is seen with the title gone up too
            MenuBar(h, "Focus", collapsing.collapsed, menu.onMenu, menu.onSearch, place = place, beforeSearch = {
                PomodoroButton(pomodoro, if (Appearance.lowColour) h.fill else Color.White.copy(alpha = 0.2f), h.fg, onOpenPomodoro)
            })
        }
        Column(
            Modifier.padding(start = 24.dp, end = 20.dp, top = if (Appearance.compact) 12.dp else HeaderSizes.titleTop, bottom = if (Appearance.compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // the title and Pallino go up together as the ranking scrolls
            Column(Modifier.collapsible(collapsing), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                // small, the title is in the bar
                if (!Appearance.compact) OverviewTitle(
                    "Focus", h, "${ranked.size} open, ranked by importance",
                    place = selectedSpace?.name ?: "All spaces", summaryIcon = AppIcons.Sparkle,
                )
                PallinoCard(state.pallino, h, state.today)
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
                        FocusRow(
                            n, r, state.spaceOf(r.task.space), inProgress = r.task.statusAt(state.context.now) == TaskStatus.InProgress,
                            onOpen = { onOpenTask(r.task.id) },
                        ) { onAction(FocusAction.Toggled(r.task.id)) }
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
            preferences = state.navigation,
            selected = NavTab.Focus,
            activeBg = selectedSpace?.container ?: Ink.NeutralContainer,
            activeFg = selectedSpace?.ink ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (state.spaceDots) SpaceRail(state.spaces, selectedSpace?.id, { onAction(FocusAction.SpacePicked(it)) }, Modifier.align(Alignment.CenterEnd))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusRow(n: Int, r: Ranked, c: Space, inProgress: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val t = r.task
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
                .semantics { contentDescription = (if (inProgress) "In progress. Complete: " else "Complete: ") + t.title },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).background(c.container, CircleShape).border(2.dp, c.main, CircleShape), contentAlignment = Alignment.Center) {
                if (inProgress) Icon(AppIcons.HalfDisk, null, tint = c.main, modifier = Modifier.size(24.dp))
            }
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
                t.duration?.let { CardMeta(AppIcons.Hourglass, durationLabel(it), h) }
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
    // white on the charcoal; raised cards on the grey of low colour
    val bg = if (Appearance.lowColour) Ink.Elevated else Color.White
    val fg = if (Appearance.lowColour) Ink.Text else Ink.Neutral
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
            Icon(if (skipped > 0) AppIcons.Skip else AppIcons.StarFilled, null, tint = h.onStrong, modifier = Modifier.size(44.dp))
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
private fun FocusUiState.spaceOf(id: com.gabriele.pallino.data.SpaceId): Space = spaces.firstOrNull { it.id == id } ?: spaces.first()
