package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SwipeAction
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.TaskFilters
import me.pallino.logic.appendSpoken
import me.pallino.logic.firstDay
import me.pallino.logic.fromSpeech
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolGroup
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
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.bg
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.ProfileButton
import kotlinx.coroutines.launch

/**
 * [writeNow]: opened on its line (the one at the bottom of another page); [addNow]: to write a task (the New task shortcut);
 * [onWriting] says it is done.
 * [timeline] is the page at the left of the tasks, and the notes are at their right; [onFocus] leaves only what can't wait.
 */
@Composable
fun PoolRoute(
    viewModel: PoolViewModel, notesModel: PoolNotesViewModel, toaster: Toaster, writeNow: Boolean, addNow: Boolean = false, onWriting: () -> Unit, onOpenTask: (TaskId) -> Unit, onOpenNote: (NoteId) -> Unit, onGo: (PathTarget) -> Unit, onFocus: () -> Unit,
    /** A note just made, to write in. */
    onWriteNote: (NoteId) -> Unit = onOpenNote,
    pages: PoolPages = rememberPoolPages(), timeline: @Composable (PoolBeside) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // the line looks for notes from any page, so they are followed here and not on theirs
    val notes by notesModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.place, state.tag) { notesModel.onAction(PoolNotesAction.Narrowed(state.place.space, state.tag?.projects?.mapTo(mutableSetOf()) { it.id })) }
    val reading = state.reading?.takeIf { it.findsNotes }
    LaunchedEffect(reading?.noteWords, reading?.projects) { notesModel.onAction(if (reading == null) PoolNotesAction.Left else PoolNotesAction.LookedFor(reading.noteWords, reading.projects)) }
    val scope = rememberCoroutineScope()
    var making by remember { mutableStateOf(false) }
    val onNewNote: () -> Unit = {
        if (!making) {
            making = true
            scope.launch {
                try {
                    // the last written is the first: seen there on the way back
                    viewModel.newNote()?.let { pages.notes.requestScrollToItem(0); onWriteNote(it) }
                } finally { making = false }
            }
        }
    }
    PoolScreen(state, notes, viewModel.draft, toaster, pages, writeNow, addNow, onWriting, viewModel::onAction, onOpenTask, onGo, onFocus, timeline, onOpenNote, onNewNote) { onUser ->
        PoolNotesRoute(notesModel, notes, state, pages.notes, onUser, onOpenNote, pages::toTasks, viewModel::onAction)
    }
}

