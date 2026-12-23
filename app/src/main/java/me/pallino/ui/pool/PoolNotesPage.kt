package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.pallino.data.NoteId
import me.pallino.data.Space
import me.pallino.logic.NoteFilters
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.slug
import me.pallino.ui.AppIcons
import me.pallino.ui.notes.markdownText
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.bg
import me.pallino.ui.theme.ink

/** The notes at the right of the tasks, of the space and project chosen in the [pool], and what its line looks for in them. */
@Composable
internal fun PoolNotesRoute(viewModel: PoolNotesViewModel, pool: PoolUiState, list: LazyListState, onUser: () -> Unit, onOpen: (NoteId) -> Unit, onAction: (PoolAction) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(pool.place, pool.tag) { viewModel.onAction(PoolNotesAction.Narrowed(pool.place.space, pool.tag?.projects?.mapTo(mutableSetOf()) { it.id })) }
    val reading = pool.reading?.takeIf { it.isNote }
    LaunchedEffect(reading) { viewModel.onAction(if (reading == null) PoolNotesAction.Left else PoolNotesAction.LookedFor(reading.finding.words, reading.projects)) }
    val scope = rememberCoroutineScope()
    if (!state.isLoading && !pool.isLoading) PoolNotesPage(state, pool, list, onUser, onOpen, onAction, viewModel::onAction) {
        scope.launch { viewModel.dayNote()?.let(onOpen) }
    }
}

@Composable
private fun PoolNotesPage(state: PoolNotesUiState, pool: PoolUiState, list: LazyListState, onUser: () -> Unit, onOpen: (NoteId) -> Unit, onAction: (PoolAction) -> Unit, onNotes: (PoolNotesAction) -> Unit, onDay: () -> Unit) {
    val row: @Composable (PoolNoteUi) -> Unit = { n -> pool.spaces.firstOrNull { it.id == n.space }?.let { PoolNoteRow(n, it, state.words, named = pool.tag == null || state.found != null) { onOpen(n.id) } } }
    state.found?.let { return FoundNotes(it, state, row) }
    // the note just written is the first one
    LaunchedEffect(pool.addedNote) { if (pool.addedNote != null) { list.animateScrollToItem(0); onAction(PoolAction.AddedShown) } }
    val tint = pool.space?.bg ?: Ink.Surface
    LazyColumn(Modifier.fillMaxSize().background(tint).statusBarsPadding().background(Ink.Surface), list, contentPadding = PaddingValues(bottom = 24.dp)) {
        item("top") { Top(PoolPages.NOTES, pool, whereOne(pool), notesSaid(state.count), Modifier.background(tint), onUser) }
        item("filters") { NoteChips(state, pool, Modifier.background(tint), onAction, onNotes, onDay) }
        if (state.count == 0 && state.filters.any) item("none") { NothingFiltered("No note is like that here.") { onNotes(PoolNotesAction.FiltersPut(NoteFilters())) } }
        else if (state.count == 0) item("none") { Quiet("What you write below is a note.") }
        state.sections.forEach { s ->
            stickyHeader(s.at.toString()) { SectionLine(s.at.label(state.today)) { NotesCount(s.notes.size) } }
            items(s.notes, key = { it.id.value }) { row(it) }
        }
    }
}

/** The note of today to write in, as a page of a diary; then what the notes can be narrowed to: what is to do, the diary, a project. */
@Composable
private fun NoteChips(state: PoolNotesUiState, pool: PoolUiState, modifier: Modifier, onAction: (PoolAction) -> Unit, onNotes: (PoolNotesAction) -> Unit, onDay: () -> Unit) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    ChipsRow(modifier, filtered = state.filters.any, onFilters = { filtering = true }) {
        item("today") {
            Chip("Today", onDay, background = Ink.Accent, ink = Ink.OnAccent, said = "Today’s note") { Icon(AppIcons.Edit, null, tint = Ink.OnAccent, modifier = Modifier.size(16.dp)) }
        }
        pool.tag?.let { t -> item("tag") { TagChip(t, pool, onAction, counted = false) } }
        items(state.kinds, key = { it.name }) { f ->
            val on = f == state.filter
            Chip(f.label, { onNotes(PoolNotesAction.Filtered(f)) }, background = if (on) Ink.Accent else Ink.Chip, ink = if (on) Ink.OnAccent else Ink.Text, chosen = on)
        }
        if (pool.tag == null) items(pool.tags.filter { t -> t.projects.any { it.id in state.projects } }, key = { "#" + it.key }) { t ->
            Chip("#" + t.slug, { onAction(PoolAction.Went(pool.place.copy(tag = t.key))) }, said = "Only #${t.slug}")
        }
    }
    if (filtering) NoteFilterSheet(state, onNotes) { filtering = false }
}

@Composable
private fun FoundNotes(found: List<PoolNoteUi>, state: PoolNotesUiState, row: @Composable (PoolNoteUi) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(state.words, state.kind) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().background(Ink.Surface).statusBarsPadding(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
        item("said") {
            FoundHead(
                when (state.kind) {
                    PoolFinding.Kind.Elsewhere -> "Not here, but elsewhere"
                    PoolFinding.Kind.Nothing -> "Nothing like it yet"
                    else -> notesSaid(found.size)
                },
            )
        }
        items(found, key = { it.id.value }) { row(it) }
    }
}

/** One note: the shape of its space where a task has its box, its first line with its project, and in small what follows. */
@Composable
private fun PoolNoteRow(n: PoolNoteUi, space: Space, words: List<String>, named: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onOpen).padding(start = 6.dp)) {
        Box(Modifier.size(48.dp).semantics { contentDescription = space.name }, contentAlignment = Alignment.Center) { SpaceMark(space, 15.dp) }
        Column(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 12.dp)) {
                TitleAndDetails(
                    Modifier.fillMaxWidth(),
                    title = {
                        val title = markdownText(n.title)
                        Text(
                            if (words.isEmpty()) title else marked(title.text, words), color = Ink.Text, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        n.todos?.let { (done, all) -> Text("$done/$all", color = Ink.Muted, fontSize = 13.sp, modifier = Modifier.semantics { contentDescription = "$done of $all to-dos done" }) }
                        if (named && n.names.isNotEmpty()) Text(n.names.joinToString(" ") { "#$it" }, color = space.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (n.text.isNotBlank()) {
                    val text = markdownText(n.text)
                    Text(
                        if (words.isEmpty()) text else marked(text.text, words), color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}
