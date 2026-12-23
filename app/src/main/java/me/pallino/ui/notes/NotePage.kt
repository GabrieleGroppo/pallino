package me.pallino.ui.notes

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Task
import me.pallino.data.notes.NoteCursor
import me.pallino.data.notes.NoteMode
import me.pallino.logic.noteMarkdown
import me.pallino.logic.notes.FormatCommand
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.NoteList
import me.pallino.logic.notes.PictureLine
import me.pallino.logic.notes.dayOfNote
import me.pallino.logic.notes.formatState
import me.pallino.logic.notes.formatText
import me.pallino.logic.notes.insertPhotoText
import me.pallino.logic.notes.noteHtml
import me.pallino.logic.notes.noteLists
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.taskRefOf
import me.pallino.logic.notes.withCaption
import me.pallino.logic.notes.withList
import me.pallino.logic.notes.withPictureWidth
import me.pallino.logic.notes.withoutPicture
import me.pallino.logic.notes.withoutRef
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.Toaster
import me.pallino.ui.common.EntryScope
import me.pallino.ui.common.LocalMessages
import me.pallino.ui.rememberExporter
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.header
import me.pallino.ui.theme.ink

/** A note's page, with its own [NoteViewModel] while it is open ([EntryScope]). */
@Composable
fun NoteRoute(
    factory: ViewModelProvider.Factory,
    noteId: NoteId,
    toaster: Toaster,
    onBack: () -> Unit,
    initialEditing: Boolean = false,
    /** The note's history on Pallino Cloud, when the server keeps it. */
    history: ViewModelProvider.Factory? = null,
    /** A note made from the template shown. */
    onUseTemplate: (NoteId) -> Unit = {},
    /** The task tapped in it, over the note, with what takes it off the note. */
    openedTask: @Composable (takeOff: (Task) -> Unit) -> Unit = {},
) = EntryScope("note:${noteId.value}") {
    val viewModel: NoteViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showingHistory by remember { mutableStateOf(false) }
    if (showingHistory && history != null) NoteHistoryRoute(history, "history:${noteId.value}") { showingHistory = false }
    DisposableEffect(viewModel) { onDispose { viewModel.dismissExtraction() } }
    // out of sight, the app can be closed by Android: what is written is saved now, not after the pause
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAction(NoteAction.SaveNow) }
    NoteDetailScreen(
        state, viewModel::onAction, toaster, onBack, initialEditing,
        makeTasks = viewModel::makeTasks, addPicture = viewModel::addPicture, readPhoto = viewModel::readPhoto,
        onHistory = history?.let { { showingHistory = true } }, onUseTemplate = { onUseTemplate(noteId) }, openedTask = openedTask,
    )
}