/**
 * The tasks, with the days at their left and the notes at their right, and the line under all of them: it stays where it is
 * from one to the other, with the space chosen on it. The user's page comes over all of it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PoolScreen(
    state: PoolUiState, notesFound: PoolNotesUiState, draft: PoolDraft, toaster: Toaster, pages: PoolPages, writeNow: Boolean, addNow: Boolean, onWriting: () -> Unit, onAction: (PoolAction) -> Unit,
    onOpenTask: (TaskId) -> Unit, onGo: (PathTarget) -> Unit, onFocus: () -> Unit, timeline: @Composable (PoolBeside) -> Unit,
    onOpenNote: (NoteId) -> Unit, onNewNote: () -> Unit, notes: @Composable (onUser: () -> Unit) -> Unit,
) {
    val today = LocalToday.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val pager = pages.pager
    val toTasks: () -> Unit = { scope.launch { pager.animateScrollToPage(PoolPages.TASKS) } }
    val writing = draft.line.text.isNotBlank()
    val keyboardUp = WindowInsets.isImeVisible
    // on the page of notes the line only looks for what there is
    val finds = pager.currentPage == PoolPages.NOTES
    // another place is seen from its top; the same one, come back to, as it was left
    LaunchedEffect(state.isLoading, state.place) {
        if (state.isLoading) return@LaunchedEffect
        val before = pages.shown
        pages.shown = state.place
        if (before != null && before != state.place) pages.notes.scrollToItem(0)
        if (before != null && before != state.place && (state.place.space != null || before.space == null)) pages.list(state.place.space).scrollToItem(0)
    }
    val switch = remember { SpaceSwitch() }
    // a task is being written, on the sheet for it
    var adding by rememberSaveable { mutableStateOf(false) }
    val add = { switch.close(); adding = true }
    var picking by remember { mutableStateOf<Pair<Task, SwipeAction>?>(null) }
    val voice = rememberPoolVoice(
        state.capture.speechLanguage, onProblem = { toaster.show(it) },
        onHeard = { said ->
            if (pager.currentPage == PoolPages.NOTES) return@rememberPoolVoice onAction(PoolAction.Written(written(appendSpoken(draft.line.text, said))))
            // "progetto tesi" is heard as &tesi, which is a "#" here
            val heard = spokenTasks(said).map { fromSpeech(it, state.tags.flatMap(PoolTag::projects).map(Project::name)).replace(" &", " #") }
            when {
                heard.isEmpty() -> toaster.show("Didn’t catch that")
                heard.size == 1 -> onAction(PoolAction.Written(written(appendSpoken(draft.line.text, heard.single()))))
                else -> onAction(PoolAction.Heard(heard))
            }
        },
    )
    val toggle = taskToggle(state, onAction)
    if (writeNow && !state.isLoading) LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show(); onWriting() }
    if (addNow && !state.isLoading) LaunchedEffect(Unit) { add(); onWriting() }
    BackHandler(writing || pager.currentPage != PoolPages.TASKS || !state.place.isAll) {
        if (writing) { onAction(PoolAction.Cleared); focusManager.clearFocus() }
        else if (pager.currentPage != PoolPages.TASKS) toTasks()
        else onAction(PoolAction.Went(state.place.out()))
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
                    words = if (section == null) s.reading?.finding?.words.orEmpty() else emptyList(),
                    late = section != null && !t.done && t.firstDay()?.isBefore(today) == true, under = section?.group,
                )
            }
        }
    }
    val reading = state.reading
    // a project is a list of tasks: opened from the days, it is there that it shows
    fun opens(to: PoolPlace?) { if (to?.tag != null && pager.currentPage == PoolPages.TIMELINE) toTasks() }
    // the notes found are on their own page: a button goes there, and one there comes back
    val finding = reading?.finding?.takeIf { writing && !finds && !adding }
    val onUser = { focusManager.clearFocus(); pages.onUser = true }
    // how much of the pages the line is over
    var line by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Ink.Surface)) {
        // with the keyboard up a finger that slides is on the words: it changes no page
        HorizontalPager(pager, Modifier.fillMaxSize().covered(pages.onUser || finding != null || adding), userScrollEnabled = !keyboardUp) { page ->
            when (page) {
                PoolPages.TIMELINE -> Box(Modifier.leaving { line }) {
                    timeline(PoolBeside(state.place.space, state.tag?.projects?.mapTo(mutableSetOf()) { it.id }) { state.tag?.let { TagChip(it, state, onAction) } })
                }
                PoolPages.NOTES -> Box(Modifier.leaving { line }) { notes(onUser) }
                // another space is the same page with other tasks: nothing moves
                else -> if (!state.isLoading) AnimatedContent(
                    state, Modifier.leaving { line }, contentKey = { it.place.space }, label = "space",
                    transitionSpec = { fadeIn(tween(SWITCH)) togetherWith fadeOut(tween(SWITCH)) },
                ) { s -> PoolList(s, pages.list(s.place.space), row, onUser, onFocus, onAction) { onAction(PoolAction.Written(written(it))); focus.requestFocus() } }
            }
        }
        Column(Modifier.fillMaxSize().covered(pages.onUser || adding)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (finding != null) Box(Modifier.fillMaxSize().background(Ink.Surface).statusBarsPadding()) {
                    Found(finding, state, if (reading.findsNotes) notesFound.found.orEmpty().size else 0, pages::toNotes, { row(state, it, null) }) { onAction(PoolAction.Went(it)); opens(it) }
                }
                if (!writing && !keyboardUp && !switch.open) PageMarks(pager, Modifier.align(Alignment.BottomCenter)) { page -> scope.launch { pager.animateScrollToPage(page) } }
                if (!writing && !keyboardUp && !switch.open && !voice.on) NewButton(finds, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 8.dp)) { if (finds) onNewNote() else add() }
                SpaceColumn(switch, state.spaces, goesTo(state, reading?.named, writing && !finds), none = if (writing && !finds) ANY_SPACE else ALL_SPACES) { pickSpace(it, if (finds) "" else draft.line.text, onAction) }
            }
            Column(Modifier.fillMaxWidth().onSizeChanged { line = it.height }.background(Ink.Surface).navigationBarsPadding().imePadding()) {
                PoolLineBar(state, draft.line, finds, voice, focus, switch, onTask = add) { a ->
                    if (finds) {
                        // nothing is added from here: Enter opens a place, or is done with the keyboard, and what is pasted is looked for
                        if (a == PoolAction.Entered && reading?.takeIf { it.text == draft.line.text }?.opens == null) return@PoolLineBar focusManager.clearFocus()
                        if (a is PoolAction.Written && '\n' in a.value.text) return@PoolLineBar onAction(PoolAction.Written(written(a.value.text.split('\n').filter { it.isNotBlank() }.joinToString(" "))))
                    }
                    if (a == PoolAction.Entered) opens(reading?.takeIf { it.text == draft.line.text }?.opens)
                    onAction(a)
                }
            }
        }
        if (adding && !state.isLoading) NewTaskSheet(state, draft.line, { a ->
            // the name of a place alone opens it
            if (a == PoolAction.Entered) reading?.takeIf { it.text == draft.line.text }?.opens?.let { adding = false; opens(it) }
            onAction(a)
        }) { focusManager.clearFocus(); adding = false }
        AnimatedVisibility(pages.onUser, enter = slideInHorizontally(tween(USER)) { it }, exit = slideOutHorizontally(tween(USER)) { it }) {
            PoolProfilePage(state, onGo) { pages.onUser = false }
        }
    }
    BackHandler(switch.open) { switch.close() }
    BackHandler(pages.onUser) { pages.onUser = false }
    OpenedTask(state, draft.edit, onAction, onOpenTask, onOpenNote = onOpenNote)
    picking?.let { (t, what) ->
        val isDay = what == SwipeAction.Day
        DayPickerDialog(if (isDay) t.day else t.deadline, onPick = { onAction(PoolAction.DatePicked(t.id, it, isDay)) }, onDismiss = { picking = null })
    }
}

/** How long, in milliseconds, a space takes to be there: less than one waits for. */
private const val SWITCH = 80

