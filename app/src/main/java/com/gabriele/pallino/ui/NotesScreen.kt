package com.gabriele.pallino.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.spaceOf
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.MAX_TAGS
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.filterTags
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.Proposed
import com.gabriele.pallino.logic.mergeNotes
import com.gabriele.pallino.logic.similarNotes
import com.gabriele.pallino.logic.continueLists
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.clearDone
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.noteFileName
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.noteMarkdown
import com.gabriele.pallino.logic.notePallino

/**
 * The notes and lists of a space, or of all of them, pinned first; with [archive], the archived ones instead (the
 * Archive, opened from its button here, left with [onBack]).
 */
@Composable
fun NotesScreen(
    store: AppStore,
    onNav: (NavTab) -> Unit,
    onOpenNote: (Note) -> Unit,
    archive: Boolean = false,
    onOpenArchive: () -> Unit = {},
    onBack: () -> Unit = {},
    templates: Boolean = false,
    onOpenTemplates: () -> Unit = {},
    onCreateTemplate: (SpaceId) -> Unit = {},
) {
    var templateScope by remember { mutableStateOf<SpaceId?>(null) }
    var templateTag by remember { mutableStateOf<String?>(null) }
    var templateProject by remember { mutableStateOf<String?>(null) }
    val sp = spaceOf(if (store.sharedSpaceNavigation) store.sharedSpaceScope else if (templates) templateScope else store.notesSpace)
    val scope = sp?.id // null: all spaces
    val h = sp?.header ?: NeutralHeader
    val main by animateColorAsState(h.bg, tween(300), label = "scope")
    val spaceProjects = if (scope != null) store.projectsIn(scope) else emptyList()
    val inScope = store.notes.filter {
        (if (templates) it.isTemplate else !it.isTemplate && it.archived == archive) && (scope == null || it.space == scope)
    }
    // Options don't disappear merely because another filter narrowed the results.
    val tagsHere = inScope.flatMap { it.filterTags().map(String::lowercase) }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val filters = store.noteFilters.keeping(spaceProjects.map { it.id.value }, tagsHere)
    var sheet by remember { mutableStateOf(false) }
    val projectFilter = if (templates) templateProject else filters.project
    val activeTag = if (templates) templateTag?.takeIf { it in tagsHere } else filters.tag
    fun pickProject(id: String?) {
        if (templates) templateProject = id else store.noteFilters = filters.copy(project = id)
    }
    fun pickTag(tag: String?) {
        if (templates) templateTag = tag else store.noteFilters = filters.copy(tag = tag)
    }
    fun pickScope(id: SpaceId?) {
        if (store.sharedSpaceNavigation) {
            templateProject = null
            templateTag = null
            store.selectSpaceScope(id)
            return
        }
        if (templates) {
            templateScope = id
            templateProject = null
            templateTag = null
        } else {
            if (scope != id) store.noteFilters = filters.forOtherSpace()
            store.notesSpace = id
        }
    }
    val visible = inScope.filter { n ->
        if (templates) (projectFilter == null || (n.projectId?.value ?: NO_PROJECT) == projectFilter) &&
            (activeTag == null || n.filterTags().any { it.equals(activeTag, true) }) else filters.matches(n)
    }
    // in the archive a pin doesn't count: it is kept for when the note comes back
    val pinned = if (archive || templates) emptyList() else visible.filter { it.pinned }
    val others = if (archive || templates) visible else visible.filter { !it.pinned }

    Box(Modifier.fillMaxSize().background(main)) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = if (store.sharedSpaceNavigation) 24.dp else 0.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (templates) "Templates" else if (archive) "Archive" else sp?.name ?: "All notes",
                        color = h.title, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp,
                    )
                    Text(
                        "${visible.size} " + (if (templates) { if (visible.size == 1) "template" else "templates" } else if (visible.size == 1) "note" else "notes") +
                            (if (archive) " archived" else "") +
                            (activeTag?.let { if (it.isEmpty()) " without tags" else " tagged #$it" } ?: ""),
                        color = h.fg, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp),
                    )
                }
                // a little lighter than the other buttons on a header, as the Filters one in Tasks
                val fill = if (Appearance.lowColour) h.fill else Color.White.copy(alpha = 0.2f)
                if (!templates) Box {
                    RoundIconButton(AppIcons.Filter, if (filters.any) "Filters (active)" else "Filters", { sheet = true },
                        iconSize = 24.dp, background = fill, tint = h.fg)
                    if (filters.any) Box(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 8.dp)
                        .size(10.dp).background(h.accent, CircleShape).border(2.dp, h.bg, CircleShape))
                }
                if (templates) {
                    RoundIconButton(AppIcons.Plus, "New template", { onCreateTemplate(scope ?: store.space) }, iconSize = 22.dp, background = fill, tint = h.fg)
                    RoundIconButton(AppIcons.Close, "Close templates", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                } else if (archive) {
                    RoundIconButton(AppIcons.Close, "Close the archive", onBack, iconSize = 22.dp, background = fill, tint = h.fg)
                } else {
                    RoundIconButton(AppIcons.Template, "Templates", onOpenTemplates, iconSize = 22.dp, background = fill, tint = h.fg)
                    val archived = store.notes.count { !it.isTemplate && it.archived }
                    RoundIconButton(
                        AppIcons.Archive, if (archived == 0) "Archive" else "Archive, $archived " + if (archived == 1) "note" else "notes",
                        onOpenArchive, iconSize = 22.dp, background = fill, tint = h.fg,
                    )
                }
            }
            if (!store.sharedSpaceNavigation) Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (tagsHere.isEmpty() && spaceProjects.isEmpty()) 24.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScopeChip("All", scope == null, null, NeutralHeader.strong, NeutralHeader.onStrong, h) { pickScope(null) }
                Spaces.forEach { s ->
                    SpaceScopeChip(s, scope == s.id, h) { pickScope(s.id) }
                }
            }
            if (spaceProjects.isNotEmpty() && sp != null) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = if (tagsHere.isEmpty()) 24.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScopeChip("All projects", projectFilter == null, null, h.strong, h.onStrong, h, height = 36.dp) { pickProject(null) }
                    if (!templates) ScopeChip("No project", projectFilter == NO_PROJECT, null, h.strong, h.onStrong, h, height = 36.dp) { pickProject(NO_PROJECT) }
                    spaceProjects.forEach { p ->
                        ScopeChip(p.name, projectFilter == p.id.value, null, h.strong, h.onStrong, h, height = 36.dp) { pickProject(p.id.value) }
                    }
                }
            }
            if (tagsHere.isNotEmpty()) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tagsHere.forEach { t ->
                        val on = activeTag == t
                        Pill(
                            onClick = { pickTag(if (on) null else t) },
                            background = if (on) h.strong else h.fill,
                            height = 36.dp,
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

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visible.isEmpty()) {
                Text(
                    when {
                        templates -> "No templates yet. Tap + to write a reusable Markdown note, or save a note as a template from its menu."
                        filters.any -> "Nothing here. Try changing the filters."
                        !archive -> "No notes here yet. Write one from Add."
                        store.notes.none { it.archived } ->
                            "Nothing archived. A note or a list you archive from its page waits here, out of the way."
                        else -> "Nothing archived here."
                    },
                    color = Ink.Muted, fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                )
            }
            if (pinned.isNotEmpty()) {
                Text("Pinned", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                NoteGrid(pinned, onOpenNote)
                Spacer(Modifier.height(4.dp))
            }
            if (others.isNotEmpty()) {
                if (pinned.isNotEmpty()) {
                    Text("Others", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                }
                NoteGrid(others, onOpenNote)
            }
        }

        BottomNav(
            preferences = store.navigation,
            selected = NavTab.Notes,
            activeBg = sp?.container ?: Ink.NeutralContainer,
            activeFg = sp?.ink ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (store.sharedSpaceNavigation) SpaceNavigationRail(scope, ::pickScope, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
    if (sheet && !templates) NoteFiltersSheet(
        filters = filters, projects = spaceProjects, tags = tagsHere, space = sp,
        count = visible.size, onChange = { store.noteFilters = it }, onDismiss = { sheet = false },
    )
    }
}

/**
 * One note on its space colour: read with tappable to-dos, or edit the Markdown. Leaving the editor moves the
 * note's #tags to the Tags section underneath. To-dos are just text; tasks can be attached to the note
 * ("Extract tasks" makes them from the text), and "Tasks from this note" opens Tasks filtered on it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDetailScreen(
    store: AppStore,
    noteId: NoteId,
    toaster: Toaster,
    onBack: () -> Unit,
    onOpenTasksForNote: (NoteId) -> Unit = {},
    onOpenNote: (NoteId) -> Unit = {},
    initialEditing: Boolean = false,
    onUseTemplate: (NoteId) -> Unit = {},
) {
    val note = store.notes.firstOrNull { it.id == noteId }
    if (note == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = spaceFor(note.space)
    val exporter = rememberExporter(toaster)
    var editing by remember(noteId) { mutableStateOf(false) }
    var moreMenu by remember(noteId) { mutableStateOf(false) }
    var projectMenu by remember(noteId) { mutableStateOf(false) }
    // tasks proposed by "Extract tasks", while the sheet is open
    var candidates by remember(noteId) { mutableStateOf<List<Proposed>?>(null) }
    val linkedCount = store.tasks.count { it.noteId == noteId }
    // the note to merge with, while the merge sheet is open
    var merging by remember(noteId) { mutableStateOf<Note?>(null) }
    var confirmDelete by remember(noteId) { mutableStateOf(false) }
    var titleFocused by remember(noteId) { mutableStateOf(false) }
    var bodyFocused by remember(noteId) { mutableStateOf(false) }
    var title by remember(noteId) { mutableStateOf(TextFieldValue(note.title, TextRange(note.title.length))) }
    var body by remember(noteId) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }
    // a list being edited: its items, one per row
    var listDraft by remember(noteId) { mutableStateOf<ListDraft?>(null) }
    val isList = note.type == NoteType.List

    fun save(t: String = title.text, b: String = body.text) {
        // a title left empty is taken from the text (or a list's items), as on Add
        store.updateNote(note.copy(title = t.ifBlank { autoTitle(note.type, b) }, body = b))
    }

    /** The list's text, after a change in its editor. */
    fun setBody(b: String) {
        body = TextFieldValue(b, TextRange(b.length))
        save(b = b)
    }

    fun startEditing() {
        title = TextFieldValue(note.title, TextRange(note.title.length))
        body = TextFieldValue(note.body, TextRange(note.body.length))
        listDraft = if (isList) ListDraft(note.body) else null
        editing = true
    }

    LaunchedEffect(noteId) { if (initialEditing) startEditing() }

    fun finishEditing() {
        editing = false
        listDraft = null
        store.commitNote(noteId)
    }

    // leaving the page while editing settles the note too
    val stillEditing by rememberUpdatedState(editing)
    DisposableEffect(noteId) { onDispose { if (stillEditing) store.commitNote(noteId) } }

    val h = c.header
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(h.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(AppIcons.Back, "Back", onBack, background = h.fill, tint = h.fg)
                Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Box(Modifier.size(8.dp).background(h.accent, RoundedCornerShape(4.dp)))
                    Text(c.name + if (note.isTemplate) " · Template" else if (note.archived) " · Archived" else "", color = h.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                // an archived note isn't pinned while it is in the archive (its pin waits for it)
                if (!note.archived && !note.isTemplate) {
                    RoundIconButton(
                        AppIcons.Pin,
                        if (note.pinned) "Unpin" else "Pin",
                        { store.updateNote(note.copy(pinned = !note.pinned)) },
                        background = if (note.pinned) h.strong else h.fill,
                        tint = if (note.pinned) h.onStrong else h.fg,
                    )
                }
                val what = if (note.isTemplate) "Template" else if (isList) "List" else "Note"
                if (!note.isTemplate) RoundIconButton(
                    AppIcons.Archive,
                    if (note.archived) "Unarchive" else "Archive",
                    {
                        if (editing) finishEditing()
                        if (note.archived) {
                            store.archiveNote(noteId, false)
                            toaster.show("$what back in Notes")
                        } else {
                            // out of the way: back to where it was opened from, with Undo
                            store.archiveNote(noteId)
                            toaster.show("$what archived", "Undo") { store.archiveNote(noteId, false) }
                            onBack()
                        }
                    },
                    background = if (note.archived) h.strong else h.fill,
                    tint = if (note.archived) h.onStrong else h.fg,
                )
                Box {
                    RoundIconButton(AppIcons.More, "More: export, delete", {
                        if (editing) finishEditing()
                        moreMenu = true
                    }, background = h.fill, tint = h.fg)
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
                        val current = { store.notes.firstOrNull { it.id == noteId } }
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
                                current()?.let { exporter.saveMarkdown(noteFileName(it, NoteFormat.Markdown), noteMarkdown(it)) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Save as Pallino note (.pallino)", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Export, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                current()?.let {
                                    exporter.savePallino(noteFileName(it, NoteFormat.Pallino), notePallino(it, store.tasks, store.project(it.projectId)?.name))
                                }
                            },
                        )
                        if (!note.isTemplate) DropdownMenuItem(
                            text = { Text("Save as template", color = Ink.Text) },
                            leadingIcon = { Icon(AppIcons.Template, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                moreMenu = false
                                store.saveNoteAsTemplate(noteId)?.let { template ->
                                    toaster.show("Template saved", "Open") { onOpenNote(template.id) }
                                }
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
                val titleStyle = TextStyle(color = h.fg, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp)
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
                                Text(autoTitle(note.type, body.text), style = titleStyle.copy(color = h.fg.copy(alpha = 0.5f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            inner()
                        }
                    },
                )
                if (!isList && titleFocused) NoteShortcuts(title) { title = it; save(t = it.text) }
                TitleRule(h.fg.copy(alpha = 0.28f))
                val draft = listDraft
                if (draft != null) {
                    ListEditor(draft, h, onChange = { setBody(it) }, modifier = Modifier.fillMaxWidth().weight(1f))
                } else {
                    BasicTextField(
                    value = body,
                    onValueChange = { body = continueLists(body, it); save(b = body.text) },
                    textStyle = TextStyle(color = h.fg, fontSize = 17.sp, lineHeight = 25.sp),
                    cursorBrush = SolidColor(h.fg),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.reachIntoMargin().fillMaxWidth().weight(1f).onFocusChanged { bodyFocused = it.isFocused }.semantics { contentDescription = if (note.isTemplate) "Template Markdown" else "Note Markdown" },
                    decorationBox = { inner ->
                        Box(Modifier.padding(start = WritingGutter)) {
                            if (body.text.isEmpty()) Text("Write freely. Markdown works here.", color = h.fg.copy(alpha = 0.8f), fontSize = 17.sp)
                            inner()
                        }
                    },
                    )
                    if (bodyFocused) NoteShortcuts(body, store.notes.filter { it.id != noteId }) { body = it; save(b = it.text) }
                }
            } else {
                Text(note.title, color = h.fg, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp)
                TitleRule(h.fg.copy(alpha = 0.28f))
                NotePreview(note.body, h, Modifier.weight(1f)) { line -> store.toggleTodo(noteId, line) }
            }

            // notes in the same space that look like this one, to open or merge
            if (!editing) {
                val similar = similarNotes(note, store.notes)
                if (similar.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Similar notes", color = h.fg.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        similar.forEach { (other, score) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(h.fill)
                                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(other.title, color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(
                                        "${(score * 100).toInt()}% similar" + if (other.archived) " · archived" else "",
                                        color = h.fg.copy(alpha = 0.8f), fontSize = 12.sp,
                                    )
                                }
                                Pill(onClick = { onOpenNote(other.id) }, background = Color.Transparent, height = 40.dp, startPad = 10.dp, endPad = 10.dp) {
                                    Text("Open", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Pill(onClick = { merging = other }, background = h.strong, height = 40.dp, startPad = 14.dp, endPad = 14.dp) {
                                    Text("Merge", color = h.onStrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // one row under the text, so the text keeps the room: project, tags and tasks on the left (it scrolls
            // sideways when they don't fit), Preview ↔ Edit on the right
            val notesProjects = store.projectsIn(note.space)
            // the note's tags live here, apart from the text; while editing, the ones just written show faded, those
            // that fit (three at most)
            val pendingTags = if (editing) noteTags(title.text + " " + body.text) else emptyList()
            val room = (MAX_TAGS - note.tags.size).coerceAtLeast(0)
            val shownTags = note.tags + pendingTags.filterNot { p -> note.tags.any { it.equals(p, true) } }.take(room)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chipsScroll = rememberScrollState()
                Row(
                    Modifier.weight(1f).fadeScrollEdges(chipsScroll).horizontalScroll(chipsScroll),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // a list being edited: ticks or dots, and the item's indent
                    listDraft?.let { d ->
                        val checks = d.style == ListStyle.Checks
                        RowChip(if (checks) AppIcons.Todo else AppIcons.Bullets, if (checks) "Checks" else "Bullets", h) {
                            d.style = if (checks) ListStyle.Bullets else ListStyle.Checks
                            setBody(d.body())
                        }
                        RowChip(AppIcons.Indent, "Indent", h) { d.focused?.let { d.indent(it); setBody(d.body()) } }
                        RowChip(AppIcons.Outdent, "Outdent", h) { d.focused?.let { d.outdent(it); setBody(d.body()) } }
                    }
                    // a list with ticked items: take them away, with Undo
                    if (!editing && isList) {
                        val stats = NoteStats(note.body)
                        if (stats.todos > stats.todosOpen) {
                            RowChip(AppIcons.Check, "Clear done", h) {
                                val before = note
                                store.updateNote(note.copy(body = clearDone(note.body)))
                                toaster.show("Done items cleared", "Undo") {
                                    store.updateNote(before)
                                    toaster.show("Put back")
                                }
                            }
                        }
                    }
                    // the project, if the space has any: one chip, changed from its menu
                    if (notesProjects.isNotEmpty()) {
                        val current = notesProjects.firstOrNull { it.id == note.projectId }
                        Box {
                            Pill(
                                onClick = { projectMenu = true },
                                background = h.fill,
                                height = 36.dp,
                                startPad = 12.dp,
                                endPad = 10.dp,
                                modifier = Modifier.semantics { contentDescription = "Project: ${current?.name ?: "none"}. Change" },
                            ) {
                                Icon(AppIcons.Folder, null, tint = h.fg, modifier = Modifier.size(16.dp))
                                Text(
                                    current?.name ?: "Project",
                                    color = h.fg.copy(alpha = if (current == null) 0.8f else 1f),
                                    fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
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
                                            store.updateNote(note.copy(projectId = p?.id))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    shownTags.forEach { t ->
                        val saved = note.tags.any { it.equals(t, true) }
                        Pill(
                            onClick = if (saved) ({ store.updateNote(note.copy(tags = note.tags.filterNot { it.equals(t, true) })) }) else null,
                            background = if (saved) h.fill else h.fg.copy(alpha = 0.12f),
                            height = 36.dp,
                            startPad = 12.dp,
                            endPad = if (saved) 8.dp else 12.dp,
                            modifier = Modifier.semantics { contentDescription = if (saved) "Remove tag $t" else "Tag $t, added when you finish editing" },
                        ) {
                            Text("#$t", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (saved) Icon(AppIcons.Close, null, tint = h.fg.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                        }
                    }
                    // Template to-dos become tasks only after creating a real note from the template.
                    if (!note.isTemplate) {
                        Pill(
                            onClick = {
                                if (editing) finishEditing()
                                candidates = store.note(noteId)?.let { extractTasks(it, store.tasks, store.placeNames) }
                            },
                            background = h.fill,
                            height = 36.dp,
                            startPad = 12.dp,
                            endPad = 14.dp,
                        ) {
                            Icon(AppIcons.Sparkle, null, tint = h.fg, modifier = Modifier.size(16.dp))
                            Text("Extract tasks", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                        if (linkedCount > 0) {
                            Pill(onClick = { onOpenTasksForNote(noteId) }, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                                Icon(AppIcons.ListCheck, null, tint = h.fg, modifier = Modifier.size(16.dp))
                                Text("$linkedCount " + (if (linkedCount == 1) "task" else "tasks"), color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }
                // Preview ↔ edit, the same switch as on Capture
                Pill(
                    onClick = { if (editing) finishEditing() else startEditing() },
                    background = h.strong,
                    height = 48.dp,
                    startPad = 14.dp,
                    endPad = 18.dp,
                ) {
                    Icon(if (editing) AppIcons.Eye else AppIcons.Edit, null, tint = h.onStrong, modifier = Modifier.size(20.dp))
                    Text(if (editing) "Preview" else "Edit", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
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
                        toaster.deleted(if (note.isTemplate) "Template deleted" else "Note deleted", store, store.deleteNote(note.id))
                        onBack()
                    }) { Text("Delete", color = Ink.Danger) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
        merging?.let { other ->
            MergeSheet(
                current = note,
                other = other,
                onDismiss = { merging = null },
                onMerge = { keepCurrent ->
                    merging = null
                    // Undo: the absorbed note back (with its tasks), and the kept one as it was
                    val keptBefore = if (keepCurrent) note else other
                    val kept = if (keepCurrent) store.mergeNotes(note.id, other.id) else store.mergeNotes(other.id, note.id)
                    val trashed = store.trash.firstOrNull()?.id
                    toaster.show("Merged into “${kept?.title}”", "Undo") {
                        if (store.restore(trashed)) {
                            store.updateNote(keptBefore)
                            toaster.show("Put back")
                        }
                    }
                    // keeping the other note: this one is gone, go to the one that stays
                    if (!keepCurrent && kept != null) onOpenNote(kept.id)
                },
            )
        }
        candidates?.let { list ->
            ExtractSheet(
                note = note,
                candidates = list,
                onDismiss = { candidates = null },
                onCreate = { picked ->
                    store.addProposed(list, picked, note.projectId)
                    candidates = null
                    toaster.show("${picked.size} " + (if (picked.size == 1) "task" else "tasks") + " attached to this note")
                },
            )
        }
    }
}

/** Choose which of two similar notes stays, see the result, merge. */
@Composable
private fun MergeSheet(current: Note, other: Note, onDismiss: () -> Unit, onMerge: (keepCurrent: Boolean) -> Unit) {
    var keepCurrent by remember(other.id) { mutableStateOf(true) }
    val keep = if (keepCurrent) current else other
    val merged = mergeNotes(keep, if (keepCurrent) other else current)
    val c = spaceFor(current.space)
    BackHandler(onBack = onDismiss)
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
                }
            }
            Text("Result", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .background(c.header.bg, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(merged.title, color = c.header.fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                TitleRule(c.header.fg.copy(alpha = 0.28f))
                NotePreview(merged.body, c.header, Modifier.heightIn(max = 200.dp)) {}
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

/** The tasks "Extract tasks" found, to pick before creating them. */
@Composable
private fun ExtractSheet(note: Note, candidates: List<Proposed>, onDismiss: () -> Unit, onCreate: (picked: List<Int>) -> Unit) {
    val c = spaceFor(note.space)
    var skipped by remember(candidates) { mutableStateOf(setOf<Int>()) }
    BackHandler(onBack = onDismiss)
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
            Text("Tasks from this note", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                (if (note.type == NoteType.List) "The open items; one under another becomes its subtask." else "Open to-dos and lines with a date or a priority; one under another becomes its subtask.") +
                    " Found on this phone; they’re attached to “${note.title}”.",
                color = Ink.Muted, fontSize = 14.sp, lineHeight = 19.sp,
            )
            if (candidates.isEmpty()) {
                Text(
                    "No new tasks here. Write a to-do, or a line like “call Luca tomorrow”.",
                    color = Ink.Text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                candidates.forEachIndexed { i, p ->
                    val t = p.task
                    val on = i !in skipped
                    Row(
                        Modifier
                            // a subtask, under its task
                            .padding(start = if (p.parent != null) 28.dp else 0.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) c.bg else Ink.Chip)
                            .toggleable(value = on, role = Role.Checkbox) { skipped = if (it) skipped - i else skipped + i }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(if (on) c.main else Color.Transparent, RoundedCornerShape(6.dp))
                                .border(2.dp, if (on) c.main else Ink.Faint, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = if (on) Ink.Text else Ink.Faint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            val meta = listOfNotNull(
                                whenLabel(t, LocalToday.current),
                                deadlineLabel(t)?.let { "by $it" },
                                if (t.prio < 4) prioMarks(t.prio) else null,
                            )
                            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = Ink.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            val n = candidates.size - skipped.size
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(onClick = onDismiss, background = Ink.Chip, height = 52.dp, modifier = Modifier.weight(1f)) {
                    Spacer(Modifier.weight(1f))
                    Text("Cancel", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
                if (n > 0) {
                    Pill(
                        onClick = { onCreate(candidates.indices.filter { it !in skipped }) },
                        background = c.main, height = 52.dp, modifier = Modifier.weight(1.4f),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Text("Create $n " + (if (n == 1) "task" else "tasks"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                    }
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
