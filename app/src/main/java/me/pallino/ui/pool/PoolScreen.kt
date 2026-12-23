package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SwipeAction
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.appendSpoken
import me.pallino.logic.fromSpeech
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolSection
import me.pallino.logic.pool.PoolTag
import me.pallino.logic.pool.PoolTime
import me.pallino.logic.pool.slug
import me.pallino.logic.spokenTasks
import me.pallino.ui.AppIcons
import me.pallino.ui.DayPickerDialog
import me.pallino.ui.LocalToday
import me.pallino.ui.SwipeRow
import me.pallino.ui.Toaster
import me.pallino.ui.tasks.CompleteParentDialog
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.bg
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.ProfileButton
import kotlinx.coroutines.launch

/**
 * [writeNow]: opened to write (the New task shortcut, the line at the bottom of another page); [onWriting] says it does.
 * [timeline] is the page at the left of the tasks, given the way back to them; [onFocus] leaves only what can't wait.
 */
@Composable
fun PoolRoute(
    viewModel: PoolViewModel, toaster: Toaster, writeNow: Boolean, onWriting: () -> Unit, onOpenTask: (TaskId) -> Unit, onGo: (PathTarget) -> Unit, onFocus: () -> Unit,
    pages: PoolPages = rememberPoolPages(), timeline: @Composable (onTasks: () -> Unit) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PoolScreen(state, viewModel.draft, toaster, pages, writeNow, onWriting, viewModel::onAction, onOpenTask, onGo, onFocus, timeline)
}

@Composable
fun PoolScreen(
    state: PoolUiState, draft: PoolDraft, toaster: Toaster, pages: PoolPages, writeNow: Boolean, onWriting: () -> Unit, onAction: (PoolAction) -> Unit,
    onOpenTask: (TaskId) -> Unit, onGo: (PathTarget) -> Unit, onFocus: () -> Unit, timeline: @Composable (onTasks: () -> Unit) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val pager = pages.pager
    fun turnTo(page: Int) { scope.launch { pager.animateScrollToPage(page) } }
    val toTasks = { turnTo(PoolPages.TASKS) }
    // the pages beside the tasks have nothing to write on
    LaunchedEffect(pager.currentPage) { if (pager.currentPage != PoolPages.TASKS) focusManager.clearFocus() }
    // a space is over the tasks, and Back leaves it
    HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = state.place.space == null || pager.settledPage != PoolPages.TASKS) { page ->
        when (page) {
            PoolPages.TIMELINE -> timeline(toTasks)
            PoolPages.PROFILE -> PoolProfilePage(state, onGo, toTasks)
            else -> PoolTasks(state, draft, toaster, pages, writeNow, onWriting, onAction, onOpenTask, onFocus, ::turnTo)
        }
    }
    BackHandler(pager.currentPage != PoolPages.TASKS) { toTasks() }
}