/** And the user's page to come over the others, from the side of the picture it opens from. */
private const val USER = 200

/** Not read aloud nor found while it is [under] something else. */
private fun Modifier.covered(under: Boolean) = if (under) clearAndSetSemantics {} else this

/** Leaves at its bottom the room [taken] by what is over it, read as it is laid out: a line growing redraws nothing else. */
private fun Modifier.leaving(taken: () -> Int) = layout { content, room ->
    val placed = content.measure(room.copy(minHeight = 0, maxHeight = (room.maxHeight - taken()).coerceAtLeast(0)))
    layout(room.maxWidth, room.maxHeight) { placed.place(0, 0) }
}

/** What [state] shows, all of it or a space's, with the ways to divide it at the top. */
@Composable
private fun PoolList(
    state: PoolUiState, list: LazyListState, row: @Composable (PoolUiState, Task, PoolSection) -> Unit, onUser: () -> Unit, onFocus: () -> Unit,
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
    PullForFocus(onFocus, Modifier.fillMaxSize().background(tint).statusBarsPadding()) {
        LazyColumn(Modifier.fillMaxSize().background(Ink.Surface), list, contentPadding = PaddingValues(bottom = 72.dp)) {
            item("top") { Top(PoolPages.TASKS, state, whereOne(state), if (state.isNew) "" else if (state.filters.any) tasksSaid(state.here.toDo) + ", filtered" else state.here.said(), Modifier.background(tint), onUser) }
            if (!state.isNew) item("groupings") { GroupingsRow(state, onAction, Modifier.background(tint)) }
            if (state.isNew) item("new") { FirstTime(onTry) }
            else if (state.filters.any && state.sections.isEmpty()) item("clear") { NothingFiltered("No task is like that here.") { onAction(PoolAction.Filtered(TaskFilters())) } }
            else if (state.sections.all { it.isDone }) item("clear") { Quiet(if (state.done > 0) "All done here." else "Nothing to do here.") }
            state.sections.forEach { s ->
                stickyHeader(s.key) { SectionHead(s, state, onAction) }
                if (!s.isDone || state.showDone) items(s.tasks, key = { it.id.value }) { row(state, it, s) }
            }
        }
        val stops = remember(state.sections, state.showDone, ahead, today) { railStops(state, ahead) }
        PoolRail(list, stops, Modifier.align(Alignment.CenterEnd))
    }
}

