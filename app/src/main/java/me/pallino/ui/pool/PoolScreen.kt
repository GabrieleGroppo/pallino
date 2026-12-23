package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.pallino.data.NoteId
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
import me.pallino.ui.workspace.WorkspaceSection

/** [writeNow]: opened to write (the New task shortcut, the line at the bottom of another page); [onWriting] says it does. */
@Composable
fun PoolRoute(
    viewModel: PoolViewModel, toaster: Toaster, writeNow: Boolean, onWriting: () -> Unit,
    onOpenTask: (TaskId) -> Unit, onOpenNote: (id: NoteId, edit: Boolean) -> Unit, onGo: (PathTarget) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    state.newNote?.let { id -> LaunchedEffect(id) { onOpenNote(id, true); viewModel.onAction(PoolAction.NoteOpened) } }
    PoolScreen(state, viewModel.draft, toaster, writeNow, onWriting, viewModel::onAction, onOpenTask, { onOpenNote(it, false) }, onGo)
}

@Composable
fun PoolScreen(
    state: PoolUiState, draft: PoolDraft, toaster: Toaster, writeNow: Boolean, onWriting: () -> Unit, onAction: (PoolAction) -> Unit,
    onOpenTask: (TaskId) -> Unit, onOpenNote: (NoteId) -> Unit, onGo: (PathTarget) -> Unit,
) {
    val today = LocalToday.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val writing = draft.line.text.isNotBlank()
    // each place from its top; the list of everything as it was left
    val everything = rememberLazyListState()
    val inPlace = rememberLazyListState()
    val list = if (state.place.isAll) everything else inPlace
    LaunchedEffect(state.place) { if (!state.place.isAll) inPlace.scrollToItem(0) }
    var confirm by remember { mutableStateOf<Task?>(null) }
    var picking by remember { mutableStateOf<Pair<Task, SwipeAction>?>(null) }
    var places by rememberSaveable { mutableStateOf(false) }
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
    BackHandler(writing || !state.place.isAll) {
        if (writing) { onAction(PoolAction.Cleared); focusManager.clearFocus() } else onAction(PoolAction.Went(state.place.out()))
    }
    val tint = state.space?.bg ?: Ink.Surface
    Column(Modifier.fillMaxSize().background(tint).statusBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Ink.Surface)) {
            val reading = state.reading
            val row: @Composable (Task, PoolSection?) -> Unit = { t, section ->
                state.spaces.firstOrNull { it.id == t.space }?.let { space ->
                    SwipeRow(SwipeAction.Off, if (t.done) SwipeAction.Off else state.swipeLeft, space.main, onSwipe = { a ->
                        when (a) {
                            SwipeAction.Complete -> toggle(t)
                            SwipeAction.Day, SwipeAction.Deadline -> picking = t to a
                            else -> onAction(PoolAction.Swiped(t.id, a))
                        }
                    }) {
                        PoolRow(
                            t, space, time = if (t.done) "" else whenOf(t, today, hours24, withDay = section?.time != PoolTime.Today && section?.time != PoolTime.Tomorrow),
                            name = state.names[t.id].takeIf { state.tag == null || section == null }, progress = state.progress[t.id], onToggle = { toggle(t) },
                            onOpen = { focusManager.clearFocus(); onAction(PoolAction.Opened(t.id)) },
                            words = if (section == null) reading?.finding?.words.orEmpty() else emptyList(), late = section?.time == PoolTime.Overdue,
                        )
                    }
                }
            }
            if (writing && reading != null) Found(reading.finding, state, row, onOpenNote) { onAction(PoolAction.Went(it)) }
            else if (!state.isLoading) {
                val ahead = headRows(state)
                LaunchedEffect(state.added, state.sections) {
                    val row = state.added?.let { rowOf(state, it, ahead) } ?: return@LaunchedEffect
                    // over the rows the header and the section's name cover
                    list.animateScrollToItem((row - 2).coerceAtLeast(0))
                    onAction(PoolAction.AddedShown)
                }
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
                    item("title") { PoolTitle(state, tint, onBack = { onAction(PoolAction.Went(state.place.out())) }) { places = true } }
                    if (spacesShown(state).isNotEmpty()) item("spaces") { Spaces(state, tint) { onAction(PoolAction.Went(it)) } }
                    if (state.tags.isNotEmpty()) item("tags") { Tags(state, tint) { onAction(PoolAction.Went(it)) } }
                    items(state.notes, key = { "note " + it.space.id.value }) { n -> NoteCard(n, state) { n.note?.let { onOpenNote(it.id) } ?: onAction(PoolAction.NoteWanted(n.space.id)) } }
                    if (state.isNew) item("new") { FirstTime { onAction(PoolAction.Written(written(it))); focus.requestFocus() } }
                    else if (state.sections.none { it.time != PoolTime.Done }) item("clear") { Quiet(if (state.done > 0) "All done here." else "Nothing to do here.") }
                    state.sections.forEach { s ->
                        val done = s.time == PoolTime.Done
                        stickyHeader(s.key) { SectionHead(s, open = if (done) state.showDone else null) { onAction(PoolAction.DoneShown) } }
                        if (!done || state.showDone) items(s.tasks, key = { it.id.value }) { row(it, s) }
                    }
                }
                val stops = remember(state.sections, state.showDone, ahead, today) { railStops(state, ahead) }
                PoolRail(list, stops, Modifier.align(Alignment.CenterEnd))
            }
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
    if (places) PoolPlacesSheet(notesOf(state), onGo = { places = false; onGo(it) }) { places = false }
}