/** The tasks and the line at the bottom. [onTurn] goes to a page beside them, as a finger going sideways does. */
@Composable
private fun PoolTasks(
    state: PoolUiState, draft: PoolDraft, toaster: Toaster, pages: PoolPages, writeNow: Boolean, onWriting: () -> Unit, onAction: (PoolAction) -> Unit,
    onOpenTask: (TaskId) -> Unit, onFocus: () -> Unit, onTurn: (Int) -> Unit,
) {
    val today = LocalToday.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val writing = draft.line.text.isNotBlank()
    // another place is seen from its top; the same one, come back to, as it was left
    LaunchedEffect(state.isLoading, state.place) {
        if (state.isLoading) return@LaunchedEffect
        val before = pages.shown
        pages.shown = state.place
        if (before != null && before != state.place && (state.place.space != null || before.space == null)) pages.list(state.place.space).scrollToItem(0)
    }
    var confirm by remember { mutableStateOf<Task?>(null) }
    var picking by remember { mutableStateOf<Pair<Task, SwipeAction>?>(null) }
    val voice = rememberPoolVoice(
        state.capture.speechLanguage, onProblem = { toaster.show(it) },
        onHeard = { said ->
            // "progetto tesi" is heard as &tesi, which is a "#" here
            val heard = spokenTasks(said).map { fromSpeech(it, state.tags.flatMap(PoolTag::projects).map(Project::name)).replace(" &", " #") }
            when {
                heard.isEmpty() -> toaster.show("Didn’t catch that")
                heard.size == 1 -> onAction(PoolAction.Written(written(appendSpoken(draft.line.text, heard.single()))))
                else -> onAction(PoolAction.Heard(heard))
            }
        },
    )
    fun toggle(t: Task) {
        val (done, all) = state.progress[t.id] ?: (0 to 0)
        if (!t.done && done < all) confirm = t else onAction(PoolAction.Toggled(t.id))
    }
    if (writeNow && !state.isLoading) LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show(); onWriting() }
    BackHandler(pages.pager.currentPage == PoolPages.TASKS && (writing || !state.place.isAll)) {
        if (writing) { onAction(PoolAction.Cleared); focusManager.clearFocus() } else onAction(PoolAction.Went(state.place.out()))
    }
    // [section] is null for what is found, which can be of any day and from anywhere
    val row: @Composable (PoolUiState, Task, PoolSection?) -> Unit = { s, t, section ->
        s.spaces.firstOrNull { it.id == t.space }?.let { space ->
            SwipeRow(SwipeAction.Off, if (t.done) SwipeAction.Off else s.swipeLeft, space.main, onSwipe = { a ->
                when (a) {
                    SwipeAction.Complete -> toggle(t)
                    SwipeAction.Day, SwipeAction.Deadline -> picking = t to a
                    else -> onAction(PoolAction.Swiped(t.id, a))
                }
            }) {
                PoolRow(
                    t, space, time = if (t.done) "" else whenOf(t, today, hours24, withDay = section?.time != PoolTime.Today && section?.time != PoolTime.Tomorrow),
                    name = s.names[t.id].takeIf { s.tag == null || section == null }, progress = s.progress[t.id], onToggle = { toggle(t) },
                    onOpen = { focusManager.clearFocus(); onAction(PoolAction.Opened(t.id)) },
                    words = if (section == null) s.reading?.finding?.words.orEmpty() else emptyList(), late = section?.time == PoolTime.Overdue,
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Ink.Surface)) {
        val reading = state.reading
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (writing && reading != null) Box(Modifier.statusBarsPadding()) { Found(reading.finding, state, { row(state, it, null) }) { onAction(PoolAction.Went(it)) } }
            // a space is a page of its own, over everything: it comes from the right and leaves the same way
            else if (!state.isLoading) AnimatedContent(
                state, Modifier.fillMaxSize(), contentKey = { it.place.space }, label = "space",
                transitionSpec = {
                    if (targetState.place.space != null) (slideInHorizontally { it } togetherWith fadeOut()).apply { targetContentZIndex = 1f }
                    else (fadeIn() togetherWith slideOutHorizontally { it }).apply { targetContentZIndex = -1f }
                },
            ) { s -> PoolList(s, pages.list(s.place.space), row, onTurn, onFocus, onAction) { onAction(PoolAction.Written(written(it))); focus.requestFocus() } }
        }
        Column(Modifier.fillMaxWidth().background(Ink.Surface).navigationBarsPadding().imePadding()) {
            PoolLineBar(state, draft.line, voice, focus, onAction)
        }
    }
    state.opened?.let { o ->
        PoolTaskSheet(o, draft.edit, state, onAction, onToggle = ::toggle) { onAction(PoolAction.Closed); onOpenTask(o.task.id) }
    }
    confirm?.let { t ->
        val (done, all) = state.progress[t.id] ?: (0 to 0)
        CompleteParentDialog(
            t, all - done, onAll = { onAction(PoolAction.TreeCompleted(t.id)); confirm = null }, onOnlyThis = { onAction(PoolAction.Toggled(t.id)); confirm = null }, onDismiss = { confirm = null },
        )
    }
    picking?.let { (t, what) ->
        val isDay = what == SwipeAction.Day
        DayPickerDialog(if (isDay) t.day else t.deadline, onPick = { onAction(PoolAction.DatePicked(t.id, it, isDay)) }, onDismiss = { picking = null })
    }
}

