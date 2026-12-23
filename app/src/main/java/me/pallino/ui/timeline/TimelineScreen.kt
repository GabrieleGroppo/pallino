package me.pallino.ui.timeline

import androidx.compose.runtime.LaunchedEffect
import me.pallino.ui.pool.PoolBeside
import me.pallino.ui.projects.ProjectIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.calendar.CalendarEvent
import me.pallino.data.tasks.TaskStatus
import me.pallino.logic.dateLabel
import me.pallino.logic.deadlineLabel
import me.pallino.logic.durationLabel
import me.pallino.logic.prioMarks
import me.pallino.logic.tasks.statusAt
import me.pallino.logic.timeline.TimelineItem
import me.pallino.ui.AppIcons
import me.pallino.ui.BottomNav
import me.pallino.ui.NavTab
import me.pallino.ui.RoundIconButton
import me.pallino.ui.common.rememberCollapsingHeaderState
import me.pallino.ui.common.TopOnNewChoice
import me.pallino.ui.common.collapsible
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.workspace.crumbs
import me.pallino.ui.workspace.LOOSE_FOLDER
import me.pallino.ui.spaces.SpaceRail
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.header
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow

/** Timeline ([TimelineViewModel]); the lifecycle boundary. */
@Composable
fun TimelineRoute(viewModel: TimelineViewModel, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit = {}, workspace: Workspace, beside: PoolBeside? = null) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // the phone's settings may have let Pallino read the calendars, or stopped it, while it was away
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(TimelineAction.Resumed)
        onPauseOrDispose {}
    }
    if (beside != null) LaunchedEffect(beside.space, beside.projects) { viewModel.onAction(TimelineAction.Narrowed(beside.space, beside.projects)) }
    TimelineScreen(state, viewModel::onAction, onNav, onOpenTask, workspace, beside)
}

/** Width of the times on the left, and of the track the tasks hang on. */
private val TimeColumn = 56.dp
private val TrackColumn = 52.dp
private val PillWidth = 40.dp

/** A task outside the selection is there for the time it takes. */
private val ElsewhereWidth = 24.dp

/** A task without a duration is a moment: a round pill. One with a duration grows with it, within these. */
private val MomentHeight = 40.dp
private val ShortestBlock = 52.dp
private val LongestBlock = 220.dp

