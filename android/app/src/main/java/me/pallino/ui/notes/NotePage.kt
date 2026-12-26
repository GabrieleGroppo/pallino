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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import me.pallino.logic.notes.formatState
import me.pallino.logic.notes.formatText
import me.pallino.logic.notes.insertPhotoText
import me.pallino.logic.notes.mergeText
import me.pallino.logic.notes.noteHtml
import me.pallino.logic.notes.noteLists
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.withCaption
import me.pallino.logic.notes.withList
import me.pallino.logic.notes.withPictureWidth
import me.pallino.logic.notes.withoutPicture
import me.pallino.logic.notes.withoutRef
import me.pallino.ui.AppIcons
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
        makeTasks = viewModel::makeTasks, addLinkedTask = viewModel::addLinkedTask, addPicture = viewModel::addPicture, readPhoto = viewModel::readPhoto,
        onHistory = history?.let { { showingHistory = true } }, openedTask = openedTask,
    )
}

/**
 * A note: its text, and over it only the projects it is in, its lock and its menu. It is written in, its Markdown rendered
 * as it is typed: the bar over the keyboard has what a line can become, or "/" where there are keys to type it on, and an
 * item of a list is moved by its mark. Locked, it is only read.
 */
@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun NoteDetailScreen(
    state: NoteUiState,
    onAction: (NoteAction) -> Unit,
    toaster: Toaster,
    onBack: () -> Unit,
    initialEditing: Boolean = false,
    makeTasks: suspend (String, Int, Int) -> Unit = { _, _, _ -> },
    addLinkedTask: suspend (String) -> Boolean = { false },
    /** Keeps a picked picture and gives the line that shows it ("![](img/…)"), or null. */
    addPicture: suspend (String) -> String? = { null },
    /** The text of a picked photo, to write at the cursor, or null (the user has been told why). */
    readPhoto: suspend (String) -> String? = { null },
    /** The earlier texts Pallino Cloud keeps of the note; null where there are none to ask for. */
    onHistory: (() -> Unit)? = null,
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
    val shown = state.shown ?: note
    val startAt = state.cursor?.takeIf { it.item == null }?.offset
    var body by remember(noteId) {
        val at = startAt?.coerceIn(0, shown.body.length) ?: shown.body.length
        mutableStateOf(TextFieldValue(shown.body, TextRange(at)))
    }
    var showingTasks by rememberSaveable(noteId) { mutableStateOf(false) }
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
    // what the text was while it is written, for Undo and Redo
    val history = remember(noteId) { EditHistory() }
    // Keep the same field and scroll position across locking and unlocking. Follow saved checklist changes while locked.
    LaunchedEffect(shown.body) {
        if (!editing && body.text != shown.body) {
            history.joined(body.text, shown.body)
            body = body.copy(text = shown.body)
        }
    }
    // the last change made elsewhere that the text has taken in
    val joinedSeen = remember(noteId) { intArrayOf(0) }

    /** Writing starts from the text as the page has it. */
    fun startWriting() {
        state.joined.lastOrNull()?.let { joinedSeen[0] = it.nth }
        onAction(NoteAction.WritingStarted(stored = note.body, text = body.text))
    }

    /** What was changed elsewhere meanwhile goes in the text, the cursor where it is. */
    fun takeIn() {
        val late = state.joined.filter { it.nth > joinedSeen[0] }.ifEmpty { return }
        joinedSeen[0] = late.last().nth
        late.forEach { history.joined(it.from, it.to) }
        body = body.become(late.takenIn(body.text))
        onAction(NoteAction.Edited(body.text, joinedSeen[0]))
    }
    LaunchedEffect(noteId) { if (editing) startWriting() }
    // changed elsewhere while it is written here (the sync, another page): the text takes that in at the first pause. Not
    // between two keys: a text that isn't the one it wrote starts the keyboard again, and the key on its way is lost
    LaunchedEffect(state.joined) {
        if (!editing || state.joined.none { it.nth > joinedSeen[0] }) return@LaunchedEffect
        snapshotFlow { body.text }.debounce(TYPING_PAUSE_MS).first()
        if (editing) takeIn()
    }

    /** The text as it is now, by typing or as a step of its own ([step]: a command, a picture), and saved. */
    fun write(next: TextFieldValue, step: Boolean = false) {
        history.changed(body, next, step)
        body = next
        onAction(NoteAction.Edited(next.text, joinedSeen[0]))
    }

    /** The text a step of Undo or Redo was, and saved. */
    fun back(to: TextFieldValue?) {
        body = to ?: return
        onAction(NoteAction.Edited(to.text, joinedSeen[0]))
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
        val without = body.text
        // put back among what was written since, here or elsewhere
        messages?.show("Deleted", "Undo") { write(body.become(mergeText(without, body.text, before.text)), step = true) }
    }

    // a task is opened over the note, which stays where it is: the sheet is the one of the tasks' list (openedTask)
    val appTasks = LocalNoteTasks.current
    // A legacy block may also belong to this note. Only tapping the block itself can remove its line.
    var openedBlock by rememberSaveable(noteId) { mutableStateOf<String?>(null) }
    val noteTasks = remember(noteId, appTasks) {
        appTasks?.opening { id ->
            openedBlock = id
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
        val last = if (before.selection.collapsed) before.selection.max else before.selection.max - 1
        val to = LiveMarkdown.lineOf(before.text, last)
        makingTasks = true
        scope.launch {
            try { makeTasks(before.text, from, to) } finally { makingTasks = false }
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

    fun settle() {
        if (!editing) return
        takeIn()
        onAction(NoteAction.FinishedEditing)
    }

    fun lock(locked: Boolean) {
        focusManager.clearFocus()
        settle()
        pictures.at = null
        editing = !locked
        if (editing) startWriting()
        onAction(NoteAction.ModeChanged(NoteMode(locked)))
    }

    // where the cursor is while writing, kept to go on from there next time
    LaunchedEffect(noteId) {
        snapshotFlow { if (editing && bodyFocused) NoteCursor(body.selection.end) else null }.filterNotNull().distinctUntilChanged().collect {
            onAction(NoteAction.CursorMoved(it))
        }
    }

    // leaving the page while editing settles the note too
    val stillEditing by rememberUpdatedState(editing)
    DisposableEffect(noteId) { onDispose { if (stillEditing) onAction(NoteAction.FinishedEditing) } }

    /** What the menu has, for the note as it is when it opens. */
    fun menu(): List<NoteMenuItem> = listOfNotNull(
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
        // nothing is archived any more, but one that was can come back among the others
        NoteMenuItem("Take out of the archive", AppIcons.Archive, apart = true) { onAction(NoteAction.Archive(false)) }.takeIf { note.archived },
        // with Undo, and in the trash for a while
        NoteMenuItem("Delete", AppIcons.Trash, danger = true, apart = !note.archived) {
            onAction(NoteAction.Delete)
            onBack()
        },
    )

    Box(Modifier.fillMaxSize().background(h.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            NoteTop(
                c, state.spaces, state.projects, state.project, note.archived, locked = !editing, ::menu, onBack,
                onSpace = { settle(); onAction(NoteAction.SpacePicked(it)) }, onProject = { settle(); onAction(NoteAction.ProjectPicked(it)) }, onNewProject = { naming = true },
                onLock = { lock(editing) },
                onMenu = ::settle,
                openTasks = state.linkedTasks.count { !it.done },
                onTasks = if (note.isTemplate) null else ({
                    focusManager.clearFocus()
                    settle()
                    showingTasks = true
                }),
            )
            Column(
                // the note goes on to the bottom of the screen, under the system's bar
                Modifier.fillMaxWidth().weight(1f).then(if (writing) Modifier else Modifier.imePadding()).padding(start = 20.dp, end = 20.dp, top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompositionLocalProvider(LocalNoteTasks provides noteTasks) {
                    NoteWritingField(
                        value = body,
                        onValueChange = { if (editing) write(noteTextTyped(body, it)) else body = it },
                        readOnly = !editing,
                        onLockedTodo = { onAction(NoteAction.TodoToggled(it)) },
                        textStyle = NoteText.body.copy(color = h.fg),
                        cursor = h.fg,
                        placeholder = if (keys) "Write freely, or / for a title, a list, a to-do" else "Write freely",
                        placeholderColor = Ink.Muted,
                        description = "Note",
                        current = { body },
                        modifier = Modifier.weight(1f),
                        focusRequester = bodyFocus,
                        onFocusChanged = { bodyFocused = it },
                        markdown = MarkdownInk(h.fg, h.bg),
                        embeds = remember(h, state.pictures) { EmbedActions(h, pictures, { at, width -> rewrite(withPictureWidth(body.text, at, width), at) }, state.pictures) },
                        onFormat = if (editing) ::format else null,
                        startAt = startAt,
                    )
                }
                LaunchedEffect(noteId) {
                    if (initialEditing && editing && (startAt != null || body.text.isEmpty())) bodyFocus.requestFocus()
                }
                if (editing && keys && bodyFocused) SlashMenu(
                    body,
                    listOfNotNull(
                        SlashAction("Task", AppIcons.TaskCircle, "make attività compito", ::makeTask).takeIf { !note.isTemplate },
                        SlashAction("Picture", AppIcons.Picture, "image photo immagine foto") { pickPicture.launch(aPicture) },
                        SlashAction("Text from a photo", AppIcons.PhotoText, "scan testo da foto") { if (!readingPhoto) pickPhotoText.launch(aPicture) },
                    ),
                ) { write(it, step = true) }
            }
            // held to the keyboard, under the text and never over it; with none there is only the text
            if (writing) Column(Modifier.fillMaxWidth().background(h.bg).imePadding().navigationBarsPadding()) {
                val place = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)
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
        if (showingTasks) LinkedTasksSheet(
            state.linkedTasks, h, addLinkedTask,
            onOpen = {
                showingTasks = false
                openedBlock = null
                appTasks?.open?.invoke(it.id.value)
            },
            onDismiss = { showingTasks = false },
        )
        if (state.extracting || state.extractionProblem != null || state.candidates != null) ExtractSheet(state, c, onAction)
        CaptionPanel(captioning, h) { picture, words ->
            captioning = null
            rewrite(withCaption(body.text, picture.start, words), picture.start)
        }
        ListPanel(ordering, h, ::ordered)
        openedTask { t ->
            if (openedBlock != t.id.value) {
                onAction(NoteAction.DetachTask(t.id))
            } else {
                val before = body
                val next = withoutRef(before.text, t.id)
                if (next != before.text) {
                    write(TextFieldValue(next, TextRange(before.selection.start.coerceAtMost(next.length))), step = true)
                    messages?.show("Taken off the note", "Undo") { write(before, step = true) }
                }
            }
        }
    }
}

/** How long nothing is typed before the text being written takes in what was changed elsewhere. */
internal const val TYPING_PAUSE_MS = 500L
