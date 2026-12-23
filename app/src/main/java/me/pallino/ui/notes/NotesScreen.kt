package me.pallino.ui.notes

import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.LocalClock
import me.pallino.ui.common.TopOnNewChoice
import me.pallino.ui.spaces.SpaceRail
import me.pallino.ui.workspace.AddButton
import me.pallino.ui.workspace.Crumb
import me.pallino.ui.workspace.CrumbKind
import me.pallino.ui.workspace.FolderCard
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.workspace.crumbs
import me.pallino.ui.workspace.overviewFolders

import me.pallino.ui.common.CollapsingHeaderState
import me.pallino.ui.common.rememberCollapsingHeaderState
import me.pallino.ui.common.collapsible
import me.pallino.data.settings.NotesLayout
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import me.pallino.ui.*
import me.pallino.ui.theme.*
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import me.pallino.data.Note
import me.pallino.data.SpaceId
import me.pallino.data.NoteId
import me.pallino.data.TRASH_DAYS
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.noteDateLabel
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalContext
import android.provider.OpenableColumns
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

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
    /** The path bar, and in Notes the folders and the +; the archive and the templates have chips for the space and the project. */
    workspace: Workspace,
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
        onImport = { pick.launch(arrayOf("*/*")) }, workspace = workspace,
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
 * Notes, where the folders come first: the spaces, or a space's projects, with the notes written last under them; or all
 * the notes of a folder together. In the archive, the archived ones instead (opened from its button here, left with
 * [onBack]); or the templates.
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
    /** The path bar; in Notes only, the folders, the filters kept and Add as a + over the notes. */
    workspace: Workspace,
    /** Opens the photo picker: the text of the photo becomes a new note here. */
    onNoteFromPhoto: () -> Unit = {},
) {
    val archive = state.mode == NotesMode.Archive
    val templates = state.mode == NotesMode.Templates
    val sp = state.space
    val scope = sp?.id // null: all spaces
    val h = WorkspaceInk.header
    val menu = workspace.takeIf { state.mode == NotesMode.Notes }
    val sideMargin = 16.dp
    val spaceProjects = state.projects
    val tagsHere = state.tags
    val filters = state.filters
    var sheet by remember { mutableStateOf(false) }
    val projectFilter = state.projectFilter
    val activeTag = state.activeTag
    fun pickProject(id: String?) = onAction(NotesAction.ProjectPicked(id))
    fun pickTag(tag: String?) = onAction(NotesAction.TagPicked(tag))
    fun pickScope(id: SpaceId?) = onAction(NotesAction.ScopePicked(id))
    val count = state.count
    // a long press starts selecting; then a tap selects too, and the bar takes the navigation's place
    val selecting = state.selected.isNotEmpty()
    val openCard: (NoteId) -> Unit = { if (selecting) onAction(NotesAction.SelectionToggled(it)) else onOpenNote(it) }
    val selectCard: ((NoteId) -> Unit)? = if (templates) null else { id -> onAction(NotesAction.SelectionToggled(id)) }
    val spacesById = remember(state.spaces) { state.spaces.associateBy { it.id } }

    val project = if (menu == null) null else spaceProjects.firstOrNull { it.id.value == projectFilter }
    val inbox = menu != null && projectFilter == NO_PROJECT
    val fill = Color.Transparent
    val buttonSize = 40.dp
    // in Notes the project is the folder opened, not a filter
    val filtersOn = if (menu != null) filters.anyBesidesProject else filters.any
    val filtersButton: @Composable () -> Unit = {
        Box {
            RoundIconButton(AppIcons.Filter, if (filtersOn) "Filters (active)" else "Filters", { sheet = true },
                size = buttonSize, iconSize = 22.dp, background = fill, tint = h.fg)
            if (filtersOn) Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 6.dp)
                .size(10.dp).background(h.accent, CircleShape).border(2.dp, WorkspaceInk.Page, CircleShape))
        }
    }
    // a note from a photo, import, the templates and the archive: one menu, so the header keeps only Filters beside the title
    val moreButton: @Composable () -> Unit = {
        Box {
            var more by remember { mutableStateOf(false) }
            RoundIconButton(AppIcons.More, "More: import, templates, archive", { more = true }, size = buttonSize, iconSize = 22.dp, background = fill, tint = h.fg)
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
                if (!state.folders) DropdownMenuItem(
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

    // scrolling the notes takes what is over them up
    val collapsing = scroll.header
    val again = rememberCoroutineScope()
    // under the folders, always one note per row
    val rows = state.layout == NotesLayout.List || state.folders
    val grid = scroll.grid(if (rows) NotesLayout.List else state.layout)
    BackHandler(enabled = state.canFold && !state.folders && !selecting) { onAction(NotesAction.FoldersShown(true)) }
    if (menu != null) TopOnNewChoice(Triple(scope, projectFilter, state.folders)) {
        collapsing.show()
        grid.scrollToItem(0)
    }
    // from cards to rows and back, the notes in sight stay in sight
    var shownLayout by remember { mutableStateOf(state.layout) }
    LaunchedEffect(state.layout) {
        if (state.layout != shownLayout) {
            grid.scrollToItem(scroll.grid(shownLayout).firstVisibleItemIndex)
            shownLayout = state.layout
        }
    }
    Box(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
    Column(Modifier.fillMaxSize().nestedScroll(collapsing.connection)) {
        // where it is, as a path, staying as the notes scroll
        PathBar(
            workspace,
            if (menu != null) crumbs(WorkspaceSection.Notes, sp, project, inbox)
            else crumbs(WorkspaceSection.Notes) + Crumb(if (templates) "templates" else "archive", PathTarget.Overview(WorkspaceSection.Notes), CrumbKind.Section),
        )
        Column {
            // what the page shows, in a line, and its buttons: they go up with the notes
            if (menu != null) Row(
                Modifier.collapsible(collapsing).fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (state.canFold && !state.folders) Pill(
                        onClick = { onAction(NotesAction.FoldersShown(true)) }, background = Ink.Chip, height = 36.dp, startPad = 10.dp, endPad = 14.dp,
                    ) {
                        Icon(AppIcons.Folder, null, tint = WorkspaceInk.NotesFolder, modifier = Modifier.size(18.dp))
                        Text("Folders", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        val filter = if (!filters.anyBesidesProject) null else state.appliedFilter?.name ?: filters.copy(project = null).suggestedName()
                        Text(
                            listOfNotNull(if (state.folders) (if (sp == null) "Spaces" else "Projects") else noteCount(count), filter).joinToString(" · "),
                            color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                if (!selecting) {
                    filtersButton()
                    moreButton()
                }
            }
            // in Notes the folders pick the space and the project; the archive and the templates have chips
            if (menu == null) Row(Modifier.padding(end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScopeChip("All", scope == null, null, h.strong, h.onStrong, h) { pickScope(null) }
                    state.spaces.forEach { s ->
                        SpaceScopeChip(s, scope == s.id, h) { pickScope(s.id) }
                    }
                }
                if (templates) {
                    RoundIconButton(AppIcons.Plus, "New template", { state.newTemplateSpace?.let(onCreateTemplate) }, iconSize = 22.dp, background = fill, tint = h.fg)
                    RoundIconButton(AppIcons.Close, "Close templates", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                } else if (!selecting) {
                    filtersButton()
                    RoundIconButton(AppIcons.Close, "Close the archive", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                }
            }
            if (menu == null && spaceProjects.isNotEmpty() && sp != null) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 24.dp, bottom = if (tagsHere.isEmpty()) HeaderSizes.chipsBottom else HeaderSizes.rowGap),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScopeChip("All projects", projectFilter == null, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(null) }
                    if (!templates) ScopeChip("No project", projectFilter == NO_PROJECT, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(NO_PROJECT) }
                    spaceProjects.forEach { p ->
                        ScopeChip(p.name, projectFilter == p.id.value, null, h.strong, h.onStrong, h, height = HeaderSizes.smallChip) { pickProject(p.id.value) }
                    }
                }
            }
            if (menu == null && tagsHere.isNotEmpty()) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 24.dp, bottom = HeaderSizes.chipsBottom - 4.dp),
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
        if (menu == null) Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))

        // only the cards in sight are made: a space with hundreds of notes opens as one with a few
        // as cards in two columns, or one note per row (⋯ → Show as list)
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (rows) 1 else 2),
            state = grid,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            // in Notes, room for the + under the last card
            contentPadding = PaddingValues(start = sideMargin, end = sideMargin, top = if (menu != null) 8.dp else 16.dp, bottom = if (menu != null) 96.dp else 16.dp),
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
                            "Nothing archived. A note you archive waits here, out of the way."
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
                    val date = n.createdAt?.let { noteDateLabel(it.atZone(LocalClock.current.zone).toLocalDate(), LocalToday.current) }
                    if (rows) NoteRow(n, space, selected, press, showSpace = sp == null, project = project, projectIcon = projectIcon, date = date) { openCard(n.id) }
                    else NoteCard(n, space, selected, press, showSpace = sp == null, project = project, projectIcon = projectIcon, date = date) { openCard(n.id) }
                }
            }
            if (state.folders) {
                items(
                    overviewFolders(WorkspaceSection.Notes, workspace.folders, sp?.id, null), key = { "folder " + it.key }, contentType = { "folder" },
                    span = { StaggeredGridItemSpan.FullLine },
                ) { f -> FolderCard(f, { workspace.onGo(f.target) }, Modifier.fillMaxWidth()) }
                if (count > 0) item(key = "recent", contentType = "head", span = StaggeredGridItemSpan.FullLine) {
                    Row(Modifier.padding(start = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.History, null, tint = WorkspaceInk.NotesFolder, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                        Text("Recent notes", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                        Pill(onClick = { onAction(NotesAction.FoldersShown(false)) }, background = Color.Transparent, height = 44.dp, startPad = 8.dp, endPad = 4.dp) {
                            Text("All ${noteCount(count)}", color = Ink.Muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            cards(state.shown)
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
        if (selecting) SelectionBar(state.selected.size, archive, onAction) else BottomNav(
            preferences = state.navigation,
            selected = NavTab.Notes,
            activeBg = sp?.container ?: Ink.NeutralContainer,
            activeFg = sp?.ink ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
            onAgain = {
                if (grid.canScrollBackward) again.launch { collapsing.show(); grid.animateScrollToItem(0) }
                else if (menu != null && sp != null) workspace.onGo(PathTarget.Overview(WorkspaceSection.Notes))
                else if (state.canFold && !state.folders) onAction(NotesAction.FoldersShown(true))
            },
        )
    }
    if (menu != null) {
        if (!selecting) AddButton(
            menu.onAdd,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = NavBarHeight + 17.dp),
        )
    }
    if (state.spaceDots && !selecting) SpaceRail(state.spaces, scope, { onAction(NotesAction.ScopePicked(it)) }, Modifier.align(Alignment.CenterEnd))
    if (sheet && !templates) NoteFiltersSheet(
        filters = filters, projects = spaceProjects, tags = tagsHere, space = sp,
        count = count, onChange = { onAction(NotesAction.FiltersChanged(it)) }, onDismiss = { sheet = false },
        saving = if (menu == null) null else FilterSaving(
            names = state.filterNames, already = state.appliedFilter != null,
            onSave = { onAction(NotesAction.FilterSaved(it)) },
            saved = state.savedFilters, applied = state.appliedFilter, onAction = onAction,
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
        Modifier.fillMaxWidth().background(Ink.Surface).navigationBarsPadding().height(NavBarHeight).padding(horizontal = 16.dp),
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