/**
 * A note: its text, and over it only the projects it is in, its lock and its menu. It is written in, its Markdown rendered
 * as it is typed: the bar over the keyboard has what a line can become, or "/" where there are keys to type it on, and an
 * item of a list is moved by its mark. Locked, it is only read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDetailScreen(
    state: NoteUiState,
    onAction: (NoteAction) -> Unit,
    toaster: Toaster,
    onBack: () -> Unit,
    initialEditing: Boolean = false,
    /**
     * Tasks made from lines of the text being written (its first and last line): the text with those lines as tasks,
     * or null when none could be one.
     */
    makeTasks: suspend (String, Int, Int) -> String? = { _, _, _ -> null },
    /** Keeps a picked picture and gives the line that shows it ("![](img/…)"), or null. */
    addPicture: suspend (String) -> String? = { null },
    /** The text of a picked photo, to write at the cursor, or null (the user has been told why). */
    readPhoto: suspend (String) -> String? = { null },
    /** The earlier texts Pallino Cloud keeps of the note; null where there are none to ask for. */
    onHistory: (() -> Unit)? = null,
    onUseTemplate: () -> Unit = {},
    openedTask: @Composable (takeOff: (Task) -> Unit) -> Unit = {},
) {
    if (state.isLoading) return
    val note = state.note
    val c = state.space
    if (note == null || c == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    // whether it is locked: read from the phone a moment after
    val mode = state.mode ?: return
    val noteId = note.id
    val exporter = rememberExporter(toaster)
    val printer = rememberNotePrinter()
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val h = c.header.copy(bg = Ink.Surface)
    // saved, as the page outlasts the screen when the phone turns: writing goes on after it
    var editing by rememberSaveable(noteId) { mutableStateOf(initialEditing || !mode.locked) }
    var naming by remember(noteId) { mutableStateOf(false) }
    var bodyFocused by remember(noteId) { mutableStateOf(false) }
    var body by remember(noteId) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }
    val bodyFocus = remember(noteId) { FocusRequester() }
    // the picture whose words are being written, and the lists being put in order, each in a panel from the top
    var captioning by remember(noteId) { mutableStateOf<PictureLine?>(null) }
    var ordering by remember(noteId) { mutableStateOf<List<NoteList>?>(null) }
    // the picture selected in the text, which has a bar while it is
    val pictures = remember(noteId) { PictureSelection() }
    // the keyboard put down ends the writing: the text is all rendered
    val focusManager = LocalFocusManager.current
    val imeUp = WindowInsets.isImeVisible
    var imeWasUp by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(imeUp) {
        if (imeWasUp && !imeUp && bodyFocused) focusManager.clearFocus()
        imeWasUp = imeUp
    }
    // something is being written, or a picture held: what it can be made is over the keyboard
    val writing = editing && (bodyFocused || pictures.at != null)
    // "/" is out of the way on a phone's keyboard: only with keys
    val keys = LocalConfiguration.current.let { it.keyboard == Configuration.KEYBOARD_QWERTY && it.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES }
    // unlocked, the cursor goes back where it was left: the text takes the focus there, and scrolls to it (never written in,
    // it stays on what is being read; empty, there is nothing to do but write)
    var restoring by remember(noteId) { mutableStateOf(false) }
    // where the cursor was while writing this time; the note read starts from its line
    var writtenAt by remember(noteId) { mutableStateOf<NoteCursor?>(null) }
    var readFrom by remember(noteId) { mutableStateOf<Int?>(null) }
    // tags kept apart from the text by older versions are shown, and edited, in it
    val shown = state.shown ?: note
    // what the text was while it is written, for Undo and Redo
    val history = remember(noteId) { EditHistory() }

    /** The text as it is now, by typing or as a step of its own ([step]: a command, a picture), and saved. */
    fun write(next: TextFieldValue, step: Boolean = false) {
        history.changed(body, next, step)
        body = next
        onAction(NoteAction.Edited(next.text))
    }

    /** The text a step of Undo or Redo was, and saved. */
    fun back(to: TextFieldValue?) {
        body = to ?: return
        onAction(NoteAction.Edited(to.text))
    }

    /** [text], changed from place [from] on: one step to undo; the cursor stays by the words it was by. */
    fun rewrite(text: String, from: Int) {
        val delta = text.length - body.text.length
        fun moved(i: Int) = (if (i > from) maxOf(from, i + delta) else i).coerceIn(0, text.length)
        write(TextFieldValue(text, TextRange(moved(body.selection.start), moved(body.selection.end))), step = true)
    }

    fun ordered(lists: List<ListEdited>) {
        ordering = null
        // the text changed under the panel: the lists are not where they were
        if (lists.any { it.list.end > body.text.length || body.text.substring(it.list.start, it.list.end) != it.list.lines.joinToString("\n") }) return
        val text = lists.asReversed().fold(body.text) { t, l -> withList(t, l.list, l.items, l.doneLast) }
        if (text != body.text) write(TextFieldValue(text, TextRange(body.selection.end.coerceAtMost(text.length))), step = true)
    }

    fun deletePicture(at: Int) {
        val before = body
        rewrite(withoutPicture(before.text, at), at)
        messages?.show("Deleted", "Undo") { write(before, step = true) }
    }

    // a task is opened over the note, which stays where it is: the sheet is the one of the tasks' list (openedTask)
    val appTasks = LocalNoteTasks.current
    val noteTasks = remember(appTasks) {
        appTasks?.opening { id ->
            focusManager.clearFocus()
            if (appTasks.tasks[id] != null) appTasks.open(id) else toaster.show("That task isn’t here any more")
        }
    }
    var makingTasks by remember(noteId) { mutableStateOf(false) }

    /** The cursor's line, or the lines selected, made tasks. */
    fun makeTask() {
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

    /** [command] where the cursor is in the text, which has the focus then. */
    fun format(command: FormatCommand) {
        val done = formatText(body.text, body.selection.min, body.selection.max, command)
        write(TextFieldValue(done.text, TextRange(done.start, done.end)), step = true)
        runCatching { bodyFocus.requestFocus() }
    }
    // a picture from the system's picker (no permission needed), on its own line where the cursor is
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val line = addPicture(uri.toString())
            if (line == null) toaster.show("Couldn’t read that picture") else format(FormatCommand.Insert(line))
        }
    }
    val aPicture = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    // the text of a photo from the system's picker, on lines of its own where the cursor is; the photo isn't kept
    var readingPhoto by remember(noteId) { mutableStateOf(false) }
    val pickPhotoText = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !readingPhoto) scope.launch {
            readingPhoto = true
            toaster.show("Reading the photo…")
            val read = try { readPhoto(uri.toString()) } finally { readingPhoto = false }
            if (read != null) {
                val e = insertPhotoText(body.text, body.selection.min, body.selection.max, read)
                write(TextFieldValue(e.text, TextRange(e.cursor)), step = true)
            }
        }
    }

    fun startEditing(focus: Boolean = false) {
        val b = shown.body
        // where the cursor was left, else at the end (one left in a list of earlier versions isn't in the text)
        val at = state.cursor?.takeIf { it.item == null }?.offset?.coerceIn(0, b.length)
        body = TextFieldValue(b, TextRange(at ?: b.length))
        restoring = focus && (at != null || b.isEmpty())
        writtenAt = null
        history.clear()
        editing = true
    }

    LaunchedEffect(noteId) { if (editing) startEditing(focus = initialEditing) }

    /** What is written settled (its #tags, its &project), the page staying as it is: before a menu or an action. */
    fun settle() {
        if (!editing) return
        writtenAt?.let { readFrom = cursorLine(body.text, it) }
        onAction(NoteAction.FinishedEditing)
    }

    /** Locked, the note is only read: nothing written by a tap that meant to scroll. Kept for the next time. */
    fun lock(locked: Boolean) {
        settle()
        if (locked) {
            editing = false
            pictures.at = null
        } else startEditing(focus = true)
        onAction(NoteAction.ModeChanged(NoteMode(locked)))
    }

    // where the cursor is while writing, kept to go on from there next time
    LaunchedEffect(noteId) {
        snapshotFlow { if (editing && bodyFocused) NoteCursor(body.selection.end) else null }.filterNotNull().distinctUntilChanged().collect {
            writtenAt = it
            onAction(NoteAction.CursorMoved(it))
        }
    }

    // leaving the page while editing settles the note too
    val stillEditing by rememberUpdatedState(editing)
    DisposableEffect(noteId) { onDispose { if (stillEditing) onAction(NoteAction.FinishedEditing) } }

    // a project taken away takes its "#" out of the text being written too
    val changedBody by rememberUpdatedState(shown.body)
    fun inProject(action: NoteAction) {
        val before = changedBody
        onAction(action)
        scope.launch { withTimeoutOrNull(PROJECT_WAIT_MS) { snapshotFlow { changedBody }.first { it != before && it != body.text } }?.let { rewrite(it, 0) } }
    }

    /** What the menu has, for the note as it is when it opens. */
    fun menu(): List<NoteMenuItem> = listOfNotNull(
        NoteMenuItem("New note from it", AppIcons.Plus, run = onUseTemplate).takeIf { note.isTemplate },
        (if (editing) noteLists(body.text).filter { it.items.size > 1 } else emptyList()).takeIf { it.isNotEmpty() }?.let { lists ->
            NoteMenuItem("Order the lists", AppIcons.Grip) {
                focusManager.clearFocus()
                ordering = lists
            }
        },
        NoteMenuItem("Find tasks in it", AppIcons.Sparkle) { onAction(NoteAction.ExtractTasks) }.takeIf { !note.isTemplate },
        NoteMenuItem("Share", AppIcons.Export, apart = true) { exporter.share(note.title, noteMarkdown(note) { id -> noteTasks?.doneOf(id.value) }) },
        NoteMenuItem("Print or PDF", AppIcons.NoteDoc) {
            // the page is made off the main thread: a long note takes a while to read
            scope.launch { printer(note.title, withContext(Dispatchers.Default) { noteHtml(note) }) }
        },
        onHistory?.let { NoteMenuItem("History", AppIcons.History, run = it) },
        NoteMenuItem(if (note.archived) "Take out of the archive" else "Archive", AppIcons.Archive, apart = true) {
            onAction(NoteAction.Archive(!note.archived))
            // out of the way: back to where it was opened from, with Undo
            if (!note.archived) onBack()
        }.takeIf { !note.isTemplate },
        // with Undo, and in the trash for a while
        NoteMenuItem("Delete", AppIcons.Trash, danger = true, apart = note.isTemplate) {
            onAction(NoteAction.Delete)
            onBack()
        },
    )

    Box(Modifier.fillMaxSize().background(h.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            NoteTop(
                c, state.projects, state.inProjects, note.archived, locked = !editing, ::menu, onBack,
                onProject = { settle(); inProject(NoteAction.ProjectToggled(it)) }, onNewProject = { naming = true },
                onLock = { lock(editing) },
                onMenu = ::settle,
            )
            // the note of a day has it over its text, as a page of a diary
            if (dayOfNote(note.title) != null) {
                Text(
                    noteName(note.title, LocalToday.current), color = c.ink, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp).semantics { heading() },
                )
            }
            Column(
                // the note goes on to the bottom of the screen, under the system's bar
                Modifier.fillMaxWidth().weight(1f).then(if (writing) Modifier else Modifier.imePadding()).padding(start = 20.dp, end = 20.dp, top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (editing) {
                    CompositionLocalProvider(LocalNoteTasks provides noteTasks) {
                        NoteWritingField(
                            value = body,
                            onValueChange = { write(noteTextTyped(body, it)) },
                            textStyle = NoteText.body.copy(color = h.fg),
                            cursor = h.fg,
                            placeholder = if (keys) "Write freely, or / for a title, a list, a to-do" else "Write freely",
                            placeholderColor = Ink.Muted,
                            description = "Note",
                            modifier = Modifier.weight(1f),
                            focusRequester = bodyFocus,
                            onFocusChanged = { bodyFocused = it },
                            markdown = MarkdownInk(h.fg, h.bg),
                            embeds = remember(h, state.pictures) { EmbedActions(h, pictures, { at, width -> rewrite(withPictureWidth(body.text, at, width), at) }, state.pictures) },
                            onFormat = ::format,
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
                    if (keys && bodyFocused) SlashMenu(
                        body,
                        listOfNotNull(
                            SlashAction("Task", AppIcons.TaskCircle, "make attività compito", ::makeTask).takeIf { !note.isTemplate },
                            SlashAction("Picture", AppIcons.Picture, "image photo immagine foto") { pickPicture.launch(aPicture) },
                            SlashAction("Text from a photo", AppIcons.PhotoText, "scan testo da foto") { if (!readingPhoto) pickPhotoText.launch(aPicture) },
                        ),
                    ) { write(it, step = true) }
                } else CompositionLocalProvider(LocalNoteTasks provides noteTasks) {
                    NotePreview(
                        shown.body, h, Modifier.weight(1f), pictures = state.pictures,
                        // from where the cursor was: written in just now, or left last time
                        startLine = readFrom ?: state.cursor?.let { cursorLine(shown.body, it) },
                    ) { line -> onAction(NoteAction.TodoToggled(line)) }
                }
            }
            // held to the keyboard, under the text and never over it; with none there is only the text
            if (writing) Column(Modifier.fillMaxWidth().background(h.bg).imePadding().navigationBarsPadding()) {
                HorizontalDivider(color = Ink.Line)
                val place = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                if (pictures.at != null) PictureBar(
                    body.text, pictures, h, onWidth = { at, width -> rewrite(withPictureWidth(body.text, at, width), at) }, onDelete = ::deletePicture, place,
                    onCaption = { at -> captioning = pictureLineAt(body.text, at) },
                ) else FormatBar(
                    remember(body.text, body.selection) { formatState(body.text, body.selection.min, body.selection.max) }, h, ::format,
                    canUndo = history.canUndo, canRedo = history.canRedo, onUndo = { back(history.undo(body)) }, onRedo = { back(history.redo(body)) },
                    onPicture = { pickPicture.launch(aPicture) }, place,
                    onPhotoText = { if (!readingPhoto) pickPhotoText.launch(aPicture) }, readingPhoto = readingPhoto,
                    onTask = if (note.isTemplate) null else ::makeTask,
                )
            }
        }

        if (naming) ProjectNameDialog({ naming = false }) {
            naming = false
            settle()
            onAction(NoteAction.ProjectNamed(it))
        }
        if (state.extracting || state.extractionProblem != null || state.candidates != null) ExtractSheet(state, c, onAction)
        CaptionPanel(captioning, h) { picture, words ->
            captioning = null
            rewrite(withCaption(body.text, picture.start, words), picture.start)
        }
        ListPanel(ordering, h, ::ordered)
        openedTask { t ->
            val before = body
            val next = withoutRef(before.text, t.id)
            if (next != before.text) {
                write(TextFieldValue(next, TextRange(before.selection.start.coerceAtMost(next.length))), step = true)
                messages?.show("Taken off the note", "Undo") { write(before, step = true) }
            }
        }
    }
}

/** How long the text changed by a project taken away is waited for. */
private const val PROJECT_WAIT_MS = 2_000L