/** Everything by time, or a space's page: what [state] shows, with the ways to narrow it at the top. */
@Composable
private fun PoolList(
    state: PoolUiState, list: LazyListState, row: @Composable (PoolUiState, Task, PoolSection) -> Unit, onTurn: (Int) -> Unit, onFocus: () -> Unit,
    onAction: (PoolAction) -> Unit, onTry: (String) -> Unit,
) {
    val today = LocalToday.current
    val tint = state.space?.bg ?: Ink.Surface
    val ahead = headRows(state)
    LaunchedEffect(state.added, state.sections) {
        val at = state.added?.let { rowOf(state, it, ahead) } ?: return@LaunchedEffect
        // over the rows the header and the section's name cover
        list.animateScrollToItem((at - 2).coerceAtLeast(0))
        onAction(PoolAction.AddedShown)
    }
    PullForFocus(on = state.space == null, onFocus, Modifier.fillMaxSize().background(tint).statusBarsPadding()) {
        LazyColumn(Modifier.fillMaxSize().background(Ink.Surface), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item("top") { state.space?.let { SpaceTitle(it, tint) { onAction(PoolAction.Went(PoolPlace())) } } ?: Top(state, onTurn, onAction) }
            if (tagsApart(state)) item("tags") { TagsRow(state, onAction, Modifier.background(tint)) }
            if (state.isNew) item("new") { FirstTime(onTry) }
            else if (state.sections.none { it.time != PoolTime.Done }) item("clear") { Quiet(if (state.done > 0) "All done here." else "Nothing to do here.") }
            state.sections.forEachIndexed { i, s ->
                val done = s.time == PoolTime.Done
                // where there is something for today, or late: the first of the two
                val focus = onFocus.takeIf { i == 0 && state.place.isAll && (s.time == PoolTime.Overdue || s.time == PoolTime.Today) }
                stickyHeader(s.key) { SectionHead(s, open = if (done) state.showDone else null, focus) { onAction(PoolAction.DoneShown) } }
                if (!done || state.showDone) items(s.tasks, key = { it.id.value }) { row(state, it, s) }
            }
        }
        val stops = remember(state.sections, state.showDone, ahead, today) { railStops(state, ahead) }
        PoolRail(list, stops, Modifier.align(Alignment.CenterEnd))
    }
}

/** The tags have a row of their own: with one space only they share the first one, where the spaces would be. */
private fun tagsApart(state: PoolUiState): Boolean = state.tags.isNotEmpty() && (state.space != null || state.spaces.size > 1)

/** How many rows are over the first section. */
private fun headRows(state: PoolUiState): Int =
    1 + (if (tagsApart(state)) 1 else 0) + (if (state.isNew || state.sections.none { it.time != PoolTime.Done }) 1 else 0)

private fun shownRows(s: PoolSection, state: PoolUiState): Int = if (s.time == PoolTime.Done && !state.showDone) 0 else s.tasks.size

/** The row of the list task [id] is on, or null when it isn't listed. */
private fun rowOf(state: PoolUiState, id: TaskId, ahead: Int): Int? {
    var row = ahead
    state.sections.forEach { s ->
        val i = s.tasks.indexOfFirst { it.id == id }
        if (i >= 0 && i < shownRows(s, state)) return row + 1 + i
        row += 1 + shownRows(s, state)
    }
    return null
}

private fun railStops(state: PoolUiState, ahead: Int): List<RailStop> {
    var row = ahead
    return state.sections.map { s -> RailStop(s.label(state.today), row, 1 + shownRows(s, state)).also { row += it.rows } }
}

/** The spaces to go to or, with only one, the projects; and the user at the right, where their page is. The days are at the left, with nothing here that says so. */
@Composable
private fun Top(state: PoolUiState, onTurn: (Int) -> Unit, onAction: (PoolAction) -> Unit) = Row(
    Modifier.fillMaxWidth().background(Ink.Surface).padding(end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (state.spaces.size > 1) LazyRow(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.spaces, key = { it.id.value }) { s -> Chip(s.name, { onAction(PoolAction.Went(PoolPlace(s.id))) }, background = s.container, ink = s.ink) { SpaceMark(s, 17.dp) } }
    } else TagsRow(state, onAction, Modifier.weight(1f), end = 6.dp)
    ProfileButton(state.initials, { onTurn(PoolPages.PROFILE) }, action = "Open")
}

/** The name of a space's page, who is in it, and the way back to everything. */
@Composable
private fun SpaceTitle(space: Space, tint: Color, onBack: () -> Unit) = PageTitle(space.name, onBack, space = space, tint = tint) {
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) { space.people.take(3).forEach { Face(it.name, 28.dp) } }
}

/**
 * The projects, each with how much is left to do, in the colour of its space when it has only one: a tap shows only its
 * tasks, another all of them. The ones with most to do come first, and move there as tasks are added and done.
 */
@Composable
private fun TagsRow(state: PoolUiState, onAction: (PoolAction) -> Unit, modifier: Modifier = Modifier, end: Dp = 16.dp) {
    val row = rememberLazyListState()
    // the first one stays in sight when it is another: a row follows the chip it was on, wherever that has gone
    val first = state.tags.firstOrNull()?.key
    LaunchedEffect(first) { if (row.firstVisibleItemIndex <= 1) row.animateScrollToItem(0) }
    LazyRow(modifier.fillMaxWidth(), row, contentPadding = PaddingValues(start = 16.dp, end = end), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.tags, key = { it.key }) { t ->
            val s = t.spaces.singleOrNull()?.let { id -> state.spaces.firstOrNull { it.id == id } }?.takeIf { state.spaces.size > 1 && state.space == null }
            val open = t.openIn(state.place.space)
            val on = t.key == state.place.tag
            Box(Modifier.animateItem()) {
                Chip(
                    "#" + t.slug, { onAction(PoolAction.Went(state.place.copy(tag = t.key.takeIf { !on }))) }, background = if (on) Ink.Accent else Ink.Chip,
                    ink = if (on) Ink.OnAccent else s?.ink ?: Ink.Text, count = open, said = "#${t.slug}, $open to do", chosen = on,
                )
            }
        }
    }
}