/** Under the path bar: what is planned, the week, then the day. */
@Composable
fun TimelineScreen(
    state: TimelineUiState,
    onAction: (TimelineAction) -> Unit,
    onNav: (NavTab) -> Unit,
    onOpenTask: (TaskId) -> Unit = {},
    /** The path bar at the top; as Focus, Timeline has no +. */
    workspace: Workspace,
    /** The tasks, where it is the page beside them: the month is at the top then, in place of the path, and their line under it. */
    beside: PoolBeside? = null,
) {
    val selectedSpace = state.space
    val projectName = if (state.inbox) LOOSE_FOLDER else state.project?.name
    val h = WorkspaceInk.header
    val plan = state.plan
    val day = plan.day
    val scroll = rememberScrollState()
    val again = rememberCoroutineScope()
    val days = rememberDayPickerState(day)
    TopOnNewChoice(Triple(selectedSpace?.id, state.project?.id, state.inbox)) { scroll.scrollTo(0) }
    val collapsing = rememberCollapsingHeaderState()
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        Column(Modifier.fillMaxSize().nestedScroll(collapsing.connection)) {
            val planned = plan.plannedMinutes.takeIf { it > 0 }?.let { "${durationLabel(it)} planned" }.orEmpty()
            if (beside == null) PathBar(workspace, crumbs(WorkspaceSection.Timeline, selectedSpace, state.project, state.inbox)) else MonthBar(day, planned, beside)
            // what is planned and the eye go up as the day scrolls; the week stays
            val eye = selectedSpace != null || state.showingAll
            if (beside == null && (planned.isNotEmpty() || eye)) Row(
                Modifier.collapsible(collapsing).fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (planned.isNotEmpty()) Icon(AppIcons.Hourglass, null, tint = WorkspaceInk.TimelineFolder, modifier = Modifier.size(18.dp))
                Text(planned, color = Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (eye) RoundIconButton(
                    AppIcons.Eye, if (state.showingAll) "Restore menu selection" else "Show all spaces on Timeline",
                    onClick = { onAction(TimelineAction.ShowAll(!state.showingAll)) },
                    modifier = Modifier.semantics { selected = state.showingAll },
                    size = 40.dp, iconSize = 22.dp, background = if (state.showingAll) h.strong else Color.Transparent,
                    tint = if (state.showingAll) h.onStrong else h.fg,
                )
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                // the week of the day shown, and the month under its handle
                DayPicker(days, day, state.today, state::openOn, h) { onAction(TimelineAction.DayPicked(it)) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            ) {
                fun space(t: Task) = state.spaces[t.space] ?: Space("", 7, id = t.space)
                if (plan.isEmpty) {
                    val place = projectName ?: selectedSpace?.name
                    val nothing = if (place == null) "Nothing to do on this day." else "Nothing to do in $place on this day."
                    // With other blocks or events below, there is nothing to explain.
                    val alone = plan.timed.isEmpty() && plan.allDay.isEmpty()
                    Text(
                        if (alone) "$nothing\nA task with a day and a time shows here as a block: “tomorrow 9am ~1h”." else nothing,
                        color = Ink.Muted, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = if (alone) 64.dp else 24.dp, horizontal = 24.dp),
                    )
                }
                if (plan.allDay.isNotEmpty()) {
                    SectionTitle("All day", "${plan.allDay.size}")
                    plan.allDay.forEach { e -> AllDayRow(e, day, state) { openEvent(context, e) } }
                }
                if (plan.anytime.isNotEmpty()) {
                    SectionTitle("Anytime", "${plan.anytime.size}")
                    plan.anytime.forEach { t ->
                        AnytimeRow(t, space(t), state, onOpen = { onOpenTask(t.id) }) { onAction(TimelineAction.Toggled(t.id)) }
                    }
                }
                if (plan.timed.isNotEmpty()) {
                    val first = plan.timed.first().start
                    val last = plan.timed.maxOf { it.end?.takeIf { e -> e > it.start } ?: it.start }
                    SectionTitle("Timeline", "${clockLabel(first)} – ${clockLabel(last)}")
                    Spacer(Modifier.height(8.dp))
                    plan.timeline.forEachIndexed { i, item ->
                        val top = i == 0
                        val bottom = i == plan.timeline.lastIndex
                        when (item) {
                            is TimelineItem.Block -> BlockRow(item, space(item.task), state, top, bottom, onOpen = { onOpenTask(item.task.id) }) {
                                onAction(TimelineAction.Toggled(item.task.id))
                            }
                            is TimelineItem.Event -> EventRow(item, state, top, bottom) { openEvent(context, item.event) }
                            is TimelineItem.Free -> FreeRow(item)
                            is TimelineItem.Now -> NowRow(item.time, top, bottom)
                        }
                    }
                } else if (!plan.isEmpty) {
                    Text(
                        "No times on this day yet. Give a task a time (“9am ~1h”) and it goes on the timeline, from the top of the day down.",
                        color = Ink.Faint, fontSize = 14.sp, lineHeight = 19.sp,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp),
                    )
                }
            }

            if (beside == null) Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
            if (beside == null) BottomNav(
                preferences = state.navigation,
                selected = NavTab.Timeline,
                activeBg = selectedSpace?.container ?: Ink.NeutralContainer,
                activeFg = selectedSpace?.ink ?: Ink.Text,
                onSelect = onNav,
                modifier = Modifier.fillMaxWidth(),
                // to the top, and from there to today, also from a week or a month where its circle isn't in sight
                onAgain = {
                    if (scroll.canScrollBackward) again.launch { collapsing.show(); scroll.animateScrollTo(0) }
                    else {
                        again.launch { days.showDaysOf(state.today) }
                        onAction(TimelineAction.DayPicked(state.today))
                    }
                },
            )
        }
        if (state.spaceDots) {
            SpaceRail(state.spaces.values.toList(), selectedSpace?.id, { onAction(TimelineAction.SpacePicked(it)) }, Modifier.align(Alignment.CenterEnd))
        }
    }
}

private val month = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ENGLISH)

