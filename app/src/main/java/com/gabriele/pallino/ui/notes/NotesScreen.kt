package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.ui.menu.AddButton
import com.gabriele.pallino.ui.menu.MenuActions
import com.gabriele.pallino.ui.menu.MenuBar
import com.gabriele.pallino.ui.menu.BarPlace
import com.gabriele.pallino.ui.menu.NavBarHeight
import com.gabriele.pallino.ui.menu.TopOnNewChoice
import com.gabriele.pallino.ui.spaces.SpaceRail
import com.gabriele.pallino.ui.spaces.allSpacesBackground
import com.gabriele.pallino.logic.NoteKind

import com.gabriele.pallino.ui.common.CollapsingHeaderState
import com.gabriele.pallino.ui.common.rememberCollapsingHeaderState
import com.gabriele.pallino.ui.common.collapsible
import com.gabriele.pallino.ui.common.OverviewTitle
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NotesLayout
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.gabriele.pallino.ui.*
import com.gabriele.pallino.ui.theme.*
import androidx.activity.compose.BackHandler

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.gabriele.pallino.data.notes.NoteCursor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import com.gabriele.pallino.logic.notes.FormatCommand
import com.gabriele.pallino.logic.notes.formatState
import com.gabriele.pallino.logic.notes.formatText
import com.gabriele.pallino.logic.notes.insertPhotoText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.ui.common.EntryScope
import com.gabriele.pallino.ui.common.HoldPageGestures
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TRASH_DAYS
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.filterTags
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.Proposed
import com.gabriele.pallino.logic.mergeNotes
import com.gabriele.pallino.logic.similarNotes
import com.gabriele.pallino.logic.autoTitle
import java.time.LocalDate
import java.time.ZoneId
import com.gabriele.pallino.logic.createdLabel
import com.gabriele.pallino.logic.notes.titleFollowingText
import com.gabriele.pallino.logic.clearDone
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.ui.bookmarks.BookmarkWebPreview
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.noteFileName
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.noteMarkdown
import com.gabriele.pallino.logic.notePallino
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalContext
import android.provider.OpenableColumns
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.gabriele.pallino.logic.notes.noteHtml
import com.gabriele.pallino.logic.notes.diagramSources
import com.gabriele.pallino.data.diagrams.DiagramLook
import com.gabriele.pallino.data.diagrams.DiagramResult

/**
 * Notes, the archive or the templates ([NotesViewModel]); the lifecycle boundary. [scroll] is where the list is: kept
 * by the caller, it is where it was when the list comes back from a note.
 */
