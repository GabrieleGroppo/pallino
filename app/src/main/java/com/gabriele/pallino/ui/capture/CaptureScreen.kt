package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.projects.MAX_PROJECTS
import com.gabriele.pallino.ui.spaces.PROJECTS_FULL
import com.gabriele.pallino.ui.spaces.SpaceDots
import com.gabriele.pallino.ui.spaces.spaceDotsPlace
import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.ui.*
import com.gabriele.pallino.ui.theme.*
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.ui.bookmarks.BookmarkComposer
import android.Manifest
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.runtime.rememberCoroutineScope
import com.gabriele.pallino.logic.notes.insertPhotoText
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.core.content.ContextCompat
import com.gabriele.pallino.logic.appendSpoken
import com.gabriele.pallino.logic.fromSpeech
import com.gabriele.pallino.logic.spokenTasks
import com.gabriele.pallino.voice.VoiceInput
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.personSuggestions
import com.gabriele.pallino.logic.dropEmptyToken
import com.gabriele.pallino.logic.personTokenAtCursor
import com.gabriele.pallino.logic.projectTokenAtCursor
import com.gabriele.pallino.logic.startToken
import com.gabriele.pallino.logic.tagTokenAtCursor
import com.gabriele.pallino.logic.projectSlug
import com.gabriele.pallino.logic.projectNameFrom
import com.gabriele.pallino.logic.placeAtCursor
import com.gabriele.pallino.logic.inReminderAtCursor
import com.gabriele.pallino.logic.reminderLabel
import com.gabriele.pallino.logic.reminderSuggestions
import com.gabriele.pallino.logic.reminderTokenAtCursor
import com.gabriele.pallino.logic.reminderTyped
import com.gabriele.pallino.logic.projectKey
import com.gabriele.pallino.data.Project
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.gabriele.pallino.ui.common.HoldPageGestures
import com.gabriele.pallino.data.Space
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.buildNote
import com.gabriele.pallino.ui.notes.noteTextTyped
import com.gabriele.pallino.ui.notes.NotePreview
import com.gabriele.pallino.ui.notes.NoteText
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.toggleTodoLine
import com.gabriele.pallino.logic.notes.startLine
import androidx.compose.foundation.layout.RowScope
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.durationSuggestions
import com.gabriele.pallino.logic.tasks.durationToken
import com.gabriele.pallino.logic.tasks.durationTokenAtCursor
import com.gabriele.pallino.logic.tasks.parseDuration
import com.gabriele.pallino.ui.notes.ListEditor
import com.gabriele.pallino.ui.notes.ListDraft
import com.gabriele.pallino.ui.notes.EditHistory
import com.gabriele.pallino.ui.notes.EditorBar
import com.gabriele.pallino.ui.notes.FormatBar
import com.gabriele.pallino.ui.notes.Group
import com.gabriele.pallino.ui.notes.NoteWritingField
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.ui.notes.ListTitleField
import com.gabriele.pallino.ui.notes.TitleRule
import com.gabriele.pallino.logic.notes.FormatCommand
import com.gabriele.pallino.logic.notes.formatState
import com.gabriele.pallino.logic.notes.formatText

// compiled once, not at every call
private val LEADING_HEADING = Regex("^#\\s+(.+)")
private val LINE_MARKS = Regex("^[\\s>#*-]*(\\[[ xX]]\\s*)?")

/** How long the calendar or the clock, asked for while the keyboard is up, waits for it to be down, at most. */
private const val KEYBOARD_DOWN_MS = 600L


/**
 * What is being written on Capture; [CaptureViewModel] keeps it, so it survives a trip to Search or Tasks, and the
 * screen being built again when the phone turns or the system's theme changes.
 */
class CaptureState {
    /** A note or a list (see [isList]); otherwise a task. */
    var isNote by mutableStateOf(false)
    /** With [isNote]: a list (a note of type List) instead of text. */
    var isList by mutableStateOf(false)
    var isBookmark by mutableStateOf(false)
    var bookmarkUrl by mutableStateOf(TextFieldValue(""))
    /** The list being written in List mode, under its [title]. */
    var list by mutableStateOf(ListDraft())
    /** The list's title; left empty, the list takes one from its items (listTitleFrom). A note has none. */
    var title by mutableStateOf(TextFieldValue(""))
    /** What the task and the note's text were, for Undo and Redo on the bar over the keyboard, as on a note's page. */
    internal val taskHistory = EditHistory()
    internal val bodyHistory = EditHistory()
    private var taskText by mutableStateOf(TextFieldValue(""))
    private var noteText by mutableStateOf(TextFieldValue(""))
    /** The task. Set from here (a shortcut's sheet, the voice) it is a step of Undo of its own; typing is [type]. */
    var text: TextFieldValue
        get() = taskText
        set(v) {
            taskHistory.changed(taskText, v, step = true)
            taskText = v
        }
    /**
     * The note's text (a bookmark's notes). It has no title: the note's name is taken from it when it is saved, and
     * changed from the note's menu. Set from here it is a step of Undo of its own; typing is [type].
     */
    var body: TextFieldValue
        get() = noteText
        set(v) {
            bodyHistory.changed(noteText, v, step = true)
            noteText = v
        }

    /** Typed in the task, or in the note's text ([note]): Undo takes typing back a pause at a time. */
    fun type(v: TextFieldValue, note: Boolean) {
        if (note) {
            bodyHistory.changed(noteText, v)
            noteText = v
        } else {
            taskHistory.changed(taskText, v)
            taskText = v
        }
    }

    /** Undo ([back]) or Redo in the task, or in the note's text ([note]). */
    fun undo(note: Boolean, back: Boolean) {
        val history = if (note) bodyHistory else taskHistory
        val now = if (note) noteText else taskText
        val to = (if (back) history.undo(now) else history.redo(now)) ?: return
        if (note) noteText = to else taskText = to
    }
    var preview by mutableStateOf(false)
    var listening by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var holding by mutableStateOf(false)
    /** What the microphone has heard so far, while listening. */
    var heard by mutableStateOf("")
    /** Listening is over, and the last words are being recognised. */
    var transcribing by mutableStateOf(false)
    /** Project for what is being written; ignored if it isn't in the current space. */
    var projectId by mutableStateOf<ProjectId?>(null)
    /** The quick toggles above the navigation bar were pulled up: all of them show, not just the first row. */
    var moreTiles by mutableStateOf(false)
    /** Add was opened to write a task at once (the New task shortcut or widget): its field takes the focus. */
    var writeNow by mutableStateOf(false)
    /** Add was opened by the New task shortcut or widget: saving or closing it leaves the app, back to where the user was. */
    var fromOutside by mutableStateOf(false)

    /** What is worth finding again if the app is closed: what is written, and where. */
    fun saved() = CaptureDraft(
        isNote = isNote, isList = isList, isBookmark = isBookmark, task = taskText.text, body = noteText.text, list = list.body(),
        listTitle = title.text, bookmarkUrl = bookmarkUrl.text, project = projectId,
    )

    /**
     * Add as [draft] left it. A title written by an earlier version, when it was a note's or a list's, isn't lost: a
     * list's stays its title, a note's leads its text as a heading.
     */
    fun restore(draft: CaptureDraft) {
        isNote = draft.isNote
        isList = draft.isList
        isBookmark = draft.isBookmark
        val old = draft.title.trim()
        val inList = draft.isList && draft.isNote && !draft.isBookmark
        taskText = taskText.withText(draft.task)
        noteText = noteText.withText(if (old.isEmpty() || inList) draft.body else listOf("# $old", draft.body.trim()).filter { it.isNotEmpty() }.joinToString("\n\n"))
        title = title.withText(draft.listTitle.ifEmpty { if (inList) draft.title else "" })
        list = ListDraft(draft.list)
        bookmarkUrl = bookmarkUrl.withText(draft.bookmarkUrl)
        projectId = draft.project
        taskHistory.clear()
        bodyHistory.clear()
    }

    /** Nothing written any more: the mode stays, and a list its style. Undo and Redo start again. */
    fun emptied() {
        projectId = null
        taskText = TextFieldValue("")
        noteText = TextFieldValue("")
        title = TextFieldValue("")
        bookmarkUrl = TextFieldValue("")
        list = ListDraft(style = list.style)
        preview = false
        taskHistory.clear()
        bodyHistory.clear()
    }