/** The month of the week shown, what is planned on the [day], what the tasks are narrowed to and the way back to them. */
@Composable
private fun MonthBar(day: LocalDate, planned: String, beside: PoolBeside) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 8.dp).heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Text(day.format(month), color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
    Text(planned, color = Ink.Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    beside.chosen()
    RoundIconButton(AppIcons.ChevronRight, "Back to the tasks", beside.onTasks, size = 48.dp, iconSize = 22.dp, background = Ink.Chip, tint = Ink.Text)
}

private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val clockShort = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
private val half = DateTimeFormatter.ofPattern("a", Locale.ENGLISH)

/** "9:00 AM". */
private fun clockLabel(t: LocalTime): String = t.format(clock)

@Composable
private fun SectionTitle(title: String, detail: String) {
    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Ink.Muted, fontSize = 14.sp)
    }
}

/** The ring that ticks a task, as in Tasks: filled when done, half filled while in progress. */
@Composable
private fun CheckRing(t: Task, c: Space, inProgress: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = (if (t.done) "Mark as not done: " else if (inProgress) "In progress. Complete: " else "Complete: ") + t.title },
        contentAlignment = Alignment.Center,
    ) {
        val ring by animateColorAsState(if (t.done) c.main else c.container, label = "ring")
        Box(Modifier.size(24.dp).background(ring, CircleShape).border(2.dp, c.main, CircleShape), contentAlignment = Alignment.Center) {
            if (t.done) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(14.dp))
            else if (inProgress) Icon(AppIcons.HalfDisk, null, tint = c.main, modifier = Modifier.size(24.dp))
        }
    }
}

/** A conflict stays legible even when the task is outside the selection. */
@Composable
private fun Title(t: Task, dimmed: Boolean = false) = Text(
    t.title,
    color = when { t.done -> Ink.Faint; dimmed -> Ink.Muted; else -> Ink.Text },
    fontSize = 16.sp, lineHeight = 22.sp, fontWeight = if (dimmed) FontWeight.Normal else FontWeight.Medium,
    textDecoration = if (t.done) TextDecoration.LineThrough else null,
)