@Composable
fun NotesRoute(
    viewModel: NotesViewModel,
    onNav: (NavTab) -> Unit,
    onOpenNote: (NoteId) -> Unit,
    onOpenArchive: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onCreateTemplate: (SpaceId) -> Unit = {},
    scroll: NotesScroll = rememberNotesScroll(),
    /** Notes' own; none in the archive and the templates, which have chips for the space and the project. */
    menu: MenuActions? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val readScope = rememberCoroutineScope()
    // a file of notes picked with the system's picker (any type: the contents say what it is), read off the main thread
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readScope.launch {
            val file = withContext(Dispatchers.IO) { runCatching {
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment.orEmpty()
                name to (context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0))
            }.getOrNull() }
            if (file == null) viewModel.importFailed() else viewModel.importFile(file.first, file.second)
        }
    }
    // a photo from the system's picker (no permission needed): its text becomes a new note, opened
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) readScope.launch { viewModel.noteFromPhoto(uri.toString())?.let(onOpenNote) }
    }
    NotesScreen(
        state, viewModel::onAction, onNav, onOpenNote, onOpenArchive, onBack, onOpenTemplates, onCreateTemplate, scroll,
        onImport = { pick.launch(arrayOf("*/*")) }, menu = menu,
        onNoteFromPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

/**
 * Where a list of notes is: its [cards] in two columns or its [rows], and how far its title has gone up. Cards and rows
 * have a grid state each: Compose's, kept from two columns to one, could crash on the lanes it remembered.
 */
class NotesScroll(val cards: LazyStaggeredGridState, val rows: LazyStaggeredGridState, val header: CollapsingHeaderState) {
    fun grid(layout: NotesLayout): LazyStaggeredGridState = if (layout == NotesLayout.List) rows else cards
}

/** A [NotesScroll] kept while what holds it stays, and when the activity is recreated. */
@Composable
fun rememberNotesScroll(): NotesScroll {
    val cards = rememberLazyStaggeredGridState()
    val rows = rememberLazyStaggeredGridState()
    val header = rememberCollapsingHeaderState()
    return remember(cards, rows, header) { NotesScroll(cards, rows, header) }
}

/**
 * The notes and lists of a space, or of all of them, pinned first; in the archive, the archived ones instead (opened
 * from its button here, left with [onBack]); or the templates.
 */
@Composable
fun NotesScreen(
    state: NotesUiState,
    onAction: (NotesAction) -> Unit,
    onNav: (NavTab) -> Unit,
    onOpenNote: (NoteId) -> Unit,
    onOpenArchive: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onCreateTemplate: (SpaceId) -> Unit = {},
    scroll: NotesScroll = rememberNotesScroll(),
    /** Opens the picker of a file of notes to import here. */
    onImport: () -> Unit = {},
    /** Notes only: ☰, Search, Filters and ⋯ at the top, kinds for chips, the filters kept, Add as a + over the notes. */
    menu: MenuActions? = null,
    /** Opens the photo picker: the text of the photo becomes a new note here. */
    onNoteFromPhoto: () -> Unit = {},
) {
    val archive = state.mode == NotesMode.Archive
    val templates = state.mode == NotesMode.Templates
    val sp = state.space
    val scope = sp?.id // null: all spaces
    val h = sp?.header ?: NeutralHeader
    val main by animateColorAsState(h.bg, tween(300), label = "scope")
    val spaceProjects = state.projects
    val tagsHere = state.tags
    val filters = state.filters
    var sheet by remember { mutableStateOf(false) }
    // the sheet was opened to make a filter to keep
    var creating by remember { mutableStateOf(false) }
    val projectFilter = state.projectFilter
    val activeTag = state.activeTag
    fun pickProject(id: String?) = onAction(NotesAction.ProjectPicked(id))
    fun pickTag(tag: String?) = onAction(NotesAction.TagPicked(tag))
    fun pickScope(id: SpaceId?) = onAction(NotesAction.ScopePicked(id))
    val pinned = state.pinned
    val others = state.others
    val count = state.count
    // a long press starts selecting; then a tap selects too, and the bar takes the navigation's place
    val selecting = state.selected.isNotEmpty()
    val openCard: (NoteId) -> Unit = { if (selecting) onAction(NotesAction.SelectionToggled(it)) else onOpenNote(it) }
    val selectCard: ((NoteId) -> Unit)? = if (templates) null else { id -> onAction(NotesAction.SelectionToggled(id)) }
    val spacesById = remember(state.spaces) { state.spaces.associateBy { it.id } }

    // in Notes the title is the project chosen in the menu, if any
    val projectName = if (menu == null) null else projectFilter?.let { p ->
        if (p == NO_PROJECT) "Inbox" else spaceProjects.firstOrNull { it.id.value == p }?.name
    }
    val title = if (templates) "Templates" else if (archive) "Archive" else projectName ?: sp?.name ?: "All notes"
    // a little lighter than the other buttons on a header, as the Filters one in Tasks
    val fill = if (Appearance.lowColour) h.fill else Color.White.copy(alpha = 0.2f)
    // in Notes the project is the menu's choice and the kind the chips', not filters
    val filtersOn = (if (menu != null) filters.copy(project = null, kind = NoteKind.Any) else filters).any
    val filtersButton: @Composable () -> Unit = {
        Box {
            RoundIconButton(AppIcons.Filter, if (filtersOn) "Filters (active)" else "Filters", { creating = false; sheet = true },
                iconSize = 24.dp, background = fill, tint = h.fg)
            if (filtersOn) Box(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 8.dp)
                .size(10.dp).background(h.accent, CircleShape).border(2.dp, h.bg, CircleShape))
        }
    }
    // a note from a photo, import, the templates and the archive: one menu, so the header keeps only Filters beside the title
    val moreButton: @Composable () -> Unit = {
        Box {
            var more by remember { mutableStateOf(false) }
            RoundIconButton(AppIcons.More, "More: import, templates, archive", { more = true }, iconSize = 22.dp, background = fill, tint = h.fg)
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                DropdownMenuItem(
                    text = { Text("Note from a photo", color = Ink.Text) },
                    leadingIcon = { Icon(AppIcons.PhotoText, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                    onClick = { more = false; onNoteFromPhoto() },
                )
                DropdownMenuItem(
                    text = { Text("Import notes", color = Ink.Text) },
                    leadingIcon = { Icon(AppIcons.Import, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                    onClick = { more = false; onImport() },
                )
                // one note per row, or cards in two columns: for the archive and the templates too
                val asList = state.layout == NotesLayout.List
                DropdownMenuItem(
                    text = { Text(if (asList) "Show as grid" else "Show as list", color = Ink.Text) },
                    leadingIcon = { Icon(if (asList) AppIcons.Grid else AppIcons.Bullets, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                    onClick = { more = false; onAction(NotesAction.LayoutChanged(if (asList) NotesLayout.Grid else NotesLayout.List)) },
                )
                DropdownMenuItem(
                    text = { Text("Templates", color = Ink.Text) },
                    leadingIcon = { Icon(AppIcons.Template, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                    onClick = { more = false; onOpenTemplates() },
                )
                val archived = state.archivedCount
                DropdownMenuItem(
                    text = { Text("Archive", color = Ink.Text) },
                    leadingIcon = { Icon(AppIcons.Archive, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                    // how many notes wait there, as the button showed before
                    trailingIcon = if (archived == 0) null else { { Text("$archived", color = Ink.Muted, fontSize = 14.sp) } },
                    onClick = { more = false; onOpenArchive() },
                )
            }
        }
    }

    // scrolling the notes takes the title up; the chips stay
    val collapsing = scroll.header
    val grid = scroll.grid(state.layout)
    if (menu != null) TopOnNewChoice(scope to projectFilter) { grid.scrollToItem(0) }
    // from cards to rows and back, the notes in sight stay in sight
    var shownLayout by remember { mutableStateOf(state.layout) }
    LaunchedEffect(state.layout) {
        if (state.layout != shownLayout) {
            grid.scrollToItem(scroll.grid(shownLayout).firstVisibleItemIndex)
            shownLayout = state.layout
        }
    }
    // all the spaces: their colours behind the header, in high colour
    val spectrum = if (sp == null) allSpacesBackground(state.spaces) else null
    Box(Modifier.fillMaxSize().then(if (spectrum != null) Modifier.background(spectrum) else Modifier.background(main))) {
    Column(Modifier.fillMaxSize().nestedScroll(collapsing.connection)) {
        Column(Modifier.statusBarsPadding()) {
            val summary = "$count " + (if (templates) { if (count == 1) "template" else "templates" } else if (count == 1) "note" else "notes") +
                (if (archive) " archived" else "") +
                (activeTag?.let { if (it.isEmpty()) " without tags" else " tagged #$it" } ?: "") +
                (if (menu == null) "" else if (sp == null) " · all spaces" else if (projectName != null) " · " + sp.name else "")
            val place = BarPlace(
                sp, state.spaces, "$count " + (if (count == 1) "note" else "notes") + (activeTag?.let { if (it.isEmpty()) " without tags" else " tagged #$it" } ?: ""),
                projectName, inbox = projectFilter == NO_PROJECT,
            )
            if (menu != null) MenuBar(h, title, collapsing.collapsed, menu.onMenu, menu.onSearch, place = place) {
                if (!selecting) {
                    filtersButton()
                    moreButton()
                }
            }
            // small, the title is in the bar (the archive and the templates, without one, keep it here, smaller)
            if (menu == null || !Appearance.compact) Row(
                Modifier.collapsible(collapsing).padding(start = 24.dp, end = 20.dp, top = if (menu != null) HeaderSizes.titleTop else 16.dp),
                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewTitle(title, h, summary, Modifier.weight(1f))
                if (archive && !selecting) filtersButton()
                if (templates) {
                    RoundIconButton(AppIcons.Plus, "New template", { state.newTemplateSpace?.let(onCreateTemplate) }, iconSize = 22.dp, background = fill, tint = h.fg)
                    RoundIconButton(AppIcons.Close, "Close templates", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                } else if (archive && !selecting) {
                    RoundIconButton(AppIcons.Close, "Close the archive", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                }
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = HeaderSizes.chipsTop, bottom = if (menu == null && tagsHere.isEmpty() && spaceProjects.isEmpty()) HeaderSizes.chipsBottom else HeaderSizes.rowGap),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (menu != null) {
                    // the menu picks the space and the project; here, what kind of note, with Add's icons
                    listOf(
                        Triple("All", NoteKind.Any, null), Triple("Notes", NoteKind.Text, AppIcons.NoteDoc),
                        Triple("Lists", NoteKind.Lists, AppIcons.Bullets), Triple("Bookmarks", NoteKind.Bookmarks, AppIcons.Bookmark),
                    ).forEach { (name, kind, icon) ->
                        ScopeChip(name, filters.kind == kind, null, h.strong, h.onStrong, h, height = HeaderSizes.chip, icon = icon) {
                            onAction(NotesAction.FiltersChanged(filters.copy(kind = kind)))
                        }
                    }
                } else {
                    ScopeChip("All", scope == null, null, NeutralHeader.strong, NeutralHeader.onStrong, h) { pickScope(null) }
                    state.spaces.forEach { s ->
                        SpaceScopeChip(s, scope == s.id, h) { pickScope(s.id) }
                    }
                }
            }
            if (menu == null && spaceProjects.isNotEmpty() && sp != null) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = if (tagsHere.isEmpty()) HeaderSizes.chipsBottom else HeaderSizes.rowGap),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScopeChip("All projects", projectFilter == null, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(null) }
                    if (!templates) ScopeChip("No project", projectFilter == NO_PROJECT, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(NO_PROJECT) }
                    spaceProjects.forEach { p ->
                        ScopeChip(p.name, projectFilter == p.id.value, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(p.id.value) }
                    }
                }
            }
            if (menu != null) {
                // in the place of the tags, the filters kept: one is made from the sheet
                SavedFiltersRow(state.savedFilters, state.appliedFilter, state.filterNames, h, onAction) {
                    creating = true
                    sheet = true
                }
            } else if (tagsHere.isNotEmpty()) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = HeaderSizes.chipsBottom - 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tagsHere.forEach { t ->
                        val on = activeTag == t
                        Pill(
                            onClick = { pickTag(if (on) null else t) },
                            background = if (on) h.strong else h.fill,
                            height = HeaderSizes.smallChip,
                            startPad = 12.dp,
                            endPad = 12.dp,
                            modifier = Modifier.semantics { contentDescription = if (on) "#$t, selected" else "Filter by #$t" },
                        ) {
                            Text("#$t", color = if (on) h.onStrong else h.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // only the cards in sight are made: a space with hundreds of notes opens as one with a few
        // as cards in two columns, or one note per row (⋯ → Show as list)
        val rows = state.layout == NotesLayout.List
        ProvideFormulaMeasurer { LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (rows) 1 else 2),
            state = grid,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface),
            // in Notes, room for the + under the last card
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = if (menu != null) 96.dp else 16.dp),
            verticalItemSpacing = if (rows) 8.dp else 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!state.isLoading && count == 0) item(key = "empty", contentType = "text", span = StaggeredGridItemSpan.FullLine) {
                Text(
                    when {
                        templates -> "No templates yet. Tap + to write a reusable Markdown note, or save a note as a template from its menu."
                        filters.any -> "Nothing here. Try changing the filters."
                        !archive -> "No notes here yet. Write one from Add."
                        state.archivedCount == 0 ->
                            "Nothing archived. A note or a list you archive waits here, out of the way."
                        else -> "Nothing archived here."
                    },
                    color = Ink.Muted, fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                )
            }
            fun cards(list: List<NoteCardUi>) = items(list, key = { it.id.value }, contentType = { if (rows) "row" else "card" }) { n ->
                spacesById[n.space]?.let { space ->
                    val selected = if (!selecting) null else n.id in state.selected
                    val press = selectCard?.let { press -> { press(n.id) } }
                    // in a space its name goes without saying, and so does the project chosen
                    val project = if (projectFilter == null) n.project?.let(state.projectNames::get) else null
                    if (rows) NoteRow(n, space, selected, press, showSpace = sp == null, project = project) { openCard(n.id) }
                    else NoteCard(n, space, selected, press, showSpace = sp == null, project = project) { openCard(n.id) }
                }
            }
            if (pinned.isNotEmpty()) {
                item(key = "pinned", contentType = "title", span = StaggeredGridItemSpan.FullLine) {
                    Text("Pinned", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 2.dp))
                }
                cards(pinned)
            }
            if (others.isNotEmpty()) {
                if (pinned.isNotEmpty()) item(key = "others", contentType = "title", span = StaggeredGridItemSpan.FullLine) {
                    Text("Others", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 2.dp))
                }
                cards(others)
            }
        } }

        if (selecting) SelectionBar(state.selected.size, archive, onAction) else BottomNav(
            preferences = state.navigation,
            selected = NavTab.Notes,
            activeBg = sp?.container ?: Ink.NeutralContainer,
            activeFg = sp?.ink ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (menu != null) {
        if (!selecting) AddButton(
            sp?.main ?: Ink.Accent, if (sp != null) Color.White else Ink.OnAccent, menu.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 16.dp),
        )
    }
    if (state.spaceDots && !selecting) SpaceRail(state.spaces, scope, { onAction(NotesAction.ScopePicked(it)) }, Modifier.align(Alignment.CenterEnd))
    if (sheet && !templates) NoteFiltersSheet(
        filters = filters, projects = spaceProjects, tags = tagsHere, space = sp,
        count = count, onChange = { onAction(NotesAction.FiltersChanged(it)) }, onDismiss = { sheet = false },
        saving = if (menu == null) null else FilterSaving(
            first = creating, names = state.filterNames, already = state.appliedFilter != null,
            onSave = { onAction(NotesAction.FilterSaved(it)) },
        ),
    )
    }
}

/** What can be done to the selected notes, as tall as the navigation so the notes don't move; Back ends the selection. */
@Composable
private fun SelectionBar(count: Int, inArchive: Boolean, onAction: (NotesAction) -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler { onAction(NotesAction.SelectionCleared) }
    Row(
        Modifier.fillMaxWidth().background(Ink.Surface).navigationBarsPadding().height(80.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val fill = Ink.NeutralContainer
        RoundIconButton(AppIcons.Close, "Clear selection", { onAction(NotesAction.SelectionCleared) }, iconSize = 22.dp, background = fill, tint = Ink.Text)
        Text("$count selected", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
        RoundIconButton(
            AppIcons.Archive, if (inArchive) "Unarchive" else "Archive", { onAction(NotesAction.ArchiveSelected) },
            iconSize = 22.dp, background = fill, tint = Ink.Text,
        )
        RoundIconButton(AppIcons.Trash, "Delete", { confirmDelete = true }, iconSize = 22.dp, background = fill, tint = Ink.Danger)
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${noteCount(count)}?") },
            text = { Text("Kept in Trash for $TRASH_DAYS days. Any tasks stay, without the link.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onAction(NotesAction.DeleteSelected)
                }) { Text("Delete", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/**
 * One note on its space colour: read with tappable to-dos, or edit the Markdown. Its #tags are written in the text and
 * stay there. To-dos are just text; tasks can be attached to the note ("Extract tasks" makes them from the text), and
 * "Tasks from this note" opens Tasks filtered on it.
 */
/**
 * A note's page, with its own [NoteViewModel] while it is open ([EntryScope]). Making a template and merging lead
 * to another note, so they are done here, where the navigation is.
 */
@Composable
fun NoteRoute(
    factory: ViewModelProvider.Factory,
    noteId: NoteId,
    toaster: Toaster,
    onBack: () -> Unit,
    onOpenTasksForNote: (NoteId) -> Unit = {},
    onOpenNote: (NoteId) -> Unit = {},
    initialEditing: Boolean = false,
    onUseTemplate: (NoteId) -> Unit = {},
    /** The note's history on Pallino Cloud, when the server keeps it. */
    history: ViewModelProvider.Factory? = null,
) = EntryScope("note:${noteId.value}") {
    val viewModel: NoteViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showingHistory by remember { mutableStateOf(false) }
    if (showingHistory && history != null) NoteHistoryRoute(history, "history:${noteId.value}") { showingHistory = false }
    val scope = rememberCoroutineScope()
    DisposableEffect(viewModel) { onDispose { viewModel.dismissExtraction() } }
    // out of sight, the app can be closed by Android: what is written is saved now, not after the pause
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAction(NoteAction.SaveNow) }
    NoteDetailScreen(
        state, viewModel::onAction, toaster, onBack, onOpenTasksForNote, onOpenNote, initialEditing, onUseTemplate,
        onSaveAsTemplate = {
            scope.launch { viewModel.saveAsTemplate()?.let { template -> toaster.show("Template saved", "Open") { onOpenNote(template.id) } } }
        },
        pallinoFile = viewModel::pallino,
        addPicture = viewModel::addPicture,
        readPhoto = viewModel::readPhoto,
        noteZip = viewModel::noteZip,
        onHistory = history?.let { { showingHistory = true } },
        onMerge = { other, keepCurrent ->
            scope.launch {
                val kept = viewModel.merge(other, keepCurrent)
                // keeping the other note: this one is gone, go to the one that stays
                if (!keepCurrent && kept != null) onOpenNote(kept.id)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDetailScreen(
    state: NoteUiState,
    onAction: (NoteAction) -> Unit,
    toaster: Toaster,
    onBack: () -> Unit,
    onOpenTasksForNote: (NoteId) -> Unit = {},
    onOpenNote: (NoteId) -> Unit = {},
    initialEditing: Boolean = false,
    onUseTemplate: (NoteId) -> Unit = {},
    onSaveAsTemplate: () -> Unit = {},
    onMerge: (other: Note, keepCurrent: Boolean) -> Unit = { _, _ -> },
    /** The note as a .pallino file, with the titles of its tasks: made when it is saved. */
    pallinoFile: suspend () -> String? = { null },
    /** Keeps a picked picture and gives the line that shows it ("![](img/…)"), or null. */
    addPicture: suspend (String) -> String? = { null },
    /** The text of a picked photo, to write at the cursor, or null (the user has been told why). */
    readPhoto: suspend (String) -> String? = { null },
    /** The note and its pictures in one zip, or null when it shows none. */
    noteZip: suspend (NoteFormat) -> ByteArray? = { null },
    /** The earlier texts Pallino Cloud keeps of the note; null where there are none to ask for. */
    onHistory: (() -> Unit)? = null,
) {
    if (state.isLoading) return
    val note = state.note
    val c = state.space
    if (note == null || c == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val noteId = note.id
    val exporter = rememberExporter(toaster)
    val printer = rememberNotePrinter()
    val diagrams = LocalDiagrams.current
    val scope = rememberCoroutineScope()
    // saved, as the page outlasts the screen when the phone turns: writing goes on after it
    var editing by rememberSaveable(noteId) { mutableStateOf(initialEditing) }
    var moreMenu by remember(noteId) { mutableStateOf(false) }
    var projectMenu by remember(noteId) { mutableStateOf(false) }
    var aiMenu by remember(noteId) { mutableStateOf(false) }
    // the sheet of the similar notes, to pick the one to merge with
    var pickingMerge by remember(noteId) { mutableStateOf(false) }
    val linkedCount = state.linkedTasks
    // the note to merge with, while the merge sheet is open
    var merging by remember(noteId) { mutableStateOf<Note?>(null) }
    var confirmDelete by remember(noteId) { mutableStateOf(false) }
    var titleFocused by remember(noteId) { mutableStateOf(false) }
    var bodyFocused by remember(noteId) { mutableStateOf(false) }
    // a title taken from the text is shown empty, with that title in transparency: it keeps following the text
    var title by remember(noteId) { mutableStateOf(TextFieldValue(state.shownTitle)) }
    var body by remember(noteId) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }
    val bodyFocus = remember(noteId) { FocusRequester() }
    // the top of Preview floating at the bottom while a list is written, in the window: its items keep clear of it (a
    // text's bar is under the room it is written in)
    var floatingTop by remember(noteId) { mutableFloatStateOf(Float.POSITIVE_INFINITY) }
    // Edit puts the cursor back where it was left: the text takes the focus there, and scrolls to it
    var restoring by remember(noteId) { mutableStateOf(false) }
    // where the cursor was while writing this time; Preview starts from its line
    var writtenAt by remember(noteId) { mutableStateOf<NoteCursor?>(null) }
    var previewFrom by remember(noteId) { mutableStateOf<Int?>(null) }
    // a list being edited: its items, one per row
    var listDraft by remember(noteId) { mutableStateOf<ListDraft?>(null) }
    val isList = note.type == NoteType.List
    val isBookmark = note.type == NoteType.Bookmark
    val bookmark = remember(note.type, note.body) { if (isBookmark) BookmarkMarkdown.read(note.body) else null }
    // tags kept apart from the text by older versions are shown, and edited, in it
    val shown = state.shown ?: note

    fun save(t: String = title.text, b: String = body.text) {
        // a title left empty is taken from the text (or a list's items), as on Add
        onAction(NoteAction.Edited(t, b))
    }
    // what the text was while it is written, for Undo and Redo on the bar over the keyboard
    val history = remember(noteId) { EditHistory() }

    /** The text as it is now, by typing or as a step of its own ([step]: a command, a picture), and saved. */
    fun write(next: TextFieldValue, step: Boolean = false) {
        history.changed(body, next, step)
        body = next
        save(b = next.text)
    }

    /** What the bar asks for, where the cursor is in the text, which has the focus then. */
    fun format(command: FormatCommand) {
        val done = formatText(body.text, body.selection.min, body.selection.max, command)
        write(TextFieldValue(done.text, TextRange(done.start, done.end)), step = true)
        runCatching { bodyFocus.requestFocus() }
    }
    // a picture from the system's picker (no permission needed), on its own line where the cursor is
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val line = addPicture(uri.toString())
            // on a line of its own, as the web's bar puts it
            if (line == null) toaster.show("Couldn’t read that picture") else format(FormatCommand.Insert(line))
        }
    }

    // the text of a photo from the system's picker, on lines of its own where the cursor is; the photo isn't kept
    var readingPhoto by remember(noteId) { mutableStateOf(false) }
    val pickPhotoText = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !readingPhoto) scope.launch {
            readingPhoto = true
            val read = try { readPhoto(uri.toString()) } finally { readingPhoto = false }
            if (read != null) {
                val e = insertPhotoText(body.text, body.selection.min, body.selection.max, read)
                write(TextFieldValue(e.text, TextRange(e.cursor)), step = true)
            }
        }
    }

    /** The list's text, after a change in its editor. */
    fun setBody(b: String) {
        body = TextFieldValue(b, TextRange(b.length))
        save(b = b)
    }

    fun startEditing() {
        val kept = state.cursor
        val b = shown.body
        title = state.shownTitle.let { TextFieldValue(it, TextRange(it.length)) }
        // where the cursor was left, else at the end as before
        val at = kept?.takeIf { it.item == null }?.offset?.coerceIn(0, b.length)
        body = TextFieldValue(b, TextRange(at ?: b.length))
        listDraft = if (isList) ListDraft(b).also { d -> kept?.item?.let { d.placeCursor(it, kept.offset) } } else null
        restoring = !isList && at != null
        writtenAt = null
        history.clear()
        editing = true
    }

    LaunchedEffect(noteId) { if (editing) startEditing() }

    fun finishEditing() {
        writtenAt?.let { previewFrom = cursorLine(body.text, it) }
        editing = false
        listDraft = null
        onAction(NoteAction.FinishedEditing)
    }

    // where the cursor is while writing, kept to go on from there next time
    LaunchedEffect(noteId) {
        snapshotFlow {
            val d = listDraft
            when {
                !editing -> null
                d != null -> d.cursor()?.let { (item, at) -> NoteCursor(at, item) }
                bodyFocused -> NoteCursor(body.selection.end)
                else -> null
            }
        }.filterNotNull().distinctUntilChanged().collect {
            writtenAt = it
            onAction(NoteAction.CursorMoved(it))
        }
    }

    // leaving the page while editing settles the note too
    val stillEditing by rememberUpdatedState(editing)
    DisposableEffect(noteId) { onDispose { if (stillEditing) onAction(NoteAction.FinishedEditing) } }

    // the note on the neutral grey; in extra high colour all of it, its top row too, on a soft gradient of its space's
    // tint. In high colour its top row (Back, the space, Pin…) is on a band of the space's colour under the status bar,
    // as the header of the other pages is, and the note starts below it with rounded corners, as their lists do
    val h = c.noteHeader
    val bar = c.noteBarHeader
    val band = Appearance.colour == ColourMode.High
    // the title in the space's ink under that band; else in the note's text colour
    val titleInk = if (band) h.title else h.fg
    val small = Appearance.compact
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().then(if (band) Modifier.background(bar.bg) else Modifier.background(c.noteBackground))) {
            Row(
                Modifier
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = if (small) 10.dp else 16.dp, bottom = if (!band) 0.dp else if (small) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RoundIconButton(AppIcons.Back, "Back", onBack, background = bar.fill, tint = bar.fg)
                Pill(onClick = null, background = bar.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Box(Modifier.size(8.dp).background(bar.accent, RoundedCornerShape(4.dp)))
                    Text(c.name + if (note.isTemplate) " · Template" else if (note.archived) " · Archived" else "", color = bar.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                // an archived note isn't pinned while it is in the archive (its pin waits for it)
                if (!note.archived && !note.isTemplate) {
                    RoundIconButton(
                        AppIcons.Pin,
                        if (note.pinned) "Unpin" else "Pin",
                        { onAction(NoteAction.TogglePin) },
                        background = if (note.pinned) bar.strong else bar.fill,
                        tint = if (note.pinned) bar.onStrong else bar.fg,
                    )
                }
                val what = if (note.isTemplate) "Template" else if (isBookmark) "Bookmark" else if (isList) "List" else "Note"
                if (!note.isTemplate) RoundIconButton(
                    AppIcons.Archive,
                    if (note.archived) "Unarchive" else "Archive",
                    {
                        if (editing) finishEditing()
                        onAction(NoteAction.Archive(!note.archived))
                        // out of the way: back to where it was opened from, with Undo
                        if (!note.archived) onBack()
                    },
                    background = if (note.archived) bar.strong else bar.fill,
                    tint = if (note.archived) bar.onStrong else bar.fg,
                )
                Box {
                    RoundIconButton(AppIcons.More, "More: export, delete", {
                        if (editing) finishEditing()
                        moreMenu = true
                    }, background = bar.fill, tint = bar.fg)
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                        val current = { state.note }
                        // Markdown for other apps (clean), .pallino to keep everything (title, project, tags, tasks)
                        DropdownMenuItem(
                            text = { Text("Share as Markdown", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Export, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let { exporter.share(it.title, noteMarkdown(it)) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Save as Markdown (.md)", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.NoteDoc, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let {
                                    val name = noteFileName(it, NoteFormat.Markdown)
                                    // with pictures, a zip of the note and its img/ folder
                                    scope.launch {
                                        noteZip(NoteFormat.Markdown)?.let { zip -> exporter.saveZip(name.substringBeforeLast('.') + ".zip", zip) }
                                            ?: exporter.saveMarkdown(name, noteMarkdown(it))
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Print or save as PDF", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.NoteDoc, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let { n ->
                                    // the page is made off the main thread: a long note takes a while to read; its diagrams
                                    // are drawn first, black on white, as the page runs no script
                                    scope.launch {
                                        val drawn = diagrams?.let { r ->
                                            withContext(Dispatchers.Default) { diagramSources(n.body) }
                                                .mapNotNull { source -> (r.draw(source, DiagramLook.Print) as? DiagramResult.Drawn)?.let { source to it } }
                                                .toMap()
                                        }.orEmpty()
                                        printer(n.title, withContext(Dispatchers.Default) { noteHtml(n, drawn) })
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Save as Pallino note (.pallino)", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Export, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let {
                                    val name = noteFileName(it, NoteFormat.Pallino)
                                    scope.launch {
                                        noteZip(NoteFormat.Pallino)?.let { zip -> exporter.saveZip(name.substringBeforeLast('.') + ".zip", zip) }
                                            ?: pallinoFile()?.let { file -> exporter.savePallino(name, file) }
                                    }
                                }
                            },
                        )
                        if (onHistory != null) DropdownMenuItem(
                            text = { Text("History", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.History, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                onHistory()
                            },
                        )
                        if (!note.isTemplate) DropdownMenuItem(
                            text = { Text("Save as template", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Template, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                onSaveAsTemplate()
                            },
                        )
                        HorizontalDivider(color = Ink.Line)
                        DropdownMenuItem(
                            text = { Text("Delete ${what.lowercase()}", color = Ink.Danger) },
                            leadingIcon = { Icon(AppIcons.Trash, null, tint = Ink.Danger, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                confirmDelete = true
                            },
                        )
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // under the band, the note's own background; else the one behind it all goes on, unbroken
                    .then(if (band) Modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.noteBackground) else Modifier)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = if (band) (if (small) 14.dp else 20.dp) else if (small) 8.dp else 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (small) 8.dp else 12.dp),
            ) {

                if (note.isTemplate) {
                    Text("Type @${templateShortcut(note.title)} in a note to insert this template's Markdown. Use <!-- comments --> for instructions hidden in preview.", color = h.fg, fontSize = 13.sp)
                    Pill(
                        onClick = {
                            if (editing) finishEditing()
                            onUseTemplate(noteId)
                        },
                        background = h.strong, height = 44.dp,
                        startPad = 16.dp, endPad = 16.dp,
                    ) {
                        Icon(AppIcons.Template, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
                        Text("Use template", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (editing) {
                    val titleStyle = NoteText.title.copy(color = titleInk)
                    val titleField: @Composable () -> Unit = {
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it; save(t = it.text) },
                        singleLine = true,
                        textStyle = titleStyle,
                        cursorBrush = SolidColor(h.fg),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        // a tap in the margin puts the cursor at the start of the line (reachIntoMargin)
                        modifier = Modifier.reachIntoMargin().fillMaxWidth().onFocusChanged { titleFocused = it.isFocused }.semantics { contentDescription = if (note.isTemplate) "Template title" else "Note title" },
                        decorationBox = { inner ->
                            Box(Modifier.padding(start = WritingGutter)) {
                                // emptied, the title the note will take from its text
                                if (title.text.isEmpty()) {
                                    Text(state.titleFromText, style = titleStyle.copy(color = titleInk.copy(alpha = 0.5f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                inner()
                            }
                        },
                    )
                    if (!isList && titleFocused) NoteShortcuts(title) { title = it; save(t = it.text) }
                    }
                    val draft = listDraft
                    if (draft != null) {
                        titleField()
                        ListEditor(draft, h, onChange = { setBody(it) }, modifier = Modifier.fillMaxWidth().weight(1f), floatingTop = { floatingTop })
                    } else {
                        // the title goes up with the text: one page that scrolls, the whole height for writing. The field is
                        // as tall as its text, which it lays out whole anyway; a tap under it puts the cursor at the end
                        val bodyScroll = rememberScrollState()
                        // where the text is in the page, how it is laid out, and where the page's room ends in the
                        // window: where the cursor is, and how much of the room the floating buttons take
                        var bodyTop by remember { mutableFloatStateOf(0f) }
                        var bodyLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        var roomBottom by remember { mutableFloatStateOf(0f) }
                        val guard = with(LocalDensity.current) { 24.dp.toPx() }
                        // writing stays comfortable: the line with the cursor kept in the upper part of the room left,
                        // clear of the keyboard and of the buttons, as the text, the cursor or the room change (the
                        // keyboard coming or going); scrolling by hand is left alone
                        LaunchedEffect(bodyScroll) {
                            var room = -1
                            var wasFocused = false
                            snapshotFlow { Comfort(bodyFocused, bodyLayout, body.selection.end, bodyScroll.viewportSize, (roomBottom - floatingTop).coerceAtLeast(0f)) }
                                .collect { c ->
                                    if (!c.focused || c.layout == null) {
                                        wasFocused = c.focused
                                        return@collect
                                    }
                                    // the room changed (the keyboard, the shortcuts) or writing starts: the line goes a third down
                                    val jump = c.viewport != room || !wasFocused
                                    room = c.viewport
                                    wasFocused = true
                                    suspend fun settle(jump: Boolean) {
                                        val layout = bodyLayout ?: return
                                        val line = layout.getCursorRect(body.selection.end.coerceIn(0, layout.layoutInput.text.length))
                                        val covered = (roomBottom - floatingTop).coerceAtLeast(0f)
                                        comfortableScroll(bodyTop + line.top, bodyTop + line.bottom, bodyScroll.value, bodyScroll.viewportSize, covered, guard, jump)
                                            ?.let { bodyScroll.scrollTo(it.coerceIn(0, bodyScroll.maxValue)) }
                                    }
                                    settle(jump)
                                    // the focus also brings the cursor into sight as it was a moment before (the end of the
                                    // text, before a tap moved it): once that is done, the line is put back where it belongs
                                    if (jump) {
                                        repeat(3) { withFrameNanos { } }
                                        settle(jump = true)
                                    }
                                }
                        }
                        Column(
                            Modifier.weight(1f).onGloballyPositioned { roomBottom = it.boundsInWindow().bottom }.verticalScroll(bodyScroll),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                        titleField()
                        BasicTextField(
                        value = body,
                        onTextLayout = { bodyLayout = it },
                        onValueChange = { write(noteTextTyped(body, it)) },
                        textStyle = NoteText.body.copy(color = h.fg),
                        cursorBrush = SolidColor(h.fg),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.reachIntoMargin().fillMaxWidth().onPlaced { bodyTop = it.positionInParent().y }
                            .focusRequester(bodyFocus).onFocusChanged { bodyFocused = it.isFocused }.semantics { contentDescription = if (note.isTemplate) "Template Markdown" else "Note Markdown" },
                        decorationBox = { inner ->
                            Box(Modifier.padding(start = WritingGutter)) {
                                if (body.text.isEmpty()) Text("Write freely. Markdown works here.", style = NoteText.body, color = h.fg.copy(alpha = 0.8f))
                                inner()
                            }
                        },
                        )
                        // the cursor put back: focused there, which takes the page to it (above)
                        LaunchedEffect(restoring) {
                            if (restoring) {
                                runCatching { bodyFocus.requestFocus() }
                                // last: the key changing ends this effect
                                restoring = false
                            }
                        }
                        // room under the text, enough for its last line to go up where writing is comfortable
                        // (comfortableScroll); a tap there writes at the end
                        val under = with(LocalDensity.current) { (bodyScroll.viewportSize * 0.45f).toDp() }
                        Spacer(
                            Modifier.fillMaxWidth().height(maxOf(TAP_ROOM, under)).clickable(interactionSource = null, indication = null) {
                                body = body.copy(selection = TextRange(body.text.length))
                                bodyFocus.requestFocus()
                            },
                        )
                        }
                        if (bodyFocused) NoteShortcuts(body, state.templates, state.spaces) { write(it, step = true) }
                    }
                } else {
                    val shownTitle: @Composable () -> Unit = { Text(shown.title, style = NoteText.title, color = titleInk, modifier = Modifier.padding(bottom = 6.dp)) }
                    // tags written back go after the text: the lines of the note's to-dos stay where they are
                    if (bookmark != null) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            shownTitle()
                            BookmarkWebPreview(bookmark, h.fg, openLink = true)
                            val personalNotes = remember(shown.body) { BookmarkMarkdown.notes(shown.body) }
                            if (personalNotes.isNotBlank()) NotePreview(personalNotes, h, scrollable = false) { line ->
                                onAction(NoteAction.TodoToggled(line + BookmarkMarkdown.notesLine(shown.body)))
                            }
                        }
                    } else NotePreview(
                        shown.body, h, Modifier.weight(1f), titleLine = state.titleLine, pictures = state.pictures, header = shownTitle,
                        // from where the cursor was: written in just now, or left last time
                        startLine = previewFrom ?: state.cursor?.let { cursorLine(shown.body, it) },
                    ) { line -> onAction(NoteAction.TodoToggled(line)) }
                }

                // what to do with the note: take a list's ticked items away (with Undo), make tasks from it, open its tasks
                val noteActions: @Composable () -> Unit = {
                    if (!editing && isList) {
                        val stats = NoteStats(note.body)
                        if (stats.todos > stats.todosOpen) {
                            RowChip(AppIcons.Check, "Clear done", h) { onAction(NoteAction.ClearDone) }
                        }
                    }
                    // the smart things to do with a note, in one menu: tasks from its text, a merge with a note like it.
                    // Template to-dos become tasks only after creating a real note from the template.
                    if (!note.isTemplate) {
                        Box {
                            Pill(
                                onClick = {
                                    aiMenu = true
                                    // the notes may have changed since the similar ones were looked for
                                    onAction(NoteAction.LookForSimilar)
                                },
                                background = h.fill,
                                height = 36.dp,
                                startPad = 12.dp,
                                endPad = 10.dp,
                                modifier = Modifier.semantics { contentDescription = "AI: extract tasks, merge" },
                            ) {
                                Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(16.dp))
                                Text("AI", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Icon(AppIcons.ChevronDown, null, tint = h.fg, modifier = Modifier.size(14.dp))
                            }
                            DropdownMenu(expanded = aiMenu, onDismissRequest = { aiMenu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                                DropdownMenuItem(
                                    text = { Text("Extract tasks", color = Ink.Text) },
                                    leadingIcon = { Icon(AppIcons.ListCheck, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        aiMenu = false
                                        if (editing) finishEditing()
                                        onAction(NoteAction.ExtractTasks)
                                    },
                                )
                                // the notes of the space that look like this one, in a sheet of their own: there can be many
                                val similar = state.similar
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(if (similar.isEmpty()) "Merge" else "Merge…", color = if (similar.isEmpty()) Ink.Muted else Ink.Text)
                                            Text(
                                                when (similar.size) { 0 -> "No similar notes"; 1 -> "1 similar note"; else -> "${similar.size} similar notes" },
                                                color = Ink.Muted, fontSize = 12.sp,
                                            )
                                        }
                                    },
                                    leadingIcon = { Icon(AppIcons.Merge, null, tint = if (similar.isEmpty()) Ink.Faint else Ink.Muted, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        aiMenu = false
                                        if (editing) finishEditing()
                                        pickingMerge = true
                                    },
                                    enabled = similar.isNotEmpty(),
                                )
                            }
                        }
                        if (linkedCount > 0) {
                            Pill(onClick = { onOpenTasksForNote(noteId) }, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                                Icon(AppIcons.ListCheck, null, tint = h.fg, modifier = Modifier.size(16.dp))
                                Text("$linkedCount " + (if (linkedCount == 1) "task" else "tasks"), color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }

                // writing, the page is all for the text: no row under it, Preview (and a picture) float on the page. Only a
                // list keeps the row of its ticks or dots and indent, which it is edited with; the floating Preview is at
                // its end
                if (listDraft != null) {
                    val actionsScroll = rememberScrollState()
                    Row(
                        Modifier.padding(end = 64.dp).fadeScrollEdges(actionsScroll).horizontalScroll(actionsScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listDraft?.let { d ->
                            val checks = d.style == ListStyle.Checks
                            RowChip(if (checks) AppIcons.Todo else AppIcons.Bullets, if (checks) "Checks" else "Bullets", h) {
                                d.style = if (checks) ListStyle.Bullets else ListStyle.Checks
                                setBody(d.body())
                            }
                            RowChip(AppIcons.Indent, "Indent", h) { d.focused?.let { d.indent(it); setBody(d.body()) } }
                            RowChip(AppIcons.Outdent, "Outdent", h) { d.focused?.let { d.outdent(it); setBody(d.body()) } }
                        }
                    }
                }

                // writing a text: the bar of what Markdown writes, over the keyboard, and Preview at its end
                if (editing && listDraft == null && !isList) Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val formatting = remember(body.text, body.selection) { formatState(body.text, body.selection.min, body.selection.max) }
                    Box(Modifier.weight(1f)) {
                        FormatBar(
                            formatting, h, ::format,
                            canUndo = history.canUndo,
                            canRedo = history.canRedo,
                            onUndo = { history.undo(body)?.let { body = it; save(b = it.text) } },
                            onRedo = { history.redo(body)?.let { body = it; save(b = it.text) } },
                            onPicture = { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onPhotoText = if (isBookmark) null else ({
                                if (!readingPhoto) pickPhotoText.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }),
                            readingPhoto = readingPhoto,
                        )
                    }
                    RoundIconButton(AppIcons.Eye, "Preview", { finishEditing() }, size = 56.dp, background = h.strong, tint = h.onStrong)
                }

                // one row under the text, so the text keeps the room: its project and what to do with the note on the left,
                // chips that scroll sideways when they don't fit (the actions in the row above while a text note is edited),
                // and Preview ↔ Edit on the right. The #tags stay in the text.
                val notesProjects = state.projects
                // the project, if the space has any: a chip like the others, changed from its menu
                val projectChip: @Composable () -> Unit = {
                    if (notesProjects.isNotEmpty()) {
                        val current = notesProjects.firstOrNull { it.id == note.projectId }
                        Box {
                            Pill(
                                onClick = { projectMenu = true },
                                background = h.fill,
                                height = 36.dp,
                                startPad = 12.dp,
                                endPad = 10.dp,
                                // a long name is cut, so the chips after it stay near
                                modifier = Modifier.widthIn(max = 160.dp).semantics { contentDescription = "Project: ${current?.name ?: "none"}. Change" },
                            ) {
                                Icon(AppIcons.Folder, null, tint = h.fg, modifier = Modifier.size(16.dp))
                                Text(
                                    current?.name ?: "Project",
                                    color = h.fg.copy(alpha = if (current == null) 0.8f else 1f),
                                    fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(AppIcons.ChevronDown, null, tint = h.fg, modifier = Modifier.size(14.dp))
                            }
                            DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                                (listOf(null) + notesProjects).forEach { p ->
                                    val on = note.projectId == p?.id
                                    DropdownMenuItem(
                                        text = { Text(p?.name ?: "No project", color = Ink.Text, fontWeight = if (on) FontWeight.Bold else null) },
                                        leadingIcon = { Icon(if (p != null) AppIcons.Folder else AppIcons.Close, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                                        trailingIcon = if (on) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                                        onClick = {
                                            projectMenu = false
                                            onAction(NoteAction.ProjectPicked(p?.id))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                if (!editing) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chipsScroll = rememberScrollState()
                    Row(
                        Modifier.weight(1f).fadeScrollEdges(chipsScroll).horizontalScroll(chipsScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        projectChip()
                        noteActions()
                    }
                    // Edit: the icon alone, so the row keeps its room
                    RoundIconButton(AppIcons.Edit, "Edit", { startEditing() }, size = 48.dp, background = h.strong, tint = h.onStrong)
                }
            }
        }

        // writing a list: Preview floats at the bottom of the page, over the room left under its items, which keep clear
        // of it (a text has it at the end of its bar, under the room it is written in)
        if (editing && (listDraft != null || isList)) RoundIconButton(
            AppIcons.Eye, "Preview", { finishEditing() },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().imePadding().padding(end = 20.dp, bottom = 20.dp)
                .onGloballyPositioned { floatingTop = it.boundsInWindow().top },
            size = 56.dp, background = h.strong, tint = h.onStrong,
        )

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete “${note.title}”?") },
                text = {
                    Text(
                        if (linkedCount > 0) "Its $linkedCount " + (if (linkedCount == 1) "task stays" else "tasks stay") + ", without the link to the note."
                        else if (note.isTemplate) "The template goes to Trash. Notes already created from it stay as they are."
                        else "The note is removed from this phone.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        onAction(NoteAction.Delete)
                        onBack()
                    }) { Text("Delete", color = Ink.Danger) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
        if (pickingMerge) {
            MergePickSheet(
                similar = state.similar,
                onDismiss = { pickingMerge = false },
                onOpen = { other ->
                    pickingMerge = false
                    onOpenNote(other.id)
                },
                onPick = { other ->
                    pickingMerge = false
                    merging = other
                },
            )
        }
        merging?.let { other ->
            MergeSheet(
                current = note,
                other = other,
                space = c,
                onDismiss = { merging = null },
                onOpen = {
                    merging = null
                    onOpenNote(other.id)
                },
                onMerge = { keepCurrent ->
                    merging = null
                    onMerge(other, keepCurrent)
                },
            )
        }
        if (state.extracting || state.extractionProblem != null || state.candidates != null) {
            ExtractSheet(state, c, onAction)
        }
    }
}

/** Choose which of two similar notes stays, see the result, merge. */
/** The notes like this one, most similar first, scrolling when they are many: a tap picks one to merge with, Open reads it. */
@Composable
private fun MergePickSheet(similar: List<Pair<Note, Double>>, onDismiss: () -> Unit, onOpen: (Note) -> Unit, onPick: (Note) -> Unit) {
    BackHandler(onBack = onDismiss)
    HoldPageGestures()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x7314141B))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Ink.Elevated)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
            Text("Merge with", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                similar.forEach { (other, score) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Ink.Chip)
                            .clickable(onClickLabel = "Merge with this note") { onPick(other) }
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(AppIcons.Merge, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
                        // notes with one title (the ones to merge, often) told apart by how their text starts and when
                        // they were made (unknown for notes from before it was kept)
                        val start = autoTitle(other.type, other.body).takeIf { other.body.isNotBlank() && it != other.title }
                        Column(Modifier.weight(1f)) {
                            Text(other.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            start?.let { Text(it, color = Ink.Text.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            Text(
                                listOfNotNull(
                                    other.createdAt?.let { createdLabel(it, zone, today) },
                                    "${(score * 100).toInt()}% similar",
                                    "archived".takeIf { other.archived },
                                ).joinToString(" · "),
                                color = Ink.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { onOpen(other) }) { Text("Open", color = Ink.Text) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MergeSheet(current: Note, other: Note, space: Space, onDismiss: () -> Unit, onOpen: () -> Unit, onMerge: (keepCurrent: Boolean) -> Unit) {
    var keepCurrent by remember(other.id) { mutableStateOf(true) }
    val keep = if (keepCurrent) current else other
    // as it will be saved: a title taken from the text follows the merged text
    val merged = titleFollowingText(keep, mergeNotes(keep, if (keepCurrent) other else current))
    val c = space
    BackHandler(onBack = onDismiss)
    HoldPageGestures()
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x7314141B))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Ink.Elevated)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
            Text("Merge notes", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text("Which one stays? The other one is folded into it and removed; its tasks move over.", color = Ink.Muted, fontSize = 14.sp, lineHeight = 19.sp)
            listOf(true to current, false to other).forEach { (isCurrent, n) ->
                val on = keepCurrent == isCurrent
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (on) c.container else Ink.Chip)
                        .clickable(role = Role.RadioButton) { keepCurrent = isCurrent }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(20.dp).border(2.dp, if (on) c.main else Ink.Faint, CircleShape).padding(4.dp)
                            .background(if (on) c.main else Color.Transparent, CircleShape),
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Keep “${n.title}”", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(if (isCurrent) "This note" else "The similar note", color = Ink.Muted, fontSize = 13.sp)
                    }
                    // the similar note, to read it whole before choosing
                    if (!isCurrent) TextButton(onClick = onOpen) { Text("Open", color = Ink.Text) }
                }
            }
            Text("Result", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .background(c.noteBackground, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // as the open note: in high colour on the grey with its title in the space's ink
                Text(merged.title, color = if (Appearance.lowColour) c.noteHeader.fg else c.noteHeader.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                TitleRule(c.noteHeader.fg.copy(alpha = 0.28f))
                NotePreview(merged.body, c.noteHeader, Modifier.heightIn(max = 200.dp)) {}
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(onClick = onDismiss, background = Ink.Chip, height = 52.dp, modifier = Modifier.weight(1f)) {
                    Spacer(Modifier.weight(1f))
                    Text("Cancel", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
                Pill(onClick = { onMerge(keepCurrent) }, background = c.main, height = 52.dp, modifier = Modifier.weight(1.4f)) {
                    Spacer(Modifier.weight(1f))
                    Text("Merge", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** A chip in the row under a note: an icon and a word, on the space colour. */
@Composable
private fun RowChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, h: Header, onClick: () -> Unit) {
    Pill(onClick = onClick, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
        Icon(icon, null, tint = h.fg, modifier = Modifier.size(16.dp))
        Text(label, color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** The least room left under the text being written: a tap there writes at its end. */
private val TAP_ROOM = 48.dp

/** What says whether the line being written in is comfortable: see [comfortableScroll]. */
private data class Comfort(val focused: Boolean, val layout: TextLayoutResult?, val at: Int, val viewport: Int, val covered: Float)