/** Notes where one is: in the space shown, or the only one its tag is in, and in the project it is there. */
private fun notesOf(state: PoolUiState): PathTarget {
    val space = state.place.space ?: state.tag?.spaces?.singleOrNull()
    return PathTarget.Overview(WorkspaceSection.Notes, space, space?.let { state.tag?.projectIn(it) }?.id?.value)
}

/** The spaces to go to: all of them from the start, or those a tag is used in; none in a space, or with only one. */
private fun spacesShown(state: PoolUiState): List<Space> = when {
    state.place.space != null || state.spaces.size < 2 -> emptyList()
    state.tag != null -> state.spaces.filter { it.id in state.tag.spaces }.takeIf { it.size > 1 }.orEmpty()
    else -> state.spaces
}

/** How many rows are over the first section. */
private fun headRows(state: PoolUiState): Int =
    1 + (if (spacesShown(state).isNotEmpty()) 1 else 0) + (if (state.tags.isNotEmpty()) 1 else 0) + state.notes.size + (if (state.isNew || state.sections.none { it.time != PoolTime.Done }) 1 else 0)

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

/** Where one is, the way out of it, and the button to the other pages. */
@Composable
private fun PoolTitle(state: PoolUiState, tint: Color, onBack: () -> Unit, onMenu: () -> Unit) {
    val space = state.space
    Row(
        Modifier.fillMaxWidth().background(tint).padding(start = if (state.place.isAll) 20.dp else 4.dp, end = 10.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!state.place.isAll) Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Back, null, tint = Ink.Text, modifier = Modifier.size(22.dp)) }
        if (space != null) SpaceMark(space, 26.dp, Modifier.padding(start = 2.dp))
        Column(Modifier.weight(1f).padding(start = if (space != null) 12.dp else 4.dp)) {
            Text(
                state.tag?.let { "#" + it.slug } ?: space?.name ?: "Your tasks", color = Ink.Text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
            )
            if (state.tag != null && space != null) Text(space.name, color = space.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        if (state.tag == null) space?.people.orEmpty().take(3).let { people ->
            Row(Modifier.padding(end = 4.dp), horizontalArrangement = Arrangement.spacedBy((-6).dp)) { people.forEach { Face(it.name, 28.dp) } }
        }
        ProfileButton(state.initials, onMenu, description = "Menu", action = "Open the other pages")
    }
}