/** How many rows are over the first section. */
private fun headRows(state: PoolUiState): Int =
    // the top, then what the list is divided by or, with nothing written yet, how to begin
    2 + (if (!state.isNew && state.sections.all { it.isDone }) 1 else 0)

private fun shownRows(s: PoolSection, state: PoolUiState): Int = if (s.isDone && !state.showDone) 0 else s.tasks.size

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

/** The [page] one is on, where ([title], in the space's colours when it is one) and how much there is ([said]); at the right the user, where their page is. */
@Composable
internal fun Top(page: Int, state: PoolUiState, title: String, said: String, modifier: Modifier, onUser: () -> Unit) = Row(
    modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    PageMark(page, tint = state.space?.ink ?: Ink.Text)
    Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.space?.let { SpaceMark(it, 15.dp) }
            Text(
                title, color = state.space?.ink ?: Ink.Text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
            )
        }
        if (said.isNotEmpty()) Text(said, color = Ink.Muted, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    ProfileButton(state.initials, onUser, action = "Open")
}

/** The name of the space chosen, or today: the same over the tasks and the notes. */
internal fun whereOne(state: PoolUiState): String = state.space?.name ?: state.today.format(DAY)

private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

/** What the list can be divided by, the one it is standing out; before them the project it is narrowed to, which a tap leaves. */
@Composable
private fun GroupingsRow(state: PoolUiState, onAction: (PoolAction) -> Unit, modifier: Modifier) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    ChipsRow(modifier, filtered = state.filters.any, onFilters = { filtering = true }) {
        state.tag?.let { t -> item("tag") { TagChip(t, state, onAction) } }
        items(state.groupings, key = { it.key }) { g ->
            val on = g == state.grouping
            Chip(g.label(), { onAction(PoolAction.GroupedBy(g)) }, background = if (on) Ink.Accent else Ink.Chip, ink = if (on) Ink.OnAccent else Ink.Text, said = "By ${g.label().lowercase()}", chosen = on)
        }
    }
    if (filtering) TaskFilterSheet(state, onAction) { filtering = false }
}

