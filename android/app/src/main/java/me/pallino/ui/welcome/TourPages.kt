package me.pallino.ui.welcome

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.pallino.data.NoteId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.focus.Mood
import me.pallino.logic.focus.pallinoMood
import me.pallino.logic.focusContextOf
import me.pallino.logic.pool.PoolTime
import me.pallino.logic.pool.poolSections
import me.pallino.logic.rankAll
import me.pallino.logic.timeline.openByDay
import me.pallino.logic.timeline.planDay
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalClock
import me.pallino.ui.common.PallinoMascot
import me.pallino.ui.focus.FocusAction
import me.pallino.ui.focus.FocusMode
import me.pallino.ui.focus.FocusUiState
import me.pallino.ui.pool.*
import me.pallino.ui.theme.Ink
import me.pallino.ui.timeline.TimelineAction
import me.pallino.ui.timeline.TimelineScreen
import me.pallino.ui.timeline.TimelineUiState
import java.time.LocalDate
import java.time.LocalDateTime

private enum class FocusVisit { New, Open, Seen }
private enum class Direction { Left, Right, Down }

/** All three pages and Focus work on the same throwaway list, even when a box is ticked in another view. */
@Composable
internal fun TourPages(
    task: Task, project: String?, personal: Space, now: LocalDateTime, onEdit: () -> Unit, onExit: () -> Unit,
) {
    val spaces = remember { listOf(personal, Space("University", 2, id = SpaceId("tour-study"))) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val space = spaces.firstOrNull { it.id.value == selected }
    val switch = remember { SpaceSwitch() }
    val pager = rememberPagerState(PoolPages.TASKS) { PoolPages.COUNT }
    val scope = rememberCoroutineScope()
    val page = pager.settledPage
    var sawTimeline by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page) { if (page == PoolPages.TIMELINE) sawTimeline = true }
    var focus by rememberSaveable { mutableStateOf(FocusVisit.New) }
    val today = now.toLocalDate()
    var day by rememberSaveable { mutableStateOf(requireNotNull(task.day)) }
    var done by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val tasks = remember(task, done) {
        listOf(
            task,
            Task(TaskId("tour-books"), spaces[1].id, "Return library books", day = today),
            Task(TaskId("tour-walk"), personal.id, "Choose a hiking trail"),
        ).map { it.copy(done = it.id.value in done) }
    }
    fun toggle(id: TaskId) {
        done = if (id.value in done) done - id.value else done + id.value
    }
    var detail by remember { mutableStateOf<Task?>(null) }
    fun open(id: TaskId) {
        if (id == task.id) onEdit() else detail = tasks.first { it.id == id }
    }
    detail?.let { t ->
        AlertDialog(
            onDismissRequest = { detail = null }, title = { Text(t.title) },
            text = { Text(spaces.first { it.id == t.space }.name + " · " + (t.day?.let { dayOf(it, today) } ?: "No date")) },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } },
        )
    }
    if (focus == FocusVisit.Open) {
        TourBar(3, onExit)
        TourFocus(tasks, spaces, now, ::toggle, ::open) { focus = FocusVisit.Seen }
        return
    }
    fun go(to: Int) { scope.launch { pager.animateScrollToPage(to) } }
    BackHandler(page != PoolPages.TASKS || switch.open || space != null) {
        when {
            switch.open -> switch.close()
            space != null -> selected = null
            else -> go(PoolPages.TASKS)
        }
    }

    val step = when {
        page == PoolPages.NOTES -> 5
        focus == FocusVisit.Seen && page == PoolPages.TASKS -> 4
        sawTimeline && page == PoolPages.TASKS -> 3
        else -> 2
    }
    TourBar(step, onExit)
    // Keep the hints inside the pager. A swipe across the arrow itself works just like one across the page.
    HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !switch.open) { at ->
        Column(Modifier.fillMaxSize()) {
            when (at) {
                PoolPages.TIMELINE -> {
                    val state = remember(tasks, day, space) {
                        TimelineUiState(
                            isLoading = false, today = today, now = now, space = space, spaces = spaces.associateBy { it.id },
                            plan = planDay(tasks, day, now, space?.id), open = openByDay(tasks, now, space?.id),
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        TimelineScreen(state, onAction = {
                            when (it) {
                                is TimelineAction.DayPicked -> day = it.day
                                is TimelineAction.Toggled -> toggle(it.id)
                                else -> Unit
                            }
                        }, onOpenTask = ::open, beside = PoolBeside(space?.id, null) {})
                    }
                    SwipeHint("Swipe left to return to Tasks", Direction.Left, done.isNotEmpty()) { go(PoolPages.TASKS) }
                }
                PoolPages.TASKS -> {
                    val enterFocus = { focus = FocusVisit.Open }
                    PullForFocus(enterFocus, Modifier.weight(1f).fillMaxWidth()) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            TourHeading(at, space?.name ?: "Tasks")
                            val hours24 = DateFormat.is24HourFormat(LocalContext.current)
                            for (section in poolSections(tasks.filter { space == null || it.space == space.id }, today)) {
                                SectionLine(section.label(today)) { TasksLeft(section.tasks.size, Ink.Muted, section.isDone) }
                                for (t in section.tasks) {
                                    val withDay = section.time != PoolTime.Today && section.time != PoolTime.Tomorrow
                                    PoolRow(
                                        t, spaces.first { it.id == t.space }, whenOf(t, today, hours24, withDay),
                                        project.takeIf { t.id == task.id }, null, onToggle = { toggle(t.id) }, onOpen = { open(t.id) },
                                    )
                                }
                            }
                        }
                    }
                    val happy = done.isNotEmpty()
                    when {
                        !sawTimeline -> SwipeHint("Swipe right for Timeline", Direction.Right, happy) { go(PoolPages.TIMELINE) }
                        focus == FocusVisit.New -> SwipeHint("Pull down until Focus opens", Direction.Down, happy, enterFocus)
                        else -> SwipeHint("Swipe left to find Notes", Direction.Left, happy) { go(PoolPages.NOTES) }
                    }
                }
                PoolPages.NOTES -> {
                    fun pick(s: Space?) { selected = s?.id?.value }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        TourNotes(spaces, space, today)
                        SpaceColumn(switch, spaces, space, ALL_SPACES, ::pick)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = LinePadding),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SpaceButton(switch, spaces, space, "Space: ${space?.name ?: ALL_SPACES}", ::pick)
                        Text(
                            when {
                                switch.open -> "Pick a space to see just its notes."
                                space != null -> "Only notes in ${space.name} are showing."
                                else -> "Tap the layers to filter notes by space."
                            },
                            color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp,
                            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    if (space != null) TourButton("Finish tour", onExit)
                }
            }
        }
    }
}