/** The space (others are here too), the project, the parent, the priority: what tells two tasks apart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Where(t: Task, c: Space, state: TimelineUiState, dimmed: Boolean = false, extra: @Composable RowScope.() -> Unit = {}) {
    val colour = if (dimmed) Ink.Faint else c.ink
    FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Meta {
            Box(Modifier.size(8.dp).background(c.main, CircleShape))
            Text(c.name, color = colour, fontSize = 13.sp, fontWeight = if (dimmed) FontWeight.Normal else FontWeight.Medium)
        }
        t.projectId?.let(state.projectNames::get)?.let { p ->
            Meta {
                Icon(ProjectIcons.of(state.projectIcons[t.projectId]), null, tint = colour, modifier = Modifier.size(14.dp))
                Text(p, color = colour, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (!dimmed) state.parentTitles[t.id]?.let { p -> Meta { Text("Part of “$p”", color = Ink.Muted, fontSize = 13.sp) } }
        if (!dimmed && t.prio < 4) Meta {
            val col = if (t.prio == 1) Ink.Text else Ink.Muted
            Icon(AppIcons.FlagFilled, null, tint = col, modifier = Modifier.size(14.dp))
            Text(prioMarks(t.prio), color = col, fontSize = 13.sp, fontWeight = if (t.prio == 1) FontWeight.Bold else FontWeight.Medium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = extra)
    }
}

@Composable
private fun Meta(content: @Composable RowScope.() -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)

/** A task of the day with no time: why it is today (left behind, its deadline) and how long it takes. */
@Composable
private fun AnytimeRow(t: Task, c: Space, state: TimelineUiState, onOpen: () -> Unit, onToggle: () -> Unit) {
    val day = state.plan.day
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.padding(top = 2.dp)) { CheckRing(t, c, t.statusAt(state.now) == TaskStatus.InProgress, onToggle) }
        Column(Modifier.weight(1f).clickable(onClickLabel = "Open task", onClick = onOpen)) {
            Column(Modifier.padding(top = 11.dp, end = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Title(t)
                Where(t, c, state) {
                    val left = t.day?.isBefore(day) == true
                    when {
                        left -> {
                            Icon(AppIcons.CalSmall, null, tint = Ink.Danger, modifier = Modifier.size(14.dp))
                            Text("Overdue · ${dateLabel(t.day)}", color = Ink.Danger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        t.day == null && t.deadline != null -> {
                            val passed = t.deadline.isBefore(day)
                            val colour = if (passed) Ink.Danger else Ink.Muted
                            val at = if (t.deadlineTime.isEmpty()) "" else ", ${t.deadlineTime}"
                            Icon(AppIcons.Deadline, null, tint = colour, modifier = Modifier.size(14.dp))
                            Text(
                                if (passed) "Deadline passed · ${deadlineLabel(t)}" else "Deadline today$at",
                                color = colour, fontSize = 13.sp, fontWeight = if (passed) FontWeight.Medium else FontWeight.Normal,
                            )
                        }
                    }
                    t.duration?.let { d ->
                        Icon(AppIcons.Hourglass, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
                        Text(durationLabel(d.toMinutes().toInt()), color = Ink.Muted, fontSize = 13.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

/** The line the tasks hang on, down the middle of the track; dashed through free time. [top]/[bottom]: where it stops. */
private fun Modifier.track(colour: Color, top: Boolean, bottom: Boolean, stopAt: Dp = 20.dp, dashed: Boolean = false) = drawBehind {
    val x = size.width / 2
    val from = if (top) stopAt.toPx() else 0f
    val to = if (bottom) stopAt.toPx().coerceAtMost(size.height) else size.height
    if (to > from) drawLine(
        colour, Offset(x, from), Offset(x, to), strokeWidth = 2.dp.toPx(),
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())) else null,
    )
}

/** A time on the left: "9:00" with "AM" smaller under it. */
@Composable
private fun TimeLabel(t: LocalTime, colour: Color, strong: Boolean) {
    Column(horizontalAlignment = Alignment.End) {
        Text(t.format(clockShort), color = colour, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium)
        Text(t.format(half), color = colour.copy(alpha = 0.7f), fontSize = 10.sp, lineHeight = 12.sp)
    }
}

/**
 * A task at its time: a pill as long as it takes, in its space's colour, filling up while it goes on. Outside the
 * selection it is thin and pale unless it conflicts. A tap opens it, and only the selection has rings to tick.
 */
@Composable
private fun BlockRow(b: TimelineItem.Block, c: Space, state: TimelineUiState, top: Boolean, bottom: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val t = b.task
    val dimmed = b.elsewhere && !b.overlaps
    val minutes = b.minutes
    val pill = if (minutes == null) MomentHeight else (minutes * 1f).dp.coerceIn(ShortestBlock, LongestBlock)
    val isToday = state.plan.day == state.today
    val nowMinute = state.now.hour * 60 + state.now.minute
    // how much of it has gone, while it goes on (a moment has no length to fill)
    val going = isToday && !t.done && minutes != null && nowMinute >= b.startMinute && nowMinute < b.endMinute
    val elapsed = if (going) (nowMinute - b.startMinute).toFloat() / minutes else 0f
    val inProgress = t.statusAt(state.now) == TaskStatus.InProgress
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = pill + 12.dp)
            .clickable(onClickLabel = "Open task", onClick = onOpen),
    ) {
        Column(
            Modifier.width(TimeColumn).fillMaxHeight().padding(top = 2.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            TimeLabel(b.start, if (t.done || dimmed) Ink.Faint else Ink.Text, strong = !dimmed)
            // the end, at the bottom of a pill long enough to hold both
            if (b.end != null && pill >= 72.dp) TimeLabel(b.end!!, Ink.Faint, strong = false)
        }
        Box(Modifier.width(TrackColumn).fillMaxHeight().track(Ink.Line, top, bottom), contentAlignment = Alignment.TopCenter) {
            val width = if (dimmed) ElsewhereWidth else PillWidth
            Box(
                Modifier
                    .width(width)
                    .height(pill)
                    .clip(RoundedCornerShape(width / 2))
                    .background(if (t.done || going || dimmed) c.container else c.main),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (going) Box(
                    Modifier.fillMaxWidth().fillMaxHeight(elapsed.coerceIn(0.08f, 1f)).background(if (dimmed) c.main.copy(alpha = 0.3f) else c.main),
                )
                Box(Modifier.size(width), contentAlignment = Alignment.Center) {
                    if (t.done) Icon(AppIcons.CheckBold, null, tint = c.ink, modifier = Modifier.size(if (dimmed) 12.dp else 18.dp))
                    // the space's initial: with other spaces here too, it tells them apart at a glance
                    else if (dimmed) Text(c.name.take(1).uppercase(), color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    else Text(c.name.take(1).uppercase(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.weight(1f).padding(top = 1.dp, bottom = 16.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Title(t, dimmed)
            val span = b.end?.let { "${b.start.format(clockShort)} – ${clockLabel(it)} · ${durationLabel(minutes!!)}" } ?: clockLabel(b.start)
            Text(span, color = if (dimmed) Ink.Faint else Ink.Muted, fontSize = 13.sp)
            if (going) Text(
                "Now · ${durationLabel(b.endMinute - nowMinute)} left",
                color = if (dimmed) Ink.Faint else c.ink, fontSize = 13.sp, fontWeight = if (dimmed) FontWeight.Medium else FontWeight.Bold,
            )
            Where(t, c, state, dimmed) {
                if (b.overlaps) {
                    Icon(AppIcons.Warning, null, tint = Ink.Danger, modifier = Modifier.size(14.dp))
                    Text("Overlaps", color = Ink.Danger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (b.elsewhere) Spacer(Modifier.width(44.dp)) else CheckRing(t, c, inProgress, onToggle)
    }
}

/** The colour of a calendar or an event, opaque; the calendar app's grey for one without. */
private fun eventColour(e: CalendarEvent): Color = if (e.color == 0) Color(0xFF9E9E9E) else Color(e.color).copy(alpha = 1f)

/** "Wed 25 Nov, 9:00 PM", or the time alone on [day]. */
private fun whenLabel(at: java.time.LocalDateTime, day: LocalDate): String =
    if (at.toLocalDate() == day) clockLabel(at.toLocalTime()) else "${dateLabel(at.toLocalDate())}, ${clockLabel(at.toLocalTime())}"

/**
 * An event of a calendar at its time: a pill as long as it lasts, ringed in the calendar's colour and pale inside, as
 * it is nothing to tick. A tap opens it in the calendar app.
 */
@Composable
private fun EventRow(item: TimelineItem.Event, state: TimelineUiState, top: Boolean, bottom: Boolean, onOpen: () -> Unit) {
    val e = item.event
    val colour = eventColour(e)
    val day = state.plan.day
    val minutes = item.minutes
    val pill = if (minutes == null) MomentHeight else (minutes * 1f).dp.coerceIn(ShortestBlock, LongestBlock)
    val nowMinute = state.now.hour * 60 + state.now.minute
    val going = day == state.today && minutes != null && nowMinute >= item.startMinute && nowMinute < item.endMinute
    val elapsed = if (going) (nowMinute - item.startMinute).toFloat() / minutes!! else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = pill + 12.dp)
            .clickable(onClickLabel = "Open in the calendar", onClick = onOpen),
    ) {
        Column(
            Modifier.width(TimeColumn).fillMaxHeight().padding(top = 2.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            TimeLabel(item.start, Ink.Text, strong = true)
            if (item.end != null && pill >= 72.dp) TimeLabel(item.end!!, Ink.Faint, strong = false)
        }
        Box(Modifier.width(TrackColumn).fillMaxHeight().track(Ink.Line, top, bottom), contentAlignment = Alignment.TopCenter) {
            val shape = RoundedCornerShape(PillWidth / 2)
            Box(
                Modifier
                    .width(PillWidth)
                    .height(pill)
                    .clip(shape)
                    // opaque under the pale colour: the line the day hangs on doesn't show through
                    .background(Ink.Surface)
                    .background(colour.copy(alpha = 0.18f))
                    .border(2.dp, colour, shape),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (going) Box(Modifier.fillMaxWidth().fillMaxHeight(elapsed.coerceIn(0.08f, 1f)).background(colour.copy(alpha = 0.45f)))
                Box(Modifier.size(PillWidth), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.CalSmall, null, tint = colour, modifier = Modifier.size(18.dp))
                }
            }
        }
        Column(Modifier.weight(1f).padding(top = 1.dp, bottom = 16.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(e.title.ifBlank { "(No title)" }, color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            val span = when {
                minutes == null -> clockLabel(item.start)
                // all of it on this day: as a task's
                e.start.toLocalDate() == day && e.end.toLocalDate() == day ->
                    "${item.start.format(clockShort)} – ${clockLabel(item.end!!)} · ${durationLabel(minutes)}"
                // it began before or goes on after: when, really
                else -> "${whenLabel(e.start, day)} – ${whenLabel(e.end, day)}"
            }
            Text(span, color = Ink.Muted, fontSize = 13.sp)
            if (going) Text("Now · ${durationLabel(item.endMinute - nowMinute)} left", color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            EventWhere(e, colour, state)
        }
        Spacer(Modifier.width(44.dp))
    }
}

/** The calendar an event is in, and where it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventWhere(e: CalendarEvent, colour: Color, state: TimelineUiState) {
    FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.calendarNames[e.calendar]?.let { name ->
            Meta {
                Box(Modifier.size(8.dp).background(colour, CircleShape))
                Text(name, color = Ink.Muted, fontSize = 13.sp)
            }
        }
        if (e.location.isNotBlank()) Meta {
            Icon(AppIcons.Place, null, tint = Ink.Muted, modifier = Modifier.size(14.dp))
            Text(e.location, color = Ink.Muted, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** An event that takes the whole [day]: a birthday, a holiday, a trip. A tap opens it in the calendar app. */
@Composable
private fun AllDayRow(e: CalendarEvent, day: LocalDate, state: TimelineUiState, onOpen: () -> Unit) {
    val colour = eventColour(e)
    // the last day it takes: an all-day event ends at the start of the day after it
    val until = if (e.allDay) e.end.toLocalDate().minusDays(1) else e.end.toLocalDate()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = "Open in the calendar", onClick = onOpen)
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(4.dp).height(36.dp).background(colour, RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(e.title.ifBlank { "(No title)" }, color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            val more = when {
                !e.allDay -> "${whenLabel(e.start, day)} – ${whenLabel(e.end, day)}"
                until.isAfter(day) -> "Until ${dateLabel(until)}"
                else -> null
            }
            val detail = listOfNotNull(state.calendarNames[e.calendar], more, e.location.ifBlank { null }).joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, color = Ink.Muted, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** Opens [event] in the phone's calendar app, at this time it happens; with none to open it, nothing happens. */
private fun openEvent(context: Context, event: CalendarEvent) {
    val zone = if (event.allDay) ZoneOffset.UTC else ZoneId.systemDefault()
    val intent = Intent(Intent.ACTION_VIEW, event.link.toUri())
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start.atZone(zone).toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.atZone(zone).toInstant().toEpochMilli())
    runCatching { context.startActivity(intent) }
}

/** Free time between two tasks: a dashed stretch of the line, a little longer the more time there is. */
@Composable
private fun FreeRow(f: TimelineItem.Free) {
    val height = (f.minutes / 3f).dp.coerceIn(36.dp, 72.dp)
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(TimeColumn))
        Box(Modifier.width(TrackColumn).fillMaxHeight().track(Ink.Handle, top = false, bottom = false, dashed = true))
        Icon(AppIcons.Hourglass, null, tint = Ink.Faint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text("${durationLabel(f.minutes)} free", color = Ink.Faint, fontSize = 13.sp)
    }
}

/** The time it is: a red line across the day, as on a calendar. */
@Composable
private fun NowRow(time: LocalTime, top: Boolean, bottom: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = "Now, ${clockLabel(time)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            time.format(clockShort), color = Ink.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End, modifier = Modifier.width(TimeColumn),
        )
        Box(Modifier.width(TrackColumn).fillMaxHeight().track(Ink.Line, top, bottom, stopAt = 16.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(12.dp).background(Ink.Danger, CircleShape).border(2.dp, Ink.Surface, CircleShape))
        }
        Box(Modifier.weight(1f).height(2.dp).background(Ink.Danger, RoundedCornerShape(1.dp)))
    }
}