/** The chips over a list, which scroll, and at their right the way to its filters, under the user's picture. */
@Composable
internal fun ChipsRow(modifier: Modifier, filtered: Boolean, onFilters: () -> Unit, chips: LazyListScope.() -> Unit) = Row(modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    LazyRow(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
    FilterButton(filtered, onFilters)
}

/** The project everything is narrowed to: a tap leaves it. */
@Composable
internal fun TagChip(tag: PoolTag, state: PoolUiState, onAction: (PoolAction) -> Unit, counted: Boolean = true) {
    val open = if (counted) tag.openIn(state.place.space) else 0
    val space = state.spaceOf(tag)
    Chip(
        "#" + tag.slug, { onAction(PoolAction.Went(state.place.copy(tag = null))) }, background = space?.container ?: Ink.NeutralContainer, ink = space?.ink ?: Ink.Text,
        count = open, said = "Only #${tag.slug}${if (counted) ", $open to do" else ""}. Show everything", end = AppIcons.Close,
    )
}

/** The one space [tag]'s tasks are in, whose colour it has; null when they are in several. */
private fun PoolUiState.spaceOf(tag: PoolTag): Space? = tag.spaces.singleOrNull()?.let { id -> spaces.firstOrNull { it.id == id } }

/**
 * What the tasks of [s] have in common and how many they are. A project's shows only its tasks with a tap; the one of what
 * is done folds.
 */
@Composable
private fun SectionHead(s: PoolSection, state: PoolUiState, onAction: (PoolAction) -> Unit) {
    val today = LocalToday.current
    val tag = (s.group as? PoolGroup.Of)?.tag
    val ink = when {
        s.time == PoolTime.Overdue -> Ink.Danger
        tag != null -> state.spaceOf(tag)?.takeIf { state.spaces.size > 1 }?.ink ?: Ink.Text
        else -> Ink.Text
    }
    SectionLine(
        s.label(today),
        if (s.isDone) Modifier.clickable(role = Role.Button) { onAction(PoolAction.DoneShown) }.semantics { stateDescription = if (state.showDone) "Shown" else "Hidden" }
        else if (tag != null) Modifier.clickable(role = Role.Button, onClickLabel = "Show only its tasks") { onAction(PoolAction.Went(state.place.copy(tag = tag.key))) }
        else Modifier,
        ink, s.date(today), leads = if (tag != null) AppIcons.ChevronRight else if (!s.isDone) null else if (state.showDone) AppIcons.ChevronUp else AppIcons.ChevronDown,
    ) { TasksLeft(s.tasks.size, if (ink == Ink.Text) Ink.Muted else ink, done = s.isDone) }
}

@Composable
internal fun Quiet(text: String) = Text(text, color = Ink.Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 12.dp))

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
private fun Found(
    f: PoolFinding, state: PoolUiState,
    /** How many notes have the same words, to look at on their page. */
    notes: Int, onNotes: () -> Unit,
    row: @Composable (Task) -> Unit, onGo: (PoolPlace) -> Unit,
) {
    val list = rememberLazyListState()
    // other words, another list: from its top
    LaunchedEffect(f.words, f.kind) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 72.dp)) {
        items(f.spaces, key = { "space " + it.id.value }) { s ->
            PlaceRow({ SpaceMark(s, 26.dp) }, s.name, state.sections.sumOf { x -> if (x.isDone) 0 else x.tasks.count { it.space == s.id } }.takeIf { state.place.isAll }) { onGo(PoolPlace(s.id)) }
        }
        items(f.tags, key = { "tag " + it.key }) { t ->
            PlaceRow({ Text("#", color = Ink.Muted, fontSize = 24.sp, fontWeight = FontWeight.Bold) }, t.slug, t.openIn(null)) { onGo(PoolPlace(tag = t.key)) }
        }
        val todo = f.tasks.count { !it.done }
        val said = when (f.kind) {
            PoolFinding.Kind.Here -> listOfNotNull("$todo to do".takeIf { todo > 0 }, "${f.tasks.size - todo} done".takeIf { todo < f.tasks.size }).joinToString(", ")
            PoolFinding.Kind.Elsewhere -> "Not here, but elsewhere"
            PoolFinding.Kind.Near -> "Something like it is already here"
            PoolFinding.Kind.Nothing -> if (notes > 0 || f.words.isEmpty() || f.tags.isNotEmpty() || f.spaces.isNotEmpty()) null else "Nothing like it yet"
        }
        if (notes > 0) item("notes") { PlaceRow({ Icon(AppIcons.NoteDoc, null, tint = Ink.Muted, modifier = Modifier.size(24.dp)) }, "Look at " + notesSaid(notes), null, NoteShape, onNotes) }
        if (said != null) item("said") { FoundHead(said) }
        items(f.tasks, key = { it.id.value }) { row(it) }
    }
}

@Composable
internal fun FoundHead(text: String) = Text(
    text, color = Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 6.dp).semantics { heading() },
)

@Composable
internal fun PlaceRow(mark: @Composable () -> Unit, name: String, open: Int?, shape: Shape = RoundedCornerShape(18.dp), onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(shape).background(Ink.Chip).clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { mark() }
        Text(name, color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (open != null) Text("$open to do", color = Ink.Muted, fontSize = 14.sp)
        Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
    }
}