/** Use the real Focus ranking and close button. The separate daily review is outside the tour. */
@Composable
private fun TourFocus(
    tasks: List<Task>, spaces: List<Space>, now: LocalDateTime,
    onToggle: (TaskId) -> Unit, onOpen: (TaskId) -> Unit, onLeave: () -> Unit,
) {
    BackHandler(onBack = onLeave)
    val state = remember(tasks) {
        val context = focusContextOf(spaces, emptyList(), now)
        FocusUiState(
            isLoading = false, spaces = spaces, tasks = tasks, today = now.toLocalDate(), context = context,
            ranked = rankAll(tasks, context), pallino = pallinoMood(tasks, now, if (tasks.any { it.done }) now else null),
        )
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            FocusMode(state, onAction = { if (it is FocusAction.Toggled) onToggle(it.id) }, onReview = {}, onOpenTask = onOpen, onExit = onLeave)
        }
        Text(
            "Focus puts urgent, overdue and today’s tasks first. Tap × to return to the list.",
            color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** A tap works too, including with touch exploration on. The arrow follows the direction of the finger. */
@Composable
private fun SwipeHint(label: String, direction: Direction, happy: Boolean, onClick: () -> Unit) {
    val right = direction == Direction.Right
    val down = direction == Direction.Down
    val shift = remember(label) { Animatable(0f) }
    LaunchedEffect(label) {
        repeat(2) {
            shift.animateTo(1f, tween(460))
            shift.animateTo(0f, tween(350))
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp)).background(Ink.Chip)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PallinoMascot(
            if (happy) Mood.Happy else Mood.Calm,
            Modifier.size(58.dp).graphicsLayer {
                if (down) translationY = 6.dp.toPx() * shift.value
                else rotationZ = (if (right) 12f else -12f) * shift.value
            },
            cheers = if (happy) 1 else 0,
        )
        Text(label, color = Ink.Text, fontWeight = FontWeight.Medium, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Icon(
            if (down) AppIcons.ArrowDown else AppIcons.Back, null, tint = Ink.Text,
            modifier = Modifier.padding(horizontal = 10.dp).size(24.dp).graphicsLayer {
                scaleX = if (right) -1f else 1f
                val travel = 9.dp.toPx() * shift.value
                translationX = if (down) 0f else if (right) travel else -travel
                translationY = if (down) travel else 0f
            },
        )
    }
}

@Composable
private fun TourHeading(page: Int, title: String) = Row(
    Modifier.padding(start = 24.dp, top = 12.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    PageMark(page)
    Text(title, color = Ink.Text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
}

@Composable
private fun TourNotes(spaces: List<Space>, space: Space?, today: LocalDate) {
    val zone = LocalClock.current.zone
    val notes = remember {
        listOf(
            NoteHeader(NoteId("call"), spaces[0].id, "Call with Luca", preview = "- [ ] Pick a trail\n- [ ] Check the weather"),
            NoteHeader(NoteId("study"), spaces[1].id, "Study group", preview = "Meet in the library. Bring last week’s notes."),
        )
    }
    var open by remember { mutableStateOf<NoteHeader?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TourHeading(PoolPages.NOTES, space?.name ?: "Notes")
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((i, note) in notes.withIndex()) {
                if (space == null || note.space == space.id) Box(Modifier.weight(1f)) {
                    PoolNoteCard(remember(note) { poolNoteUi(note, null, zone) }, spaces[i], today) { open = note }
                }
            }
        }
        if (space != null) Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PallinoMascot(Mood.Happy, Modifier.size(128.dp))
            TourTitle("You’re all set!")
            TourText("Tap your initials in Tasks to add a space. The switch appears once you have two.")
        }
    }
    open?.let { note ->
        AlertDialog(
            onDismissRequest = { open = null }, title = { Text(note.title) }, text = { Text(note.preview.replace("- [ ] ", "☐ ")) },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Close") } },
        )
    }
}
