package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.ui.projects.ProjectIcons
import com.gabriele.pallino.ui.pageSheet
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.ui.capture.quickToggleIcon
import com.gabriele.pallino.ui.capture.quickToggleLabel
import com.gabriele.pallino.ui.capture.Tile
import com.gabriele.pallino.ui.capture.ListBar
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import com.gabriele.pallino.ui.LocalClock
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
import com.gabriele.pallino.data.notes.NoteMode
import com.gabriele.pallino.ui.common.LocalMessages
import com.gabriele.pallino.logic.notes.removed
import com.gabriele.pallino.logic.notes.rewritten
import com.gabriele.pallino.logic.notes.formulaMarkdown
import com.gabriele.pallino.logic.notes.formulaStarted
import com.gabriele.pallino.logic.notes.LiveMarkdown
import com.gabriele.pallino.logic.notes.DONE_LAST
import com.gabriele.pallino.logic.notes.NoteList
import com.gabriele.pallino.logic.notes.NoteListItem
import com.gabriele.pallino.logic.notes.withList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import com.gabriele.pallino.logic.notes.FormatCommand
import com.gabriele.pallino.logic.notes.formatState
import com.gabriele.pallino.logic.notes.taskRefOf
import com.gabriele.pallino.logic.notes.taskRefLine
import com.gabriele.pallino.logic.notes.taskRefs
import com.gabriele.pallino.logic.notes.withTaskBlockAt
import com.gabriele.pallino.logic.notes.withoutRef
import com.gabriele.pallino.ui.tasks.TaskPicker
import com.gabriele.pallino.ui.tasks.TaskEditor
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import com.gabriele.pallino.logic.notes.formatText
import com.gabriele.pallino.logic.notes.insertPhotoText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.gabriele.pallino.data.TaskId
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
    val title = if (templates) "Templates" else if (archive) "Archive" else projectName ?: sp?.name ?: "All spaces"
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
                (if (menu == null) "" else if (sp == null) { if (projectName != null) " · all spaces" else "" } else if (projectName != null) " · " + sp.name else "")
            val place = BarPlace(
                sp, state.spaces, "$count " + (if (count == 1) "note" else "notes") + (activeTag?.let { if (it.isEmpty()) " without tags" else " tagged #$it" } ?: ""),
                projectName, inbox = projectFilter == NO_PROJECT,
                projectIcon = spaceProjects.firstOrNull { it.id.value == projectFilter }?.icon.orEmpty(),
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
                        Triple("Bookmarks", NoteKind.Bookmarks, AppIcons.Bookmark),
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
                .pageSheet(),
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
                    val projectIcon = ProjectIcons.of(n.project?.let(state.projectIcons::get))
                    if (rows) NoteRow(n, space, selected, press, showSpace = sp == null, project = project, projectIcon = projectIcon) { openCard(n.id) }
                    else NoteCard(n, space, selected, press, showSpace = sp == null, project = project, projectIcon = projectIcon) { openCard(n.id) }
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

        if (selecting) SelectionBar(state.selected.size, archive, state.selectionPinned, onAction) else BottomNav(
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
private fun SelectionBar(count: Int, inArchive: Boolean, allPinned: Boolean, onAction: (NotesAction) -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler { onAction(NotesAction.SelectionCleared) }
    Row(
        Modifier.fillMaxWidth().background(Ink.Surface).navigationBarsPadding().height(NavBarHeight).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val fill = Ink.NeutralContainer
        RoundIconButton(AppIcons.Close, "Clear selection", { onAction(NotesAction.SelectionCleared) }, iconSize = 22.dp, background = fill, tint = Ink.Text)
        Text("$count selected", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
        // an archived note isn't pinned while it is in the archive
        if (!inArchive) RoundIconButton(
            AppIcons.Pin, if (allPinned) "Unpin" else "Pin", { onAction(NotesAction.PinSelected) },
            iconSize = 22.dp, background = if (allPinned) Ink.Text else fill, tint = if (allPinned) Ink.Surface else Ink.Text,
        )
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
    /** Add, for a new task of the note: its block goes at the place of its text given. */
    onNewTask: (NoteId, Int) -> Unit = { _, _ -> },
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
        makeTasks = viewModel::makeTasks,
        onNewTask = { at ->
            // what is written is saved before Add opens, its block going where the cursor is
            viewModel.onAction(NoteAction.SaveNow)
            onNewTask(noteId, at)
        },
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
    /**
     * Tasks made from lines of the text being written (its first and last line): the text with those lines as tasks,
     * or null when none could be one.
     */
    makeTasks: suspend (String, Int, Int) -> String? = { _, _, _ -> null },
    /** Add, for a new task of the note, its block to go at place [Int] of the text. */
    onNewTask: (Int) -> Unit = {},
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
    // how the note is shown: locked (its preview) or written, Live or as Markdown; read from the phone a moment after
    val mode = state.mode ?: return
    val noteId = note.id
    val exporter = rememberExporter(toaster)
    val printer = rememberNotePrinter()
    val diagrams = LocalDiagrams.current
    val scope = rememberCoroutineScope()
    // saved, as the page outlasts the screen when the phone turns: writing goes on after it. Unlocked, the note is
    // written in, with or without the keyboard; locked, it is only read
    var editing by rememberSaveable(noteId) { mutableStateOf(initialEditing || !mode.locked) }
    var moreMenu by remember(noteId) { mutableStateOf(false) }
    var projectMenu by remember(noteId) { mutableStateOf(false) }
    var aiMenu by remember(noteId) { mutableStateOf(false) }
    // the sheet of the similar notes, to pick the one to merge with
    var pickingMerge by remember(noteId) { mutableStateOf(false) }
    val linkedCount = state.linkedTasks
    // the note to merge with, while the merge sheet is open
    var merging by remember(noteId) { mutableStateOf<Note?>(null) }
    var confirmDelete by remember(noteId) { mutableStateOf(false) }
    var bodyFocused by remember(noteId) { mutableStateOf(false) }
    // Rename, from the menu: the note's name, never shown over its text
    var renaming by remember(noteId) { mutableStateOf(false) }
    // a list's title, over its items: one taken from them is shown empty, with that title in transparency, and keeps
    // following them
    var title by remember(noteId) { mutableStateOf(TextFieldValue(state.shownTitle)) }
    var body by remember(noteId) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }
    val bodyFocus = remember(noteId) { FocusRequester() }
    // the choices of the tags, the date and a template above the bar, as on Add, and the calendar they open
    var choice by remember(noteId) { mutableStateOf<TextChoice?>(null) }
    // a list's style, from the choices above its bar
    var listStyleOpen by remember(noteId) { mutableStateOf(false) }
    val pickers = remember(noteId) { Pickers() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clock = LocalClock.current
    // a part drawn whole (code, a diagram, a formula, a table) open in its editor, coming down from the top
    var panel by remember(noteId) { mutableStateOf<LiveMarkdown.Embed?>(null) }
    // the panel is for a formula just started with "$$ ", which it writes in the place of those marks
    var panelNew by remember(noteId) { mutableStateOf(false) }
    // the text was being written when the panel opened: writing goes on there after it
    var panelFromWriting by remember(noteId) { mutableStateOf(false) }
    // the list open in its panel, from the button beside it
    var listPanel by remember(noteId) { mutableStateOf<NoteList?>(null) }
    val copy = rememberCopier()
    val messages = LocalMessages.current
    // writing: the text has the focus, or a choice of its bar (tags, a date and its calendar) is open over it
    val writingNow = bodyFocused || choice != null || pickers.day != null || pickers.time != null || pickers.waiting != null
    // the keyboard put down with nothing open over it ends the writing: the note's chips come back, its text all rendered
    val focusManager = LocalFocusManager.current
    val imeUp = WindowInsets.isImeVisible
    var imeWasUp by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(imeUp) {
        val nothingOpen = choice == null && pickers.waiting == null && pickers.day == null && pickers.time == null
        if (imeWasUp && !imeUp && bodyFocused && nothingOpen) focusManager.clearFocus()
        imeWasUp = imeUp
    }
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

    fun save(b: String = body.text, t: String = title.text) {
        // a name taken from the text (or a list's items) follows it, as on Add; a list has its title too
        onAction(NoteAction.Edited(b, title = if (isList) t else null))
    }
    // what the text was while it is written, for Undo and Redo on the bar over the keyboard
    val history = remember(noteId) { EditHistory() }

    /** The text as it is now, by typing or as a step of its own ([step]: a command, a picture), and saved. */
    fun write(next: TextFieldValue, step: Boolean = false) {
        history.changed(body, next, step)
        body = next
        save(b = next.text)
    }

    /** [next], what a part's editor made of the text: one step to undo; the cursor stays by the words it was by. */
    fun fromPanel(e: LiveMarkdown.Embed, next: String) {
        panel = null
        if (panelFromWriting) runCatching { bodyFocus.requestFocus() }
        if (next == body.text) return
        val delta = next.length - body.text.length
        fun moved(i: Int) = (if (i >= e.end) i + delta else i).coerceIn(0, next.length)
        write(TextFieldValue(next, TextRange(moved(body.selection.start), moved(body.selection.end))), step = true)
    }

    /**
     * The formula just started with "$$" ([e], those marks) as its editor left it: [latex] written in their place, the
     * writing going on past it (on the line after one on lines of its own). Nothing written: the "$$" stay, as two
     * dollars that open nothing; [latex] null (Delete): they go.
     */
    fun fromNewFormula(e: LiveMarkdown.Embed, latex: String?) {
        panel = null
        panelNew = false
        if (panelFromWriting) runCatching { bodyFocus.requestFocus() }
        val text = body.text
        if (!text.regionMatches(e.start, "$$", 0, 2)) return
        val (next, cursor) = when {
            latex == null -> text.removeRange(e.start, e.end) to e.start
            latex.isBlank() -> text.replaceRange(e.start, e.end, "\\$\\$") to e.start + 4
            e.kind == LiveMarkdown.EmbedKind.Math -> {
                val formula = formulaMarkdown(latex, block = true)
                val rest = text.substring(e.end).trimStart(' ')
                text.substring(0, e.start) + formula + (if (rest.startsWith('\n')) rest else "\n" + rest) to e.start + formula.length + 1
            }
            else -> {
                val formula = formulaMarkdown(latex, block = false)
                text.replaceRange(e.start, e.end, formula) to e.start + formula.length
            }
        }
        write(TextFieldValue(next, TextRange(cursor)), step = true)
    }

    /** [e] taken away, with Undo; a formula just started, its "$$" only. */
    /** [items], what a list's panel made of [list]: one step to undo; the cursor stays by the words it was by. */
    fun fromListPanel(list: NoteList, items: List<NoteListItem>, doneLast: Boolean) {
        listPanel = null
        if (panelFromWriting) runCatching { bodyFocus.requestFocus() }
        // the text changed under the panel: the list is not where it was
        if (body.text.length < list.end || body.text.substring(list.start, list.end) != list.lines.joinToString("\n")) return
        val next = withList(body.text, list, items, doneLast)
        if (next == body.text) return
        val delta = next.length - body.text.length
        // a cursor in the list goes to its first item, past the line that keeps the ticked at the bottom
        val from = list.markStart ?: list.start
        val first = from + if (doneLast) DONE_LAST.length + 1 else 0
        fun moved(i: Int) = (if (i >= list.end) i + delta else if (i >= from) first else i).coerceIn(0, next.length)
        write(TextFieldValue(next, TextRange(moved(body.selection.start), moved(body.selection.end))), step = true)
    }

    fun deleteEmbed(e: LiveMarkdown.Embed) {
        val before = body
        if (panelNew) fromNewFormula(e, null) else fromPanel(e, e.removed(body.text))
        messages?.show("Deleted", "Undo") { write(before, step = true) }
    }

    // the lines selected, or the cursor's, made tasks; on a task's line, its task opened; a task is opened on the note,
    // shown in the panel from the top, the note staying where it is: Edit there opens its editor
    val appTasks = LocalNoteTasks.current
    var taskShown by remember(noteId) { mutableStateOf<String?>(null) }
    var taskEditing by remember(noteId) { mutableStateOf<String?>(null) }
    val noteTasks = remember(appTasks) {
        appTasks?.opening { id -> if (appTasks.tasks[id] != null) taskShown = id else toaster.show("That task isn’t here any more") }
    }
    var makingTasks by remember(noteId) { mutableStateOf(false) }
    // a task there is already, being chosen to go where the cursor is
    var attaching by remember(noteId) { mutableStateOf<Int?>(null) }
    fun attachTask(id: TaskId) {
        val at = attaching ?: return
        attaching = null
        val t = appTasks?.tasks?.get(id.value) ?: return
        val (text, end) = withTaskBlockAt(body.text, at, t.id, t.title)
        write(TextFieldValue(text, TextRange(end)), step = true)
        onAction(NoteAction.TaskAttached(t.id))
        runCatching { bodyFocus.requestFocus() }
    }
    fun taskLineAtCursor(): String? {
        val text = body.text
        val at = body.selection.min.coerceIn(0, text.length)
        val start = text.lastIndexOf('\n', at - 1) + 1
        val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
        return taskRefOf(text.substring(start, end))?.id?.value
    }
    fun taskCommand() {
        taskLineAtCursor()?.let { id ->
            noteTasks?.open(id)
            return
        }
        if (makingTasks) return
        val before = body
        val from = LiveMarkdown.lineOf(before.text, before.selection.min)
        val to = LiveMarkdown.lineOf(before.text, before.selection.max)
        makingTasks = true
        scope.launch {
            val made = try { makeTasks(before.text, from, to) } finally { makingTasks = false }
            if (made == null) {
                toaster.show("Write something to do on the line first")
                return@launch
            }
            // written meanwhile: the new lines go in all the same, where they were
            val base = body.text
            val next = if (base == before.text) made else {
                val mine = made.split('\n')
                val theirs = base.split('\n').toMutableList()
                (from..to).forEach { i -> if (i in theirs.indices && i in mine.indices && taskRefOf(mine[i]) != null) theirs[i] = mine[i] }
                theirs.joinToString("\n")
            }
            // the cursor at the end of the last line made a task
            val lines = next.split('\n')
            val end = lines.take(to + 1).sumOf { it.length + 1 } - 1
            write(TextFieldValue(next, TextRange(end.coerceIn(0, next.length))), step = true)
            runCatching { bodyFocus.requestFocus() }
        }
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

    fun startEditing(focus: Boolean = false) {
        val kept = state.cursor
        val b = shown.body
        title = state.shownTitle.let { TextFieldValue(it, TextRange(it.length)) }
        // where the cursor was left, else at the end as before
        val at = kept?.takeIf { it.item == null }?.offset?.coerceIn(0, b.length)
        body = TextFieldValue(b, TextRange(at ?: b.length))
        listDraft = if (isList) ListDraft(b).also { d -> kept?.item?.let { d.placeCursor(it, kept.offset) } } else null
        restoring = focus && !isList && at != null
        writtenAt = null
        history.clear()
        editing = true
    }

    LaunchedEffect(noteId) { if (editing) startEditing(focus = initialEditing) }

    /** What is written settled (its #tags, its &project), the page staying as it is: before a menu or an action. */
    fun settle() {
        writtenAt?.let { previewFrom = cursorLine(body.text, it) }
        onAction(NoteAction.FinishedEditing)
    }

    fun finishEditing() {
        settle()
        editing = false
        listDraft = null
    }

    /** The note locked (its preview, only read) or opened for writing, in [writing]: kept for the next time. */
    fun choose(locked: Boolean, writing: NoteMode.Writing = mode.writing) {
        if (locked && editing) finishEditing()
        // unlocked to write: back where the cursor was left, as the keyboard comes
        if (!locked && !editing) startEditing(focus = true)
        onAction(NoteAction.ModeChanged(NoteMode(locked, writing)))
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
    // a list's title in the space's ink under that band; else in the note's text colour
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
                // locked, the note is only read: nothing written by a tap that meant to scroll
                RoundIconButton(
                    if (editing) AppIcons.Unlock else AppIcons.Lock,
                    if (editing) "Lock: read only" else "Unlock to write",
                    { choose(locked = editing) },
                    background = if (editing) bar.fill else bar.strong,
                    tint = if (editing) bar.fg else bar.onStrong,
                )
                val what = if (note.isTemplate) "Template" else if (isBookmark) "Bookmark" else if (isList) "List" else "Note"
                Box {
                    RoundIconButton(AppIcons.More, "More: export, delete", {
                        if (editing) settle()
                        moreMenu = true
                    }, background = bar.fill, tint = bar.fg)
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                        val current = { state.note }
                        // pinned at the top of Notes; an archived note isn't pinned while it is in the archive (its pin
                        // waits for it)
                        if (!note.archived && !note.isTemplate) DropdownMenuItem(
                            text = { Text(if (note.pinned) "Unpin" else "Pin", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Pin, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                onAction(NoteAction.TogglePin)
                            },
                        )
                        if (!note.isTemplate) DropdownMenuItem(
                            text = { Text(if (note.archived) "Unarchive" else "Archive", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Archive, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                onAction(NoteAction.Archive(!note.archived))
                                // out of the way: back to where it was opened from, with Undo
                                if (!note.archived) onBack()
                            },
                        )
                        if (!note.isTemplate) HorizontalDivider(color = Ink.Line)
                        // how the note is shown: read (the lock), written rendered, written as Markdown
                        if (!isList) {
                            listOf(
                                Triple("Preview", "Read only, locked", true to mode.writing),
                                Triple("Live", "Markdown rendered as you write", false to NoteMode.Writing.Live),
                                Triple("Markdown", "Written as it is", false to NoteMode.Writing.Markdown),
                            ).forEach { (name, what, choice) ->
                                val (locked, writing) = choice
                                val on = if (locked) !editing else editing && mode.writing == writing
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(name, color = Ink.Text, fontWeight = if (on) FontWeight.Bold else null)
                                            Text(what, color = Ink.Muted, fontSize = 12.sp)
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            when { locked -> AppIcons.Lock; writing == NoteMode.Writing.Live -> AppIcons.Eye; else -> AppIcons.Edit },
                                            null, tint = Ink.Muted, modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    trailingIcon = if (on) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                                    onClick = {
                                        moreMenu = false
                                        choose(locked, writing)
                                    },
                                )
                            }
                            HorizontalDivider(color = Ink.Line)
                        }
                        // its name: the file it is saved as, what Search and its tasks call it; never over its text. A
                        // list's is its title, over its items
                        if (!isList) DropdownMenuItem(
                            text = { Text("Rename", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Edit, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                renaming = true
                            },
                        )
                        // Markdown for other apps (clean), .pallino to keep everything (name, project, tags, tasks)
                        DropdownMenuItem(
                            text = { Text("Share as Markdown", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Export, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let { exporter.share(it.title, noteMarkdown(it) { id -> noteTasks?.doneOf(id.value) }) }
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
                            if (editing) settle()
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
                    // no title over a note's text: its name is in its menu (Rename), and follows the text unless one is
                    // given. A list has its title over its items, as nothing else says what it is
                    val draft = listDraft
                    if (draft != null) {
                        ListTitleField(title, state.titleFromText, NoteText.title.copy(color = titleInk), h.fg) {
                            title = it
                            save(t = it.text)
                        }
                        ListEditor(draft, h, onChange = { setBody(it) }, modifier = Modifier.fillMaxWidth().weight(1f))
                    } else {
                        CompositionLocalProvider(LocalNoteTasks provides noteTasks) {
                        NoteWritingField(
                            value = body,
                            onValueChange = { v ->
                                val before = body.text
                                val next = noteTextTyped(body, v)
                                write(next)
                                // "$$": a formula, written in its editor
                                if (mode.writing == NoteMode.Writing.Live) formulaStarted(before, next.text, next.selection.start)?.let { (at, block) ->
                                    val kind = if (block) LiveMarkdown.EmbedKind.Math else LiveMarkdown.EmbedKind.Formula
                                    panelNew = true
                                    panelFromWriting = true
                                    panel = LiveMarkdown.Embed(kind, at, at + 2, at, at, "")
                                }
                            },
                            textStyle = NoteText.body.copy(color = h.fg),
                            cursor = h.fg,
                            placeholder = "Write freely. Markdown works here.",
                            placeholderColor = h.fg.copy(alpha = 0.8f),
                            description = if (note.isTemplate) "Template Markdown" else "Note Markdown",
                            modifier = Modifier.weight(1f),
                            focusRequester = bodyFocus,
                            onFocusChanged = { bodyFocused = it },
                            markdown = if (mode.writing == NoteMode.Writing.Live) MarkdownInk(h.fg, h.bg) else null,
                            embeds = remember(h, copy) {
                                EmbedActions(h, open = { e ->
                                    panelNew = false
                                    panelFromWriting = bodyFocused
                                    // a table has no field to write in at once: the text's keyboard goes
                                    if (e.kind == LiveMarkdown.EmbedKind.Table) focusManager.clearFocus()
                                    panel = e
                                }, copy = copy)
                            },
                            lists = remember(h) {
                                ListActions(h) { list ->
                                    panelFromWriting = bodyFocused
                                    // the panel has nothing to write in: the text's keyboard goes
                                    focusManager.clearFocus()
                                    listPanel = list
                                }
                            },
                            startAt = state.cursor?.takeIf { it.item == null }?.offset,
                        )
                        }
                        // the cursor put back: focused there, which takes the page to it
                        LaunchedEffect(restoring) {
                            if (restoring) {
                                runCatching { bodyFocus.requestFocus() }
                                // last: the key changing ends this effect
                                restoring = false
                            }
                        }
                        if (bodyFocused) NoteShortcuts(body, state.templates, state.spaces) { write(it, step = true) }
                    }
                } else {
                    // tags written back go after the text: the lines of the note's to-dos stay where they are
                    if (bookmark != null) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            BookmarkWebPreview(bookmark, h.fg, openLink = true)
                            val personalNotes = remember(shown.body) { BookmarkMarkdown.notes(shown.body) }
                            if (personalNotes.isNotBlank()) NotePreview(personalNotes, h, scrollable = false) { line ->
                                onAction(NoteAction.TodoToggled(line + BookmarkMarkdown.notesLine(shown.body)))
                            }
                        }
                    } else CompositionLocalProvider(LocalNoteTasks provides noteTasks) { NotePreview(
                        shown.body, h, Modifier.weight(1f), pictures = state.pictures,
                        // a list's title, over its items and scrolling with them
                        header = if (isList) {
                            { Text(shown.title, style = NoteText.title, color = titleInk, modifier = Modifier.padding(bottom = 6.dp)) }
                        } else null,
                        // from where the cursor was: written in just now, or left last time
                        startLine = previewFrom ?: state.cursor?.let { cursorLine(shown.body, it) },
                    ) { line -> onAction(NoteAction.TodoToggled(line)) } }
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
                                        if (editing) settle()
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
                                        if (editing) settle()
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

                // writing, the page is all for the text: no row under it. A list keeps the row of its ticks or dots and
                // indent, which it is edited with
                if (listDraft != null) listDraft?.let { d ->
                    val keyboardUp = WindowInsets.isImeVisible
                    // what changes the title: its tags and the date at its end, as on Add
                    fun titleChoice(open: TextChoice) = textChoices(
                        open, title, write = { v -> title = v; save(t = v.text) }, atEnd = true,
                        spaceTags = state.tags, templates = emptyList(), spaces = state.spaces, clock = clock,
                        pickDay = { pick -> pickers.open(keyboardUp, hideKeyboard = { keyboard?.hide() }, back = null) { pickers.day = pick } },
                        close = { choice = null },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            listStyleOpen -> BarPanel(listStyleChoices(d.style) { st -> d.style = st; setBody(d.body()) }, c, onClose = { listStyleOpen = false })
                            choice != null -> choice?.let { open -> BarPanel(titleChoice(open), c, onClose = { choice = null }) }
                        }
                        val titleTags = noteTags(title.text)
                        // the same bar as on Add: its style, the indent of the item being written, then the title's tags and date
                        ListBar(
                            d,
                            listOf(
                                Tile(quickToggleLabel(QuickToggle.Tags), quickToggleIcon(QuickToggle.Tags), titleTags.isNotEmpty(),
                                    if (titleTags.isEmpty()) "None" else "#" + titleTags.first(), open = choice == TextChoice.Tags) {
                                    listStyleOpen = false
                                    choice = if (choice == TextChoice.Tags) null else TextChoice.Tags
                                },
                                Tile(quickToggleLabel(QuickToggle.Date), quickToggleIcon(QuickToggle.Date), false, "", open = choice == TextChoice.Date) {
                                    listStyleOpen = false
                                    choice = if (choice == TextChoice.Date) null else TextChoice.Date
                                },
                            ),
                            h, styleOpen = listStyleOpen,
                            onStyle = {
                                choice = null
                                listStyleOpen = !listStyleOpen
                            },
                            onChanged = { setBody(d.body()) },
                        )
                    }
                }

                // writing a text: the bar of what Markdown writes, over the keyboard; the choices of the tags, the date and
                // a template right above it, as on Add. Locking the note (up top) leaves the writing
                if (!editing) choice = null
                if (editing && writingNow && listDraft == null && !isList) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val keyboardUp = WindowInsets.isImeVisible && bodyFocused
                    choice?.let { open ->
                        BarPanel(
                            textChoices(
                                open, body, write = { write(it, step = true) }, atEnd = false,
                                spaceTags = state.tags, templates = state.templates, spaces = state.spaces, clock = clock,
                                pickDay = { pick ->
                                    pickers.open(
                                        keyboardUp, hideKeyboard = { keyboard?.hide() },
                                        back = {
                                            runCatching { bodyFocus.requestFocus() }
                                            keyboard?.show()
                                        },
                                    ) { pickers.day = pick }
                                },
                                close = { choice = null },
                            ),
                            c, onClose = { choice = null },
                        )
                    }
                    fun toggle(t: TextChoice) {
                        choice = if (choice == t) null else t
                    }
                    Row(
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
                                onTags = { toggle(TextChoice.Tags) },
                                onDate = { toggle(TextChoice.Date) },
                                onTemplate = { toggle(TextChoice.Template) }.takeIf { state.templates.isNotEmpty() },
                                templateOpen = choice == TextChoice.Template,
                                onTask = if (note.isTemplate || isBookmark) null else ::taskCommand,
                                onNewTask = if (note.isTemplate || isBookmark) null else ({ onNewTask(body.selection.max) }),
                                onAttachTask = if (note.isTemplate || isBookmark) null else ({ attaching = body.selection.max }),
                            )
                        }
                    }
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
                                Icon(ProjectIcons.of(current), null, tint = h.fg, modifier = Modifier.size(16.dp))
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
                                        leadingIcon = { Icon(if (p != null) ProjectIcons.of(p) else AppIcons.Close, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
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
                // read, or a text open for writing with nothing being written: the note's chips
                if (!editing || (!writingNow && panel == null && listDraft == null && !isList)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chipsScroll = rememberScrollState()
                    Row(
                        Modifier.weight(1f).fadeScrollEdges(chipsScroll).horizontalScroll(chipsScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        projectChip()
                        noteActions()
                    }
                }
            }
        }


        if (renaming) {
            RenameNoteDialog(
                kind = if (note.isTemplate) "template" else if (isBookmark) "bookmark" else if (isList) "list" else "note",
                name = state.shownTitle,
                fromText = state.titleFromText,
                template = note.isTemplate,
                onDismiss = { renaming = false },
                onRename = { name ->
                    renaming = false
                    onAction(NoteAction.Renamed(name))
                },
            )
        }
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
        PickerLayer(pickers)
        EmbedPanel(
            panel, h,
            onDone = { e, source, info ->
                when {
                    panelNew -> fromNewFormula(e, source)
                    // a formula left with nothing in it goes, as an empty one is text
                    source.isBlank() && (e.kind == LiveMarkdown.EmbedKind.Math || e.kind == LiveMarkdown.EmbedKind.Formula) -> deleteEmbed(e)
                    else -> fromPanel(e, e.rewritten(body.text, source, info))
                }
            },
            onDelete = ::deleteEmbed,
            onCopy = copy,
        )
        ListPanel(listPanel, h, onDone = ::fromListPanel)
        NoteTaskPanel(
            taskShown?.let { appTasks?.tasks?.get(it) }, state.spaces, state.allProjects, h,
            onToggle = { appTasks?.toggle(it.id.value) },
            onEdit = {
                taskShown = null
                taskEditing = it.id.value
            },
            onOpen = {
                taskShown = null
                appTasks?.open(it.id.value)
            },
            onRemove = { t ->
                taskShown = null
                val before = body
                val next = withoutRef(before.text, t.id)
                if (next != before.text) {
                    val at = before.selection.start.coerceAtMost(next.length)
                    write(TextFieldValue(next, TextRange(at)), step = true)
                    messages?.show("Taken off the note", "Undo") { write(before, step = true) }
                }
            },
            onDismiss = { taskShown = null },
        )
        if (attaching != null) {
            // the open tasks, the note's space's first and the soonest first, but those in the note already
            val inNote = remember(body.text) { taskRefs(body.text).map { it.id }.toSet() }
            val candidates = remember(appTasks, inNote) {
                appTasks?.tasks?.values.orEmpty().filter { !it.done && it.id !in inNote }
                    .sortedWith(compareBy<Task>({ it.space != note.space }, { it.day == null }, { it.day }, { it.title.lowercase() }))
            }
            TaskPicker(
                title = "Attach task", subtitle = "Open tasks, ${c.name}'s first: the one picked goes where the cursor is",
                tasks = candidates, current = null, space = c, onPick = ::attachTask, onDismiss = { attaching = null }, searchable = true,
            )
        }
        val editingTask = taskEditing?.let { appTasks?.tasks?.get(it) }
        if (editingTask != null) {
            BackHandler { taskEditing = null }
            key(editingTask.id) {
                TaskEditor(
                    task = editingTask,
                    projects = state.allProjects,
                    places = state.placeNames,
                    onSave = {
                        onAction(NoteAction.TaskEdited(it))
                        taskEditing = null
                    },
                    onCancel = { taskEditing = null },
                    spaces = state.spaces,
                    now = java.time.LocalDateTime.now(LocalClock.current),
                )
            }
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
                // as the open note: its text, with no title over it; a list under its title, in high colour in the space's ink
                if (merged.type == NoteType.List) {
                    Text(merged.title, color = if (Appearance.lowColour) c.noteHeader.fg else c.noteHeader.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TitleRule(c.noteHeader.fg.copy(alpha = 0.28f))
                }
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