/** A stretch of time and how many tasks it has. [open] for the one that folds: whether its tasks are shown. */
@Composable
private fun SectionHead(s: PoolSection, open: Boolean?, onFocus: (() -> Unit)?, onToggle: () -> Unit) {
    val today = LocalToday.current
    Row(
        Modifier.fillMaxWidth().background(Ink.Surface)
            .then(if (open != null) Modifier.clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = if (open) "Shown" else "Hidden" } else Modifier)
            .padding(start = 24.dp, end = 34.dp, top = 16.dp, bottom = 6.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.label(today), color = if (s.time == PoolTime.Overdue) Ink.Danger else Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            s.date(today)?.let { Text(it, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.alignByBaseline()) }
            Text("${s.tasks.size}", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.alignByBaseline())
        }
        if (open != null) Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
        if (onFocus != null) Row(
            Modifier.weight(1f).wrapContentWidth(Alignment.End).clip(CircleShape).background(Ink.Chip).clickable(role = Role.Button, onClickLabel = "Only what can’t wait", onClick = onFocus)
                .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(AppIcons.Focus, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
            Text("Focus", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Quiet(text: String) = Text(text, color = Ink.Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 12.dp))

/** The first tasks one could write: tapped, they are on the line to change. They show how a day, a person and a "#" are said. */
private val EXAMPLES = listOf("Call grandma tomorrow at 18", "Buy milk #groceries", "Dentist 12 January at 9:30", "Water the plants every week")

@Composable
private fun FirstTime(onTry: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Nothing to do yet", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Write it below the way you would say it. For example:", color = Ink.Muted, fontSize = 16.sp, lineHeight = 23.sp)
        EXAMPLES.forEach { e ->
            Text(
                e, color = Ink.Text, fontSize = 16.sp,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.Chip).clickable(role = Role.Button) { onTry(e) }.padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
    }
}

/** What there is already like the line being written: places to open, and tasks. */
@Composable
private fun Found(f: PoolFinding, state: PoolUiState, row: @Composable (Task) -> Unit, onGo: (PoolPlace) -> Unit) {
    val list = rememberLazyListState()
    // other words, another list: from its top
    LaunchedEffect(f.words, f.kind) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
        items(f.spaces, key = { "space " + it.id.value }) { s ->
            PlaceRow({ SpaceMark(s, 26.dp) }, s.name, state.sections.sumOf { x -> if (x.time == PoolTime.Done) 0 else x.tasks.count { it.space == s.id } }.takeIf { state.place.isAll }) { onGo(PoolPlace(s.id)) }
        }
        items(f.tags, key = { "tag " + it.key }) { t ->
            PlaceRow({ Text("#", color = Ink.Muted, fontSize = 24.sp, fontWeight = FontWeight.Bold) }, t.slug, t.openIn(null)) { onGo(PoolPlace(tag = t.key)) }
        }
        val todo = f.tasks.count { !it.done }
        val said = when (f.kind) {
            PoolFinding.Kind.Here -> listOfNotNull("$todo to do".takeIf { todo > 0 }, "${f.tasks.size - todo} done".takeIf { todo < f.tasks.size }).joinToString(", ")
            PoolFinding.Kind.Elsewhere -> "Not here, but elsewhere"
            PoolFinding.Kind.Near -> "Something like it is already here"
            PoolFinding.Kind.Nothing -> if (f.words.isEmpty() || f.tags.isNotEmpty() || f.spaces.isNotEmpty()) null else "Nothing like it yet"
        }
        if (said != null) item("said") { FoundHead(said) }
        items(f.tasks, key = { it.id.value }) { row(it) }
    }
}

@Composable
private fun FoundHead(text: String) = Text(
    text, color = Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 6.dp).semantics { heading() },
)

@Composable
private fun PlaceRow(mark: @Composable () -> Unit, name: String, open: Int?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(18.dp)).background(Ink.Chip).clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { mark() }
        Text(name, color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (open != null) Text("$open to do", color = Ink.Muted, fontSize = 14.sp)
        Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
    }
}