/** The spaces to go to, each in its shape and colour. */
@Composable
private fun Spaces(state: PoolUiState, tint: Color, onGo: (PoolPlace) -> Unit) = PlacesRow(tint) {
    items(spacesShown(state), key = { it.id.value }) { s ->
        Chip(s.name, { onGo(state.place.copy(space = s.id)) }, background = s.container, ink = s.ink, count = state.tag?.openIn(s.id)) { SpaceMark(s, 17.dp) }
    }
}

/** The tags to go to, each with how much is left to do, in the colour of its space when it has only one. */
@Composable
private fun Tags(state: PoolUiState, tint: Color, onGo: (PoolPlace) -> Unit) = PlacesRow(tint) {
    items(state.tags, key = { it.key }) { t ->
        val s = t.spaces.singleOrNull()?.let { id -> state.spaces.firstOrNull { it.id == id } }?.takeIf { state.spaces.size > 1 && state.space == null }
        val open = t.openIn(state.place.space)
        Chip("#" + t.slug, { onGo(state.place.copy(tag = t.key)) }, background = Ink.Chip, ink = s?.ink ?: Ink.Text, count = open, said = "#${t.slug}, $open to do")
    }
}

@Composable
private fun PlacesRow(tint: Color, content: LazyListScope.() -> Unit) =
    LazyRow(Modifier.fillMaxWidth().background(tint), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** The note of a tag, in one of its spaces: its first words, or the way to write one. */
@Composable
private fun NoteCard(n: PoolNote, state: PoolUiState, onClick: () -> Unit) {
    val note = n.note
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(RoundedCornerShape(18.dp)).background(if (note == null) Ink.Chip else n.space.container)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = if (note == null) 13.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ink = if (note == null) Ink.Muted else n.space.ink
        Icon(if (note == null) AppIcons.Edit else AppIcons.NoteDoc, null, tint = ink, modifier = Modifier.size(20.dp))
        val where = if (state.notes.size > 1) " in ${n.space.name}" else ""
        Column(Modifier.weight(1f)) {
            if (note == null) Text("Write a note for #${state.tag?.slug.orEmpty()}$where", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            else {
                Text(note.title + where, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note.preview.isNotBlank()) Text(note.preview, color = Ink.Text, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (n.others > 0) Text(if (n.others == 1) "and 1 more in Notes" else "and ${n.others} more in Notes", color = Ink.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** A stretch of time and how many tasks it has. [open] for the one that folds: whether its tasks are shown. */
@Composable
private fun SectionHead(s: PoolSection, open: Boolean?, onToggle: () -> Unit) {
    val today = LocalToday.current
    Row(
        Modifier.fillMaxWidth().background(Ink.Surface)
            .then(if (open != null) Modifier.clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = if (open) "Shown" else "Hidden" } else Modifier)
            .padding(start = 24.dp, end = 34.dp, top = 16.dp, bottom = 6.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(s.label(today), color = if (s.time == PoolTime.Overdue) Ink.Danger else Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
        s.date(today)?.let { Text(it, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.alignByBaseline()) }
        Text("${s.tasks.size}", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.alignByBaseline())
        if (open != null) Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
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

/** What there is already like the line being written: places to open, tasks, notes. */
@Composable
private fun Found(f: PoolFinding, state: PoolUiState, row: @Composable (Task, PoolSection?) -> Unit, onOpenNote: (NoteId) -> Unit, onGo: (PoolPlace) -> Unit) {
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
            PoolFinding.Kind.Nothing -> if (f.words.isEmpty() || f.tags.isNotEmpty() || f.spaces.isNotEmpty() || f.notes.isNotEmpty()) null else "Nothing like it yet"
        }
        if (said != null) item("said") { FoundHead(said) }
        items(f.tasks, key = { it.id.value }) { row(it, null) }
        if (f.notes.isNotEmpty()) {
            item("notes") { FoundHead("Notes") }
            items(f.notes, key = { "note " + it.id.value }) { n ->
                val space = state.spaces.firstOrNull { it.id == n.space }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenNote(n.id) }.heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.NoteDoc, null, tint = space?.main ?: Ink.Muted, modifier = Modifier.size(22.dp))
                    Text(marked(n.title, f.words), color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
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