    /** The microphone goes with the screen that has it, and nothing is listening any more; what is written stays. */
    fun microphoneGone() {
        listening = false
        locked = false
        holding = false
        heard = ""
        transcribing = false
    }
}

/** What Add writes: a task, a note (text) or a list. */
enum class AddMode { Task, Note, List, Bookmark }

private fun TextFieldValue.withText(s: String) = TextFieldValue(s, TextRange(s.length))

private fun firstLine(s: String) =
    (s.split('\n').firstOrNull { it.isNotBlank() } ?: "").replace(LINE_MARKS, "")

@Composable
fun CaptureRoute(
    viewModel: CaptureViewModel,
    state: CaptureState,
    toaster: Toaster,
    onClose: () -> Unit,
    onSaved: (String) -> Unit = {},
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    CaptureScreen(
        ui, viewModel::onAction, state, toaster, onClose, readPhoto = viewModel::readPhoto, onSaved = onSaved,
        addPicture = viewModel::addPicture.takeIf { viewModel.canAddPictures },
    )
}

/** Add. What is being written lives in [state] (kept while other screens are open); the rest comes from [ui]. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    ui: CaptureUiState,
    onAction: (CaptureAction) -> Unit,
    state: CaptureState,
    toaster: Toaster,
    /** Add is a page of its own, opened by the + and left with this. */
    onClose: () -> Unit,
    /** The text of a picked photo, or null (the user has been told why). */
    readPhoto: suspend (String) -> String? = { null },
    /** What was saved has been said on the toast: [message] is that line, for a screen that leaves the app and takes it along. */
    onSaved: (String) -> Unit = {},
    /** Keeps a picked picture and gives the line that shows it ("![](img/…)"), or null; none where pictures can't be kept. */
    addPicture: (suspend (String) -> String?)? = null,
) {
    val cur = ui.space ?: return
    val idx = cur.id
    val prefs = ui.preferences
    val h = cur.header
    val main by animateColorAsState(h.bg, tween(300), label = "space")
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val taskFocus = remember { FocusRequester() }
    var taskFocused by remember { mutableStateOf(false) }
    // Add has just opened, or the New task shortcut or widget asked for it again: with Keyboard on Add (Profile), the
    // task's field takes the focus and the keyboard comes up once the window has the focus (the app may be still
    // coming to the front)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    var justOpened by remember { mutableStateOf(true) }
    LaunchedEffect(state.writeNow, justOpened, windowFocused) {
        if ((state.writeNow || justOpened) && windowFocused) {
            if (prefs.keyboardOnAdd && !state.isNote && !state.preview && !state.listening) {
                // the field may not be there yet in the frame Add opens: ask again until it takes the focus
                var focused = false
                for (attempt in 0 until 10) {
                    focused = runCatching { taskFocus.requestFocus() }.isSuccess
                    if (focused) break
                    delay(50)
                }
                if (focused) keyboard?.show()
            }
            state.writeNow = false
            justOpened = false
        }
    }
    var bodyFocused by remember { mutableStateOf(false) }
    // a list's title, over its items
    var titleFocused by remember { mutableStateOf(false) }
    val bodyFocus = remember { FocusRequester() }
    // the sheet a quick toggle for what is typed opened, from a tile
    var shortcut by remember { mutableStateOf<Shortcut?>(null) }
    // the shortcut whose choices are open above a task's bar, and the one whose prefix (";", "~"…) was written for
    // them, while nothing is typed after it
    var barPanel by remember { mutableStateOf<Shortcut?>(null) }
    var prefixFor by remember { mutableStateOf<Shortcut?>(null) }
    // the calendar and the clock a choice above the bar opens, with what to do with the day or the time picked
    var pickDay by remember { mutableStateOf<((LocalDate) -> Unit)?>(null) }
    var pickTime by remember { mutableStateOf<Pair<LocalTime, (LocalTime) -> Unit>?>(null) }
    // asked for while the keyboard is up: it goes down first and the picker comes up after, over Add, not under the
    // keyboard; once the picker is closed, the keyboard is back for writing
    var pickerAfterKeyboard by remember { mutableStateOf<(() -> Unit)?>(null) }
    var keyboardBack by remember { mutableStateOf(false) }
    // a to-do started from its quick toggle: the note's text takes the focus, to write it
    var focusBody by remember { mutableStateOf(false) }
    // the text of a photo from the system's picker, written in the note where the cursor is; the photo isn't kept
    val photoScope = rememberCoroutineScope()
    var readingPhoto by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !readingPhoto) photoScope.launch {
            readingPhoto = true
            val read = try { readPhoto(uri.toString()) } finally { readingPhoto = false }
            if (read != null) {
                val b = state.body
                val e = insertPhotoText(b.text, b.selection.min, b.selection.max, read)
                state.preview = false
                state.body = TextFieldValue(e.text, TextRange(e.cursor))
            }
        }
    }

    /** What the formatting bar asks for, where the cursor is in the note's text, which keeps the focus. */
    fun format(command: FormatCommand) {
        val b = state.body
        val done = formatText(b.text, b.selection.min, b.selection.max, command)
        state.body = TextFieldValue(done.text, TextRange(done.start, done.end))
        runCatching { bodyFocus.requestFocus() }
    }
    // a picture from the system's picker, on its own line where the cursor is, as on a note's page
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val keep = addPicture
        if (uri != null && keep != null) photoScope.launch {
            val line = keep(uri.toString())
            if (line == null) toaster.show("Couldn’t read that picture") else format(FormatCommand.Insert(line))
        }
    }

    // a note or a list: no title (the name is taken from the text) and no microphone, and saved as notes
    val isNote = state.isNote
    val isList = isNote && state.isList
    val isBookmark = isNote && state.isBookmark
    val bookmarkUrl = BookmarkMarkdown.url(state.bookmarkUrl.text)
    val webPreview = ui.bookmarkPreview.takeIf { ui.bookmarkUrl == bookmarkUrl }
    val bookmark = bookmarkUrl?.let { webPreview ?: BookmarkPreview(it, it) }
    val mode = when {
        !isNote -> AddMode.Task
        isList -> AddMode.List
        isBookmark -> AddMode.Bookmark
        else -> AddMode.Note
    }
    val text = state.text.text
    // a list's title: a note has none
    val listTitle = if (isList) state.title.text else ""
    val body = state.body.text
    val list = state.list
    // what the note says: its text, or the list as Markdown
    val noteText = if (isList) list.body() else body
    val listening = state.listening
    val locked = state.locked

    val showKb = WindowInsets.isImeVisible && (taskFocused || titleFocused || bodyFocused) && !listening
    val haptic = LocalHapticFeedback.current

    val placeNames = ui.placeNames
    val dayParts = ui.preferences.dayParts
    val context = LocalContext.current
    // several tasks heard at once: picked on a sheet before they're added
    var heardTasks by remember { mutableStateOf<List<String>?>(null) }
    val parse = remember(isNote, text, listTitle, noteText, placeNames, dayParts) {
        TaskParse(if (isNote) "$listTitle $noteText".trim() else text, placeNames, dayParts = dayParts)
    }
    val projectsHere = ui.projects
    // the project on the tile, for a task too: Add opened from a project starts in it
    val chosenProject = projectsHere.firstOrNull { it.id == state.projectId }
    val stats = remember(body) { NoteStats(body) }

    fun go(d: Int) {
        onAction(CaptureAction.SpaceStepped(d))
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    fun clearFocus() {
        focusManager.clearFocus()
        keyboard?.hide()
        taskFocused = false
        titleFocused = false
        bodyFocused = false
    }

    fun setMode(mode: AddMode) {
        val now = when {
            !state.isNote -> AddMode.Task
            state.isList -> AddMode.List
            state.isBookmark -> AddMode.Bookmark
            else -> AddMode.Note
        }
        if (mode == now) return
        clearFocus()
        // what is written goes on in the new mode, when that one is still empty
        val t = state.text.text.trim()
        val written = state.list
        when (mode) {
            AddMode.Task -> if (state.text.text.isBlank()) {
                val first = if (now == AddMode.List) listItems(written.body()).firstOrNull()?.text.orEmpty() else firstLine(state.body.text)
                val title = if (now == AddMode.List) state.title.text.trim() else ""
                state.text = state.text.withText(listOf(title, first.trim()).filter { it.isNotEmpty() }.joinToString(" "))
            }
            // a list's title leads the note as its heading, and a note's heading is the list's title
            AddMode.Note -> if (state.body.text.isBlank()) {
                val from = if (now == AddMode.List) {
                    listOf(state.title.text.trim().takeIf { it.isNotEmpty() }?.let { "# $it" }, written.body().takeIf { it.isNotBlank() })
                        .filterNotNull().joinToString("\n\n")
                } else t
                if (from.isNotEmpty()) state.body = state.body.withText(from)
            }
            AddMode.List -> if (written.isEmpty) {
                var from = if (now == AddMode.Note) state.body.text else t
                if (now == AddMode.Note && state.title.text.isBlank()) {
                    val lines = from.trimStart().lines()
                    LEADING_HEADING.matchEntire(lines.first())?.let { m ->
                        state.title = state.title.withText(m.groupValues[1].trim())
                        from = lines.drop(1).joinToString("\n")
                    }
                }
                if (from.isNotBlank()) state.list = ListDraft(from, written.style)
            }
            // a link written as a task or a note's text: its preview at once, as for one pasted
            AddMode.Bookmark -> if (state.bookmarkUrl.text.isBlank()) {
                BookmarkMarkdown.url(t)?.let {
                    state.bookmarkUrl = TextFieldValue(it)
                    onAction(CaptureAction.PreviewBookmark(it, asked = false))
                }
            }
        }
        state.isNote = mode != AddMode.Task
        state.isList = mode == AddMode.List
        state.isBookmark = mode == AddMode.Bookmark
        state.preview = false
    }

    // ---------- voice: Android's speech recognizer, taken literally for now (the AI will read it better) ----------
    // what was said, once it has all been heard: into the task field, or several tasks to pick from. Tasks only:
    // dictation for notes isn't ready
    val onHeard by rememberUpdatedState { said: String ->
        state.transcribing = false
        // spoken keywords become symbols: "urgente" → !!!, "ricordami domani" → ;domani, "progetto X" → &X
        val tasks = spokenTasks(said).map { fromSpeech(it, projectsHere.map { p -> p.name }) }
        when {
            tasks.isEmpty() -> toaster.show("Didn’t catch that")
            tasks.size == 1 -> state.text = state.text.withText(appendSpoken(state.text.text, tasks.single()))
            else -> heardTasks = tasks
        }
    }
    val onVoiceFailed by rememberUpdatedState { why: String ->
        state.transcribing = false
        state.listening = false
        toaster.show(why)
    }
    val voice = remember {
        // in the language picked in Profile
        VoiceInput(context, { ui.preferences.speechLanguage }, onText = { state.heard = it }, onDone = { onHeard(it) }, onFailed = { onVoiceFailed(it) })
    }
    DisposableEffect(Unit) {
        onDispose {
            voice.destroy()
            state.microphoneGone()
        }
    }
    val askMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        toaster.show(if (granted) "Microphone on: hold to talk, or tap for hands-free" else "Pallino needs the microphone to hear you")
    }
    // the last words should come within a few seconds; if they don't, what was heard is kept
    LaunchedEffect(state.transcribing) {
        if (state.transcribing) {
            delay(6000)
            if (state.transcribing) {
                voice.cancel()
                if (state.heard.isBlank()) onVoiceFailed("Didn’t catch that") else onHeard(state.heard)
            }
        }
    }

    fun startListening() {
        clearFocus()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!voice.available()) {
            toaster.show("This phone has no speech recognition")
            return
        }
        state.heard = ""
        state.listening = true
        state.locked = false
        state.holding = true
        voice.start()
    }

    /** Stops listening and throws away what was heard (Cancel, or leaving Add). */
    fun cancelListening() {
        if (state.listening || state.transcribing) voice.cancel()
        state.listening = false
        state.locked = false
        state.holding = false
        state.transcribing = false
    }

    // no dictation for notes yet: switching to a note while listening stops it
    LaunchedEffect(isNote) { if (isNote) cancelListening() }

    /** Done talking: the last words are recognised, then what was said is used. */
    fun finishListening() {
        val was = state.listening
        state.listening = false
        state.locked = false
        state.holding = false
        if (was) {
            state.transcribing = true
            voice.finish()
        }
    }

    val canAdd = if (isBookmark) bookmark != null else if (isNote) listTitle.isNotBlank() || noteText.isNotBlank() else text.isNotBlank()

    fun add() {
        if (!canAdd) return
        if (isBookmark && bookmark != null) {
            // named after its page, as its card shows it
            onAction(CaptureAction.NoteWritten(buildNote(idx, "", BookmarkMarkdown.write(bookmark, body), NoteType.Bookmark).copy(projectId = chosenProject?.id)))
        } else if (isNote) {
            // an &project written in the note wins over the one picked from the tile (it settles when the note is saved);
            // a note's name is taken from its text (buildNote) and follows it until it is renamed; a list's title left
            // empty is taken from its items
            onAction(CaptureAction.NoteWritten(buildNote(idx, listTitle, noteText, if (isList) NoteType.List else NoteType.Note).copy(projectId = chosenProject?.id)))
        } else {
            // an &project written in the task wins over the tile's
            val task = parse.toTask(idx).let { t -> if (parse.projectToken == null && chosenProject != null) t.copy(projectId = chosenProject.id) else t }
            onAction(CaptureAction.TaskWritten(task, parse.projectToken))
        }
        // the project stays for the next one, as the web app's Add keeps it
        val keep = state.projectId
        state.emptied()
        if (keep != null) state.projectId = keep
        onAction(CaptureAction.ClearBookmarkPreview)
        clearFocus()
        val message = when {
            isBookmark -> "Bookmark saved to "
            isList -> "List saved to "
            isNote -> "Note saved to "
            else -> "Task added to "
        } + cur.name
        toaster.show(message)
        onSaved(message)
    }

    /**
     * Clear: everything written on Add goes (the task, the note's text or the list and its title, the project picked for it), to
     * start over without holding Backspace; Undo on the toast puts it back. The mode and the space stay.
     */
    fun clearAll() {
        val bookmarkUrl = state.bookmarkUrl
        val text = state.text
        val body = state.body
        val title = state.title
        val project = state.projectId
        val preview = state.preview
        val written = state.list
        state.emptied()
        toaster.show("Cleared", "Undo") {
            state.text = text
            state.body = body
            state.title = title
            state.bookmarkUrl = bookmarkUrl
            state.projectId = project
            state.preview = preview
            state.list = written
            toaster.show("Put back")
        }
    }

    fun togglePreview() {
        clearFocus()
        state.preview = !state.preview
    }

    fun setText(t: String) {
        state.text = state.text.withText(t)
    }

    // ---------- project: &word in the text, or (notes) picked from the tile ----------
    val typedProject = parse.projectToken?.let { tok -> projectsHere.firstOrNull { projectKey(it.name) == projectKey(tok) } }
    val projectNow = typedProject ?: chosenProject
    // an &word that isn't a project yet becomes one when the task or note is saved
    val projectLabel = projectNow?.name ?: parse.projectToken?.let { "New: " + projectNameFrom(it) }
    fun pickProject(p: Project?) {
        if (isNote) state.projectId = p?.id else {
            setText(parse.withProject(p?.let { projectSlug(it.name) }))
            // the text says it now
            state.projectId = null
        }
    }
    val projectMenu = buildList {
        add(MenuEntry.Header("Project in ${cur.name}"))
        projectsHere.forEach { p ->
            add(MenuEntry.Item(p.name, AppIcons.Folder, selected = projectNow?.id == p.id) { pickProject(p) })
        }
        if (projectLabel != null) {
            add(MenuEntry.Divider)
            add(MenuEntry.Item("No project", AppIcons.Close) { pickProject(null) })
        }
    }

    // the &word being typed, for suggestions above the keyboard
    val activeField: TextFieldValue? = when {
        !showKb -> null
        !isNote && taskFocused -> state.text
        isList && titleFocused -> state.title
        // a list's items complete nothing for now
        isNote && bodyFocused && !isList -> state.body
        else -> null
    }
    // a token completed from what it could be: the choices above a task's bar have done their part
    fun typedDone() {
        barPanel = null
        prefixFor = null
    }
    val typingProject = activeField?.let { projectTokenAtCursor(it.text, it.selection.end) }
    val projectSuggestions = typingProject?.let { part -> projectsHere.filter { projectKey(it.name).startsWith(projectKey(part)) } }.orEmpty()
    // "@…" being typed in a task: you and the space's people it could be
    val typingPerson = if (isNote || typingProject != null) null else activeField?.let { personTokenAtCursor(it.text, it.selection.end) }
    val personOptions = typingPerson?.let { personSuggestions(it, cur.people.map { p -> p.name }, prefs.firstName) }.orEmpty()
    fun completePerson(mention: String) {
        val f = activeField ?: return
        val part = typingPerson ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + mention + " "
        val after = f.text.substring(cut).trimStart()
        state.text = TextFieldValue(before + after, TextRange(before.length))
        typedDone()
    }
    // "at …" being typed in a task: the known locations it could be
    val typingPlace = if (isNote || typingProject != null) null else activeField?.let { f ->
        if (inReminderAtCursor(f.text, f.selection.end)) null else placeAtCursor(f.text, f.selection.end)
    }
    // right after "at " every known location fits; then the ones starting with what is typed
    val placeSuggestions = typingPlace?.let { part ->
        placeNames.filter { it.startsWith(part.trimStart(), ignoreCase = true) && !it.equals(part.trim(), true) }
    }.orEmpty()
    fun completePlace(name: String) {
        val f = activeField ?: return
        val part = typingPlace ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + name + " "
        val after = f.text.substring(cut).trimStart()
        state.text = TextFieldValue(before + after, TextRange(before.length))
        typedDone()
    }
    // "~…" being typed in a task: how long it takes
    val typingDuration = if (isNote || typingProject != null) null else activeField?.let { durationTokenAtCursor(it.text, it.selection.end) }
    val durationOptions = typingDuration?.let(::durationSuggestions).orEmpty()
    // what is typed after "~" may be a whole duration already ("~45m")
    val typedDuration = typingDuration?.let { parseDuration(it) }?.takeIf { d -> durationOptions.none { it == d } }
    fun completeDuration(d: java.time.Duration) {
        val f = activeField ?: return
        val part = typingDuration ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + durationToken(d) + " "
        val after = f.text.substring(cut).trimStart()
        state.text = TextFieldValue(before + after, TextRange(before.length))
        typedDone()
    }
    // ";…" being typed in a task: reminders to pick from
    val typingReminder = if (isNote || typingProject != null) null else activeField?.let { reminderTokenAtCursor(it.text, it.selection.end) }
    val reminderOptions = typingReminder?.let { reminderSuggestions(it, hasDate = parse.dateSet) }.orEmpty()
    // what is typed after ";" may be a whole reminder already: say when it goes off
    val typedReminder = typingReminder?.let { reminderTyped(it) }
    fun completeReminder(token: String) {
        val f = activeField ?: return
        val part = typingReminder ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + token + " "
        val after = f.text.substring(cut).trimStart()
        state.text = TextFieldValue(before + after, TextRange(before.length))
        typedDone()
    }
    fun completeProject(name: String) {
        val f = activeField ?: return
        val part = typingProject ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + projectSlug(name) + " "
        val after = f.text.substring(cut).trimStart()
        val v = TextFieldValue(before + after, TextRange(before.length))
        when {
            !isNote -> state.text = v
            isList && titleFocused -> state.title = v
            else -> state.body = v
        }
        typedDone()
    }
    // "#…" being typed in a task: the space's tags it could be
    val typingTag = if (isNote || typingProject != null) null else activeField?.let { tagTokenAtCursor(it.text, it.selection.end) }
    val tagOptions = typingTag?.let { part ->
        ui.tags.filter { t -> t.startsWith(part, ignoreCase = true) && !t.equals(part, true) && parse.tagsWritten.none { it.equals(t, true) } }
    }.orEmpty()
    fun completeTag(tag: String) {
        val f = activeField ?: return
        val part = typingTag ?: return
        val cut = f.selection.end
        val before = f.text.substring(0, cut).dropLast(part.length) + tag + " "
        val after = f.text.substring(cut).trimStart()
        state.text = TextFieldValue(before + after, TextRange(before.length))
        typedDone()
    }
    // the shortcut what is being typed belongs to: its button on the bar is marked open
    val typedShortcut = when {
        typingProject != null -> null
        personOptions.isNotEmpty() -> Shortcut.Person
        placeSuggestions.isNotEmpty() -> Shortcut.Place
        typingDuration != null -> Shortcut.Duration
        typingReminder != null -> Shortcut.Reminder
        typingTag != null -> Shortcut.Tags
        else -> null
    }

    // ---------- a task's bar: Project and its shortcuts in the order of Profile, then Undo and Redo. As a note's page
    // has its own, it stays at the bottom and goes up and down with the keyboard; a shortcut opens its choices right
    // above it, without the keyboard going down, and another switches them ----------
    val taskBar = mode == AddMode.Task && prefs.keyboardBar
    // another mode, or the bar turned off: no choices left open
    LaunchedEffect(taskBar) {
        if (!taskBar) {
            barPanel = null
            prefixFor = null
        }
    }
    // what a shortcut of the bar writes first, for the rest to be typed in the task
    fun prefixOf(s: Shortcut): String? = when (s) {
        Shortcut.Reminder -> ";"
        Shortcut.Duration -> "~"
        Shortcut.Person -> "@"
        Shortcut.Place -> "at "
        Shortcut.Tags -> "#"
        else -> null
    }
    // only while the task is being written, and when what it writes isn't there yet (a task has one duration, person
    // and place; reminders and tags can be more, but one is enough to start from the choices)
    fun startsToken(s: Shortcut): Boolean = showKb && taskFocused && when (s) {
        Shortcut.Reminder -> typingReminder == null && parse.reminders.isEmpty()
        Shortcut.Duration -> typingDuration == null && parse.duration == null
        Shortcut.Person -> typingPerson == null && parse.who == null
        Shortcut.Place -> typingPlace == null && parse.location == null
        Shortcut.Tags -> typingTag == null
        else -> false
    }
    // the prefix written for choices that close goes too, if nothing was typed after it
    fun dropPrefix() {
        val s = prefixFor ?: return
        prefixFor = null
        val p = prefixOf(s) ?: return
        val f = state.text
        dropEmptyToken(f.text, f.selection.end, p)?.let { state.text = TextFieldValue(it.text, TextRange(it.cursor)) }
    }
    fun closeBarPanel() {
        dropPrefix()
        barPanel = null
    }
    // the calendar or the clock of a choice above the bar: once the keyboard is down, if it is up
    fun openPicker(show: () -> Unit) {
        if (!showKb) return show()
        keyboardBack = true
        keyboard?.hide()
        pickerAfterKeyboard = show
    }
    // a shortcut of the bar: its choices above it, or closed when they were open
    fun toggleBarPanel(s: Shortcut) {
        val was = barPanel
        dropPrefix()
        if (was == s) {
            barPanel = null
            return
        }
        barPanel = s
        val p = prefixOf(s)
        if (p != null && startsToken(s)) {
            val f = state.text
            val e = startToken(f.text, f.selection.end, p)
            state.text = TextFieldValue(e.text, TextRange(e.cursor))
            prefixFor = s
        }
    }

    // ---------- tiles: Project (and a list's Style), and the shortcuts next to them (tomorrow 5pm, !!!, #tag…).
    // Preview floats over the writing, next to the send button, as on a note's page ----------
    val noop = {}
    // Project only when the space has projects, or one is being written
    val projectTile = if (projectsHere.isEmpty() && projectLabel == null) null else
        Tile("Project", AppIcons.Folder, projectLabel != null, sub = projectLabel ?: "None", menu = projectMenu, onClick = noop)
    // a list: ticks or dots (the editor already shows the list as it is, so it has no Preview)
    val checks = list.style == ListStyle.Checks
    val styleTile = Tile("Style", if (checks) AppIcons.Todo else AppIcons.Bullets, false, sub = if (checks) "Checks" else "Bullets") {
        list.style = if (checks) ListStyle.Bullets else ListStyle.Checks
    }
    // next to them, one for each shortcut that is typed (tomorrow, !!!, #tag…); both can be turned off in Profile, and
    // all of them go in the order set there: the first two make the row always shown
    val today = LocalToday.current
    val clock = LocalClock.current
    val order = prefs.quickToggles.normalized().order
    val shortcutMap = if (!prefs.shortcutTiles) emptyMap() else shortcutTiles(
        mode, parse, state, ui, today,
        // a task's bar opens the choices above it; a tile, its sheet
        open = { if (taskBar) toggleBarPanel(it) else shortcut = it },
        opened = if (typingProject != null) null else typedShortcut ?: barPanel,
        startTodo = {
            val b = state.body
            val e = startLine(b.text, b.selection.min, TODO_MARKER)
            state.preview = false
            state.body = TextFieldValue(e.text, TextRange(e.cursor))
            focusBody = true
        },
        readPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        readingPhoto = readingPhoto,
    )
    val panelTiles = buildMap {
        if (prefs.addTiles) {
            if (isList) put(QuickToggle.Style, styleTile)
            projectTile?.let { put(QuickToggle.Project, it) }
        }
        putAll(shortcutMap)
    }.let { byToggle -> order.mapNotNull { byToggle[it] } }

    // the same above the keyboard: the bar of the editor, with what fits what is written (the shortcuts of a task, the
    // formatting of a note, the indent of a list's items); a bookmark has its project only
    val projectPill = projectTile?.let { Tile("Project", it.icon, it.set, sub = projectLabel ?: "None", menu = projectMenu, onClick = noop) }
    val pills: List<Tile> = listOfNotNull(projectPill)
    // a task's: its project and shortcuts, in the order of Profile
    val taskBarTiles = (shortcutMap + listOfNotNull(projectPill?.let { QuickToggle.Project to it })).let { byToggle -> order.mapNotNull { byToggle[it] } }

    // ---------- feedback row ----------
    val taskPreview = !isNote && state.preview
    val chips: List<String> = when {
        // the task preview already shows what was understood
        taskPreview -> emptyList()
        isNote -> buildList {
            if (isList) {
                val n = listItems(noteText).size
                if (n > 0) add("$n " + if (n == 1) "item" else "items")
            } else {
                if (stats.todos > 0) add("${stats.todos} " + if (stats.todos == 1) "to-do" else "to-dos")
                if (stats.hasHeading) add("Headings")
            }
            // a note's #tags stay in its text, where they already show: no chip for them
        }
        else -> parse.chips
    }

    val suggest: Pair<String, () -> Unit>? = when {
        listening || taskPreview -> null
        !isNote && (text.contains('\n') || text.length > 120) -> "Looks like a note · switch" to { setMode(AddMode.Note) }
        isNote && !isList && !isBookmark && parse.dateSet && !body.contains('\n') && body.length < 90 -> "Looks like a task · switch" to { setMode(AddMode.Task) }
        else -> null
    }

    // Values the long-lived gesture handlers read.
    val hasText = if (isBookmark) state.bookmarkUrl.text.isNotEmpty() || body.isNotEmpty() else if (isNote) listTitle.isNotEmpty() || noteText.isNotEmpty() else text.isNotEmpty()
    val latestCanAdd by rememberUpdatedState(canAdd)
    val latestIsNote by rememberUpdatedState(isNote)
    val onAddAction by rememberUpdatedState({ add() })
    val onStartListening by rememberUpdatedState({ startListening() })
    val onFinishListening by rememberUpdatedState({ finishListening() })
    // listening has its own gestures
    HoldPageGestures(listening || state.transcribing)

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(main)
            .imePadding(),
    ) {
        // ---------- writing area: space gestures belong exclusively to the side selector ----------
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // top bar
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // what Pallino is (its version, how much it keeps) opens from its logo in the side menu
                    Row(
                        Modifier.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PallinoLogo()
                        PallinoWordmark(
                            color = if (Appearance.lowColour && !Appearance.dark) Brand.Brown else Color.White,
                            dotColor = if (Appearance.lowColour) Brand.Beige else Color.White,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    RoundIconButton(AppIcons.Close, "Close Add", { clearFocus(); cancelListening(); onClose() }, iconSize = 22.dp, background = h.fill, tint = h.fg)
                }

                // space switcher + task/note toggle, one row of the same height: the modes keep their room, a long
                // space name gives way
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 8.dp)) {
                        SpacePill(cur.name, ui.spaces.indexOfFirst { it.id == idx }, h, ui.spaces, keepKeyboard = showKb) { s ->
                            onAction(CaptureAction.SpacePicked(s.id))
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                    Row(
                        Modifier
                            .height(TopRowHeight)
                            .clip(CircleShape)
                            .background(h.fill),
                    ) {
                        Segment("Task", AppIcons.TaskCircle, !isNote, h) { setMode(AddMode.Task) }
                        Segment("Note", AppIcons.NoteDoc, isNote && !isList && !isBookmark, h) { setMode(AddMode.Note) }
                        Segment("List", AppIcons.Bullets, isList, h) { setMode(AddMode.List) }
                        Segment("Bookmark", AppIcons.Bookmark, isBookmark, h) { setMode(AddMode.Bookmark) }
                    }
                }

                // writing / listening area
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val endPad = 36.dp
                    when {
                        listening || state.transcribing -> ListeningView(locked, state.transcribing, state.heard, h)
                        !isNote && state.preview -> TaskPreview(
                            // who as the space knows them (@anna → Anna Maria), before the task is saved
                            ui.withPerson(parse.toTask(idx)), projectNow?.name, h,
                            Modifier.fillMaxSize().padding(top = 4.dp, end = endPad),
                        ) { state.preview = false }
                        // the editor of notes, for a task too: big words, and the task's shortcuts on the bar over the keyboard
                        !isNote -> NoteWritingField(
                            value = state.text,
                            onValueChange = { state.type(it, note = false) },
                            textStyle = TextStyle(color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp),
                            cursor = h.fg,
                            placeholder = "What needs doing?",
                            placeholderColor = h.fg.copy(alpha = 0.8f),
                            description = "Task",
                            modifier = Modifier.fillMaxSize().padding(top = 4.dp, end = endPad),
                            focusRequester = taskFocus,
                            onFocusChanged = { taskFocused = it },
                        )
                        // a note: no title, its text alone, as on its page; its name is taken from the text, and changed
                        // from the note's menu. A list: its title over its items, as on its page; left empty, it is
                        // taken from the items
                        else -> Column(Modifier.fillMaxSize().padding(end = endPad)) {
                            if (isList) {
                                val fromItems = remember(noteText) { if (noteText.isBlank()) "" else autoTitle(NoteType.List, noteText) }
                                ListTitleField(
                                    state.title, fromItems, NoteText.title.copy(color = h.fg), h.fg,
                                    modifier = Modifier.padding(top = 4.dp),
                                    onFocusChanged = { titleFocused = it },
                                    onNext = {
                                        state.preview = false
                                        list.focusEnd()
                                    },
                                ) { state.title = it }
                                TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(top = 8.dp))
                            }
                            if (isBookmark) {
                                BookmarkComposer(
                                    state.bookmarkUrl, { state.bookmarkUrl = it }, state.body, { state.body = it },
                                    webPreview, ui.bookmarkLoading && ui.bookmarkUrl == bookmarkUrl,
                                    ui.bookmarkFailed && ui.bookmarkUrl == bookmarkUrl, h,
                                    onPreview = { clearFocus(); onAction(CaptureAction.PreviewBookmark(state.bookmarkUrl.text)) },
                                    onUrlLeft = { onAction(CaptureAction.PreviewBookmark(state.bookmarkUrl.text, asked = false)) },
                                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
                                )
                            } else if (isList) {
                                ListEditor(
                                    list, h,
                                    // the list is read as it changes (noteText)
                                    onChange = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(top = 6.dp)
                                        .onFocusChanged { bodyFocused = it.hasFocus },
                                )
                            } else if (!state.preview) {
                                NoteWritingField(
                                    value = state.body,
                                    onValueChange = { state.type(noteTextTyped(state.body, it), note = true) },
                                    textStyle = NoteText.body.copy(color = h.fg),
                                    cursor = h.fg,
                                    placeholder = "Write freely. Markdown works here.",
                                    placeholderColor = h.fg.copy(alpha = 0.8f),
                                    description = "Note Markdown",
                                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
                                    focusRequester = bodyFocus,
                                    onFocusChanged = { bodyFocused = it },
                                )
                                if (bodyFocused) NoteShortcuts(state.body, ui.notes, ui.spaces) { state.body = it }
                                LaunchedEffect(focusBody) {
                                    if (focusBody) {
                                        focusBody = false
                                        runCatching { bodyFocus.requestFocus() }
                                        keyboard?.show()
                                    }
                                }
                            } else {
                                NotePreview(body, h, Modifier.weight(1f).padding(top = 4.dp)) { line ->
                                    state.body = state.body.withText(toggleTodoLine(state.body.text, line))
                                }
                            }
                        }
                    }
                }

                // bottom row: feedback on the left, one action button on the right
                Box(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            suggest?.let { (label, action) ->
                                Pill(onClick = action, background = Ink.Elevated, height = 36.dp, startPad = 10.dp, endPad = 14.dp,
                                    modifier = Modifier.shadow(4.dp, RoundedCornerShape(18.dp))) {
                                    Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                    Text(label, color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (!listening && !showKb && chips.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    chips.forEach { c ->
                                        Pill(onClick = null, background = h.fill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                                            Icon(AppIcons.Check, null, tint = h.fg, modifier = Modifier.size(14.dp))
                                            Text(c, color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                            // start over: one tap empties what is written, with Undo on the toast
                            if (hasText && !listening && !state.transcribing) {
                                Pill(onClick = { clearAll() }, background = h.fill, startPad = 12.dp, endPad = 16.dp,
                                    modifier = Modifier.semantics { contentDescription = "Clear what is written" }) {
                                    Icon(AppIcons.Trash, null, tint = h.fg, modifier = Modifier.size(20.dp))
                                    Text("Clear", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (locked) {
                                Pill(onClick = { cancelListening() }, background = h.fill, startPad = 12.dp, endPad = 16.dp) {
                                    Icon(AppIcons.Trash, null, tint = h.fg, modifier = Modifier.size(20.dp))
                                    Text("Cancel", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // Preview ↔ Edit floats above the send button, as on a note's page; a list has none (its
                        // editor already shows it as it is)
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!isList && !isBookmark && (hasText || state.preview) && !listening && !state.transcribing) {
                                val on = state.preview
                                Pill(
                                    onClick = { togglePreview() },
                                    background = if (on) h.strong else h.fill,
                                    startPad = 12.dp, endPad = 16.dp,
                                    modifier = Modifier.semantics { contentDescription = if (on) "Back to writing" else "Preview" },
                                ) {
                                    val fg = if (on) h.onStrong else h.fg
                                    Icon(if (on) AppIcons.Edit else AppIcons.Eye, null, tint = fg, modifier = Modifier.size(20.dp))
                                    Text(if (on) "Edit" else "Preview", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            // Mic when empty (hold to talk, slide up to lock, tap for hands-free), send when there is text.
                            // A note has no mic (its dictation isn't ready): send, faded until there is text.
                            val holdScale by animateFloatAsState(if (state.holding && !locked) 1.18f else 1f, label = "hold")
                            val aria = when {
                                listening -> if (locked) "Done" else "Release to finish"
                                canAdd -> if (isBookmark) "Save bookmark" else if (isList) "Save list" else if (isNote) "Save note" else "Add task"
                                isBookmark -> "Save bookmark: enter a web address first"
                                isList -> "Save list: write an item first"
                                isNote -> "Save note: write something first"
                                else -> "Hold to talk, tap for hands-free"
                            }
                            Box(
                                Modifier
                                    .scale(holdScale)
                                    .size(56.dp)
                                    .shadow(8.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(if (listening && locked) Ink.Toast else h.strong)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = aria
                                    }
                                    .pointerInput(Unit) {
                                        val lockDist = 60.dp.toPx()
                                        awaitEachGesture {
                                            val down = awaitFirstDown()
                                            down.consume()
                                            when {
                                                state.listening && state.locked -> {
                                                    if (waitForUpOrCancellation() != null) onFinishListening()
                                                }
                                                !state.listening && latestCanAdd -> {
                                                    if (waitForUpOrCancellation() != null) onAddAction()
                                                }
                                                latestIsNote -> waitForUpOrCancellation()
                                                state.listening -> waitForUpOrCancellation()
                                                else -> {
                                                    onStartListening()
                                                    var upTime = down.uptimeMillis
                                                    while (true) {
                                                        val ev = awaitPointerEvent()
                                                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!state.locked && c.position.y - down.position.y < -lockDist) {
                                                            state.locked = true
                                                            state.holding = false
                                                        }
                                                        c.consume()
                                                        if (!c.pressed) {
                                                            upTime = c.uptimeMillis
                                                            break
                                                        }
                                                    }
                                                    val short = upTime - down.uptimeMillis < 300
                                                    when {
                                                        state.locked -> state.holding = false
                                                        short -> {
                                                            state.locked = true
                                                            state.holding = false
                                                        }
                                                        else -> onFinishListening()
                                                    }
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val icon = when {
                                    listening && locked -> AppIcons.Check
                                    !listening && (canAdd || isNote) -> AppIcons.Send
                                    else -> AppIcons.Mic
                                }
                                Icon(icon, null, tint = when {
                                    listening && locked -> Color.White
                                    Appearance.lowColour -> h.onStrong
                                    else -> cur.main
                                }.copy(alpha = if (isNote && !canAdd) 0.4f else 1f), modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                    if (listening && state.holding && !locked) {
                        LockPill(h, Modifier.align(Alignment.BottomEnd).padding(end = 6.dp).floatAbove(78.dp))
                    }
                }
            }

            // no All spaces among the dots (what is written needs a space); the writing area keeps their width free, so the
            // handles of a list's items aren't under them. They are at the middle of the screen; with the keyboard up,
            // above Preview and the send button
            SpaceDots(
                count = ui.spaces.size, current = ui.spaces.indexOfFirst { it.id == idx }, color = h.accent, names = ui.spaces.map { it.name },
                onPick = { i -> onAction(CaptureAction.SpacePicked(ui.spaces[i].id)); haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) },
                modifier = Modifier.align(Alignment.CenterEnd).spaceDotsPlace(bottom = BottomActionsHeight),
            )
        }

        // ---------- below: a task's bar, the quick-settings tiles, or the bar above the keyboard ----------
        // what is typed after &, @, at, ~, ; or # could be, in a row: above a task's bar, in place of a note's or a
        // list's (rounded at the top, as the tiles' panel)
        @Composable
        fun SuggestionRow(title: String, content: @Composable RowScope.() -> Unit) =
            if (taskBar) PanelSurface { ChipRow(title, content = content) }
            else ChipRow(title, Modifier.background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)), height = 64.dp, content = content)
        val typedRow: (@Composable () -> Unit)? = when {
            // writing "&…": the space's projects that match, or a new one
            typingProject != null -> {
                {
                    SuggestionRow("Project") {
                        projectSuggestions.forEach { p ->
                            Pill(onClick = { completeProject(p.name) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Project ${p.name}" }) {
                                Icon(AppIcons.Folder, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                                Text(p.name, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                        val exact = projectsHere.any { projectKey(it.name) == projectKey(typingProject) }
                        val full = projectsHere.size >= MAX_PROJECTS
                        if (full && !exact && projectSuggestions.isEmpty()) {
                            Text(PROJECTS_FULL, color = Ink.Faint, fontSize = 13.sp)
                        } else if (!full && typingProject.isNotEmpty() && !exact) {
                            val name = projectNameFrom(typingProject)
                            Pill(onClick = { completeProject(name) }, background = Ink.Chip, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "New project $name" }) {
                                Icon(AppIcons.Plus, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                                Text("New “$name”", color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                        if (!full && projectSuggestions.isEmpty() && typingProject.isEmpty()) {
                            Text("Type a name: a new project is made when you save", color = Ink.Faint, fontSize = 13.sp)
                        }
                    }
                }
            }
            // writing "@…": who the task is for
            personOptions.isNotEmpty() -> {
                {
                    SuggestionRow("Person") {
                        personOptions.forEach { (name, mention) ->
                            val label = if (name == ME) "You" else name
                            Pill(onClick = { completePerson(mention) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Person $label" }) {
                                Icon(if (name == ME) AppIcons.User else AppIcons.Person, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                                Text(label, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // writing "at …": the known locations that match
            placeSuggestions.isNotEmpty() -> {
                {
                    SuggestionRow("Place") {
                        placeSuggestions.forEach { p ->
                            Pill(onClick = { completePlace(p) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Place $p" }) {
                                Icon(AppIcons.Place, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                                Text(p, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // writing "~…": how long it takes
            typingDuration != null -> {
                {
                    SuggestionRow("Takes") {
                        (listOfNotNull(typedDuration) + durationOptions).forEach { d ->
                            val typed = d == typedDuration
                            Pill(onClick = { completeDuration(d) }, background = if (typed) cur.main else cur.container, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Takes ${durationLabel(d)}" }) {
                                val fg = if (typed) Color.White else cur.ink
                                Icon(if (typed) AppIcons.Check else AppIcons.Hourglass, null, tint = fg, modifier = Modifier.size(18.dp))
                                Text(durationLabel(d), color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // writing ";…": when to be reminded
            typingReminder != null -> {
                {
                    SuggestionRow("Remind") {
                        typedReminder?.let { r ->
                            Pill(onClick = { completeReminder(typingReminder) }, background = cur.main, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Remind ${reminderLabel(r)}" }) {
                                Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(reminderLabel(r), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                        reminderOptions.forEach { (label, token) ->
                            Pill(onClick = { completeReminder(token) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.semantics { contentDescription = "Remind $label" }) {
                                Icon(AppIcons.Bell, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                                Text(label, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                        if (reminderOptions.isEmpty() && typedReminder == null) {
                            Text("Like tomorrow 9am, fri evening or 30m (before the task)", color = Ink.Faint, fontSize = 13.sp)
                        }
                    }
                }
            }
            // writing "#…": the space's tags that match
            tagOptions.isNotEmpty() -> {
                { SuggestionRow("Tags") { tagOptions.forEach { t -> PanelChip("#$t", AppIcons.Tag, false, cur) { completeTag(t) } } } }
            }
            // …or one it hasn't: a new one
            !typingTag.isNullOrEmpty() -> {
                {
                    val t = typingTag.orEmpty()
                    SuggestionRow("Tags") { PanelChip("New #$t", AppIcons.Plus, false, cur, chip = true) { completeTag(t) } }
                }
            }
            // writing after the "@" or "at" of the bar's choices, and none fits
            barPanel == Shortcut.Person && typingPerson != null || barPanel == Shortcut.Place && typingPlace != null -> {
                { SuggestionRow(if (barPanel == Shortcut.Person) "Person" else "Place") { Text("None fits: keep typing", color = Ink.Faint, fontSize = 13.sp) } }
            }
            else -> null
        }
        if (taskBar) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // what is being typed could be, or the choices of the shortcut open
                val open = barPanel
                when {
                    typedRow != null -> typedRow()
                    open != null -> BarPanel(
                        shortcutContent(
                            open, mode, parse, state, ui, cur, today, clock,
                            pickDay = { pick -> openPicker { pickDay = pick } },
                            pickTime = { initial, pick -> openPicker { pickTime = initial to pick } },
                            close = { closeBarPanel() },
                        ),
                        cur, onClose = { closeBarPanel() },
                    )
                }
                TaskBar(
                    taskBarTiles, h,
                    canUndo = state.taskHistory.canUndo,
                    canRedo = state.taskHistory.canRedo,
                    onUndo = { state.undo(note = false, back = true) },
                    onRedo = { state.undo(note = false, back = false) },
                )
            }
        } else if (!showKb) {
            // the quick toggles' panel has round top corners
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (panelTiles.isNotEmpty()) Modifier.clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) else Modifier)
                    .background(Ink.Surface),
            ) {
                // Project (and a list's Style), then the shortcuts: the first row, the others pulled up
                if (panelTiles.isNotEmpty()) {
                    TilePanel(panelTiles, cur, expanded = state.moreTiles, onExpanded = { state.moreTiles = it })
                }
                Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
            }
        } else if (typedRow != null) {
            typedRow()
        } else if (mode == AddMode.Note && bodyFocused) {
            // writing a note: the formatting bar of a note's page, with Undo and Redo; its project before it
            val formatting = remember(state.body.text, state.body.selection) { formatState(state.body.text, state.body.selection.min, state.body.selection.max) }
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                FormatBar(
                    formatting, h, ::format,
                    canUndo = state.bodyHistory.canUndo,
                    canRedo = state.bodyHistory.canRedo,
                    onUndo = { state.undo(note = true, back = true) },
                    onRedo = { state.undo(note = true, back = false) },
                    onPicture = addPicture?.let { { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                    onPhotoText = { if (!readingPhoto) pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    readingPhoto = readingPhoto,
                    leading = projectPill?.takeIf { prefs.keyboardBar }?.let { t -> { BarTile(t, h) } },
                )
            }
        } else if (mode == AddMode.List && prefs.keyboardBar) {
            // writing a list: its ticks or dots and the items' indent, as on its page
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                ListBar(list, projectPill, h)
            }
        } else if (prefs.keyboardBar && pills.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                EditorBar(h, "Bookmark") { Group { pills.forEach { BarTile(it, h) } } }
            }
        }
    }


    shortcut?.let { AddShortcutSheet(it, mode, parse, state, ui) { shortcut = null } }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(pickerAfterKeyboard) {
        val show = pickerAfterKeyboard ?: return@LaunchedEffect
        // the keyboard all the way down: the picker is heavy to make, and made sooner it would stop the keyboard
        // halfway. One plugged in has none on screen to wait for, so not for long
        withTimeoutOrNull(KEYBOARD_DOWN_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
        // the task lets go of the focus, now that the keyboard is down: kept, it brings the keyboard back up for a
        // moment as the picker comes; it gets it back when the picker closes
        focusManager.clearFocus()
        pickerAfterKeyboard = null
        show()
    }
    // the picker closed: back to writing, if it was being written
    fun pickerClosed() {
        if (!keyboardBack) return
        keyboardBack = false
        runCatching { taskFocus.requestFocus() }
        keyboard?.show()
    }
    pickDay?.let { pick -> DayPickerOverlay(onPick = pick, onDismiss = { pickDay = null; pickerClosed() }) }
    pickTime?.let { (initial, pick) -> TimePickerOverlay(initial, onPick = pick, onDismiss = { pickTime = null; pickerClosed() }) }

    heardTasks?.let { tasks ->
        HeardTasksSheet(
            tasks = tasks,
            cur = cur,
            places = placeNames,
            dayParts = dayParts,
            onDismiss = { heardTasks = null },
            onKeepOne = {
                heardTasks = null
                state.text = state.text.withText(appendSpoken(state.text.text, tasks.joinToString(" ")))
            },
            onAdd = { picked ->
                heardTasks = null
                onAction(CaptureAction.TasksHeard(picked))
                toaster.show("${picked.size} " + (if (picked.size == 1) "task" else "tasks") + " added to ${cur.name}")
            },
        )
    }
    }
}

/** The height of the space's pill and of the modes next to it, so the two line up. */
private val TopRowHeight = 44.dp

/**
 * What stands at the bottom right of the writing area, under the space dots' strip: the margin, the send button and
 * Preview above it. The dots keep above it.
 */
private val BottomActionsHeight = 20.dp + 56.dp + 12.dp + 44.dp

/**
 * The space what is written goes in, as on the pages of a task or a note (its dot, then its name); a tap opens the
 * [spaces] to pick from, each with its dot, the one it is in ticked. The name slides the way the side dots moved
 * ([index] is its place among them). Opened while writing ([keepKeyboard]), the menu leaves the keyboard up.
 */
@Composable
internal fun SpacePill(
    name: String, index: Int, h: Header, spaces: List<Space>, enabled: Boolean = true, keepKeyboard: Boolean = false,
    onPick: (Space) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(onClick = { if (enabled) open = true }, background = h.fill, height = TopRowHeight, startPad = 14.dp, endPad = 12.dp,
            modifier = Modifier.semantics { contentDescription = "Switch space. Current: $name" }) {
            Box(Modifier.size(8.dp).background(h.accent, CircleShape))
            AnimatedContent(
                targetState = index to name,
                transitionSpec = {
                    val down = targetState.first > initialState.first
                    (slideInVertically(tween(220)) { if (down) it else -it } + fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(180)) { if (down) -it else it } + fadeOut(tween(140)))
                },
                contentKey = { it.first },
                modifier = Modifier.weight(1f, fill = false),
                label = "space name",
            ) { (_, shown) ->
                Text(shown, color = h.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(AppIcons.ChevronDown, null, tint = h.title.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            properties = PopupProperties(focusable = !keepKeyboard),
            shape = RoundedCornerShape(16.dp),
            containerColor = Ink.Elevated,
        ) {
            Text("Space", color = Ink.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp))
            spaces.forEachIndexed { i, s ->
                val on = i == index
                DropdownMenuItem(
                    text = { Text(s.name, color = Ink.Text, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        if (!on) onPick(s)
                    },
                    leadingIcon = { Box(Modifier.size(12.dp).background(s.main, CircleShape)) },
                    trailingIcon = if (on) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                    modifier = Modifier.semantics { selected = on },
                )
            }
        }
    }
}

@Composable
private fun Segment(label: String, icon: ImageVector, on: Boolean, h: Header, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // the chosen mode fills the row's height, as tall as the space's pill. Changing mode ticks, as changing space does
    Pill(onClick = { if (!on) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); onClick() }, background = if (on) h.strong else Color.Transparent, height = TopRowHeight, startPad = 12.dp, endPad = if (on) 14.dp else 12.dp,
        modifier = Modifier.semantics { contentDescription = if (on) "$label, selected" else label }) {
        val fg = if (on) h.onStrong else h.fg
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        // only the selected mode shows its name, so three modes fit next to the space switcher
        if (on) Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The task as it will be saved: the title without the shortcuts, and what they set. Tapping it goes back
 * to writing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskPreview(task: Task, project: String?, h: Header, modifier: Modifier, onEdit: () -> Unit) {
    Column(
        modifier.clickable(onClickLabel = "Edit the task", onClick = onEdit),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (task.title.isBlank()) {
            Text("Nothing to preview yet", color = h.fg.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 6.dp).size(26.dp).border(2.5.dp, h.fg, CircleShape))
            Text(task.title, color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp)
        }
        val today = LocalToday.current
        val facts = buildList {
            whenLabel(task, today)?.let { add(AppIcons.Cal to it) }
            task.duration?.let { add(AppIcons.Hourglass to durationLabel(it)) }
            task.recurrence?.let { add(AppIcons.Repeat to it.label) }
            deadlineLabel(task)?.let { add(AppIcons.Deadline to "Deadline $it") }
            if (task.prio < 4) add(AppIcons.FlagFilled to prioLabel(task.prio))
            project?.let { add(AppIcons.Folder to it) }
            task.tags.forEach { add(AppIcons.Tag to "#$it") }
            if (task.who.isNotEmpty()) add(AppIcons.Person to whoLabel(task.who))
            if (task.location.isNotEmpty()) add(AppIcons.Place to task.location)
            task.reminders.forEach { add(AppIcons.Bell to reminderLabel(it, today)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.forEach { (icon, label) ->
                Pill(onClick = null, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(icon, null, tint = h.fg, modifier = Modifier.size(16.dp))
                    Text(label, color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ListeningView(locked: Boolean, finishing: Boolean, heard: String, h: Header) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(end = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        val transition = rememberInfiniteTransition(label = "wave")
        Row(Modifier.height(if (heard.isEmpty()) 96.dp else 48.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(22) { i ->
                val s by transition.animateFloat(
                    initialValue = 0.2f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 450 + (i % 5) * 75),
                        repeatMode = RepeatMode.Reverse,
                        initialStartOffset = StartOffset((i % 7) * 65),
                    ),
                    label = "bar$i",
                )
                Box(
                    Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .graphicsLayer { scaleY = if (finishing) 0.2f else s }
                        .background(h.fg, RoundedCornerShape(3.dp)),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                when {
                    finishing -> "Writing it down…"
                    else -> "Listening…"
                },
                color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp,
            )
            if (locked) {
                Pill(onClick = null, background = h.fill, height = 28.dp, startPad = 8.dp, endPad = 10.dp) {
                    Icon(AppIcons.Lock, null, tint = h.fg, modifier = Modifier.size(14.dp))
                    Text("Locked", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        // what has been heard so far, as it comes
        if (heard.isNotEmpty()) {
            Text(
                heard,
                color = h.fg, fontSize = 20.sp, lineHeight = 27.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (!finishing) {
            Text(
                (if (locked) "Hands-free: pauses are fine. Tap done when you’re finished, or cancel." else "Release to finish. Slide up to lock and talk hands-free.") +
                    " Say “then” between tasks.",
                color = h.fg, fontSize = 15.sp, lineHeight = 22.sp,
            )
        }
    }
}

/** Several tasks heard at once: each read like typed text, ticked to be added. */
@Composable
private fun HeardTasksSheet(
    tasks: List<String>,
    cur: Space,
    places: List<String>,
    dayParts: DayParts,
    onDismiss: () -> Unit,
    onKeepOne: () -> Unit,
    onAdd: (List<String>) -> Unit,
) {
    var skipped by remember(tasks) { mutableStateOf(setOf<Int>()) }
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
            Text("${tasks.size} tasks heard", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                "One per sentence, or after “then”. Read word for word for now; the AI will understand them better.",
                color = Ink.Muted, fontSize = 14.sp, lineHeight = 19.sp,
            )
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tasks.forEachIndexed { i, said ->
                    val on = i !in skipped
                    val t = remember(said, places, dayParts) { TaskParse(said, places, dayParts = dayParts) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) cur.bg else Ink.Chip)
                            .toggleable(value = on, role = Role.Checkbox) { skipped = if (it) skipped - i else skipped + i }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(if (on) cur.main else Color.Transparent, RoundedCornerShape(6.dp))
                                .border(2.dp, if (on) cur.main else Ink.Faint, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(t.toTask(cur.id).title, color = if (on) Ink.Text else Ink.Faint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            if (t.chips.isNotEmpty()) Text(t.chips.joinToString(" · "), color = Ink.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            val n = tasks.size - skipped.size
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(onClick = onKeepOne, background = Ink.Chip, height = 52.dp, modifier = Modifier.weight(1f)) {
                    Spacer(Modifier.weight(1f))
                    Text("Keep as one", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                }
                if (n > 0) {
                    Pill(
                        onClick = { onAdd(tasks.filterIndexed { i, _ -> i !in skipped }) },
                        background = cur.main, height = 52.dp, modifier = Modifier.weight(1.4f),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Text("Add $n " + (if (n == 1) "task" else "tasks"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Places the element [gap] above its slot without taking any height, so it floats over the layout. */
private fun Modifier.floatAbove(gap: Dp) = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    layout(p.width, 0) { p.place(0, -p.height - gap.roundToPx()) }
}

@Composable
private fun LockPill(h: Header, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "nudge")
    val y by transition.animateFloat(0f, -6f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "nudgeY")
    Column(
        modifier
            .graphicsLayer { translationY = y * density }
            .size(width = 44.dp, height = 100.dp)
            .background(h.strong.copy(alpha = 0.94f), RoundedCornerShape(22.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(AppIcons.Lock, null, tint = h.onStrong, modifier = Modifier.size(20.dp))
        Icon(AppIcons.ChevronUp, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
    }
}

