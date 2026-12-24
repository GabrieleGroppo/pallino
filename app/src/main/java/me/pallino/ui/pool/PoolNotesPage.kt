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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
internal fun PoolNotesRoute(viewModel: PoolNotesViewModel, state: PoolNotesUiState, pool: PoolUiState, list: LazyStaggeredGridState, onUser: () -> Unit, onOpen: (NoteId) -> Unit, onTasks: () -> Unit, onAction: (PoolAction) -> Unit) {
    if (!state.isLoading && !pool.isLoading) PoolNotesPage(state, pool, list, onUser, onOpen, onTasks, onAction, viewModel::onAction)
}

@Composable
private fun PoolNotesPage(state: PoolNotesUiState, pool: PoolUiState, list: LazyStaggeredGridState, onUser: () -> Unit, onOpen: (NoteId) -> Unit, onTasks: () -> Unit, onAction: (PoolAction) -> Unit, onNotes: (PoolNotesAction) -> Unit) {
    fun spaceOf(n: PoolNoteUi) = pool.spaces.firstOrNull { it.id == n.space }
    state.found?.let {
        return FoundNotes(it, state, pool.reading?.finding?.takeIf { f -> f.kind != PoolFinding.Kind.Near }?.tasks.orEmpty().size, onTasks) { n -> spaceOf(n)?.let { s -> PoolNoteRow(n, s, state.words) { onOpen(n.id) } } }
    }
    val tint = pool.space?.bg ?: Ink.Surface
    LazyVerticalStaggeredGrid(
        // two on a phone, more where there is room; larger letters want wider cards
        StaggeredGridCells.Adaptive(CARD_WIDTH * LocalDensity.current.fontScale.coerceAtLeast(1f)), Modifier.fillMaxSize().background(tint).statusBarsPadding().background(Ink.Surface), list,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = 72.dp), verticalItemSpacing = GAP, horizontalArrangement = Arrangement.spacedBy(GAP),
    ) {
        item("top", span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.edgeToEdge(SIDE).background(tint)) {
                Top(PoolPages.NOTES, pool, pool.space?.name ?: "Notes", notesSaid(state.count), Modifier, onUser)
                NoteChips(state, pool, Modifier, onAction, onNotes)
            }
        }
        if (state.count == 0) item("none", span = StaggeredGridItemSpan.FullLine) {
            if (state.filters.any) NothingFiltered("No note is like that here.") { onNotes(PoolNotesAction.FiltersPut(NoteFilters())) }
            else Quiet("Nothing here yet. + starts a note.")
        }
        items(state.notes, key = { it.id.value }) { n -> spaceOf(n)?.let { PoolNoteCard(n, it, state.today) { onOpen(n.id) } } }
    }
}

private val SIDE = 12.dp
private val GAP = 10.dp
/** The narrowest a card is. */
private val CARD_WIDTH = 140.dp

/** As wide as the page in a list with [side] at its two sides. */
private fun Modifier.edgeToEdge(side: Dp) = layout { measurable, constraints ->
    val out = side.roundToPx()
    val all = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * out, maxWidth = constraints.maxWidth + 2 * out))
    layout(constraints.maxWidth, all.height) { all.place(-out, 0) }
}

/** What the notes can be narrowed to: a project, and the filters at the end. */
@Composable
private fun NoteChips(state: PoolNotesUiState, pool: PoolUiState, modifier: Modifier, onAction: (PoolAction) -> Unit, onNotes: (PoolNotesAction) -> Unit) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    ChipsRow(modifier, filtered = state.filters.any, onFilters = { filtering = true }) {
        pool.tag?.let { t -> item("tag") { TagChip(t, pool, onAction, counted = false) } }
        if (pool.tag == null) items(pool.tags.filter { t -> t.projects.any { it.id in state.projects } }, key = { "#" + it.key }) { t ->
            Chip("#" + t.slug, { onAction(PoolAction.Went(pool.place.copy(tag = t.key))) }, ink = pool.spaceOf(t)?.ink ?: Ink.Text, said = "Only #${t.slug}")
        }
    }
    if (filtering) NoteFilterSheet(state, onNotes) { filtering = false }
}

@Composable
private fun FoundNotes(found: List<PoolNoteUi>, state: PoolNotesUiState, tasks: Int, onTasks: () -> Unit, row: @Composable (PoolNoteUi) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(state.words, state.kind) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().background(Ink.Surface).statusBarsPadding(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 72.dp)) {
        if (tasks > 0) item("tasks") { PlaceRow({ Icon(AppIcons.TaskCircle, null, tint = Ink.Muted, modifier = Modifier.size(24.dp)) }, "Look at " + tasksSaid(tasks), null, onClick = onTasks) }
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

/** One note looked for: the shape of its space where a task has its box, its first line with its project, and in small what follows. */
@Composable
private fun PoolNoteRow(n: PoolNoteUi, space: Space, words: List<String>, onOpen: () -> Unit) {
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
                        if (n.names.isNotEmpty()) Text(n.names.joinToString(" ") { "#$it" }, color = space.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
