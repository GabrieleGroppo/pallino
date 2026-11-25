package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.projects.MAX_PROJECTS
import com.gabriele.pallino.ui.spaces.PROJECTS_FULL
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.personSuggestions
import com.gabriele.pallino.logic.personTokenAtCursor
import com.gabriele.pallino.logic.projectTokenAtCursor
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
import com.gabriele.pallino.ui.common.pullDown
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
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.toggleTodoLine
import com.gabriele.pallino.logic.notes.startLine
import java.time.Instant
import java.time.ZoneOffset
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.durationSuggestions
import com.gabriele.pallino.logic.tasks.durationToken
import com.gabriele.pallino.logic.tasks.durationTokenAtCursor
import com.gabriele.pallino.logic.tasks.parseDuration
import com.gabriele.pallino.ui.notes.TitleRule
import com.gabriele.pallino.ui.notes.ListEditor
import com.gabriele.pallino.ui.notes.ListDraft

// compiled once, not at every call
private val LINE_MARKS = Regex("^[\\s>#*-]*(\\[[ xX]]\\s*)?")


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
    /** The list being written in List mode; the title is the note's. */
    var list by mutableStateOf(ListDraft())
    var text by mutableStateOf(TextFieldValue(""))
    /** The note's title; left empty, the note takes one from its text (noteTitleFrom). */
    var title by mutableStateOf(TextFieldValue(""))
    var body by mutableStateOf(TextFieldValue(""))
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

    /** What is worth finding again if the app is closed: what is written, and where. */
    fun saved() = CaptureDraft(isNote, isList, isBookmark, text.text, title.text, body.text, list.body(), bookmarkUrl.text, projectId)

    /** Add as [draft] left it. */
    fun restore(draft: CaptureDraft) {
        isNote = draft.isNote
        isList = draft.isList
        isBookmark = draft.isBookmark
        text = text.withText(draft.task)
        title = title.withText(draft.title)
        body = body.withText(draft.body)
        list = ListDraft(draft.list)
        bookmarkUrl = bookmarkUrl.withText(draft.bookmarkUrl)
        projectId = draft.project
    }

    /** Nothing written any more: the mode stays, and a list its style. */
    fun emptied() {
        projectId = null
        text = TextFieldValue("")
        title = TextFieldValue("")
        body = TextFieldValue("")
        bookmarkUrl = TextFieldValue("")
        list = ListDraft(style = list.style)
        preview = false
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
    onNav: (NavTab) -> Unit,
    onOpenProfile: () -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    CaptureScreen(ui, viewModel::onAction, state, toaster, onNav, onOpenProfile, onClose)
}

/** Add. What is being written lives in [state] (kept while other screens are open); the rest comes from [ui]. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    ui: CaptureUiState,
    onAction: (CaptureAction) -> Unit,
    state: CaptureState,
    toaster: Toaster,
    onNav: (NavTab) -> Unit,
    onOpenProfile: () -> Unit,
    /** With the Labs' side menu Add is a page of its own, opened by the + and left with this; no navigation at the bottom. */
    onClose: (() -> Unit)? = null,
) {
    var showPallinoInfo by remember { mutableStateOf(false) }
    val cur = ui.space ?: return
    val idx = cur.id
    val prefs = ui.preferences
    val h = cur.header
    val main by animateColorAsState(h.bg, tween(300), label = "space")
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val taskFocus = remember { FocusRequester() }
    var taskFocused by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    // the sheet a quick toggle for what is typed opened
    var shortcut by remember { mutableStateOf<Shortcut?>(null) }
    // a to-do started from its quick toggle: the note's text takes the focus, to write it
    var focusBody by remember { mutableStateOf(false) }

    // a note or a list: both have a title and no microphone, and are saved as notes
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
    val title = state.title.text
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
    val parse = remember(isNote, text, title, noteText, placeNames, dayParts) {
        TaskParse(if (isNote) "$title $noteText" else text, placeNames, dayParts = dayParts)
    }
    val projectsHere = ui.projects
    // notes can also take a project from the tile; tasks keep it in the text (&project), except with the Labs' side menu:
    // there, as on the web, Add opened from a project starts in it, a task too
    val tileProject = isNote || onClose != null
    val chosenProject = if (tileProject) projectsHere.firstOrNull { it.id == state.projectId } else null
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
                state.text = state.text.withText(listOf(state.title.text.trim(), first).filter { it.isNotEmpty() }.joinToString(" "))
            }
            AddMode.Note -> if (state.body.text.isBlank()) {
                val from = if (now == AddMode.List) written.body() else t
                if (from.isNotEmpty()) state.body = state.body.withText(from)
            }
            AddMode.List -> if (written.isEmpty) {
                val from = if (now == AddMode.Note) state.body.text else t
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

    // Search at the top (Profile → Navigation): its bar on the top row, and a swipe down on the page
    val searchOnTop = prefs.navigation.searchOnTop
    fun openSearch() {
        clearFocus()
        cancelListening()
        onNav(NavTab.Search)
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

    val canAdd = if (isBookmark) bookmark != null else if (isNote) title.isNotBlank() || noteText.isNotBlank() else text.isNotBlank()

    fun add() {
        if (!canAdd) return
        if (isBookmark && bookmark != null) {
            val page = bookmark.copy(title = title.trim().ifBlank { bookmark.title })
            onAction(CaptureAction.NoteWritten(buildNote(idx, title, BookmarkMarkdown.write(page, body), NoteType.Bookmark).copy(projectId = chosenProject?.id)))
        } else if (isNote) {
            // an &project written in the note wins over the one picked from the tile (it settles when the note is saved);
            // a title left empty is taken from the text, or from a list's items (buildNote)
            onAction(CaptureAction.NoteWritten(buildNote(idx, title, noteText, if (isList) NoteType.List else NoteType.Note).copy(projectId = chosenProject?.id)))
        } else {
            // an &project written in the task wins over the tile's (side menu only)
            val task = parse.toTask(idx).let { t -> if (parse.projectToken == null && chosenProject != null) t.copy(projectId = chosenProject.id) else t }
            onAction(CaptureAction.TaskWritten(task, parse.projectToken))
        }
        // with the side menu the project stays for the next one, as the web app's Add keeps it
        val keep = if (onClose != null) state.projectId else null
        state.emptied()
        if (keep != null) state.projectId = keep
        onAction(CaptureAction.ClearBookmarkPreview)
        clearFocus()
        toaster.show(
            when {
                isBookmark -> "Bookmark saved to "
                isList -> "List saved to "
                isNote -> "Note saved to "
                else -> "Task added to "
            } + cur.name,
        )
    }

    /**
     * Clear: everything written on Add goes (the task, the note's title and text or list, the project picked for it), to
     * start over without holding Backspace; Undo on the toast puts it back. The mode and the space stay.
     */
    fun clearAll() {
        val bookmarkUrl = state.bookmarkUrl
        val text = state.text
        val title = state.title
        val body = state.body
        val project = state.projectId
        val preview = state.preview
        val written = state.list
        state.emptied()
        toaster.show("Cleared", "Undo") {
            state.text = text
            state.title = title
            state.body = body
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
        isNote && titleFocused -> state.title
        // a list's items complete nothing for now
        isNote && bodyFocused && !isList -> state.body
        else -> null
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
            titleFocused -> state.title = v
            else -> state.body = v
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
    val panelTiles = buildMap {
        if (prefs.addTiles) {
            if (isList) put(QuickToggle.Style, styleTile)
            projectTile?.let { put(QuickToggle.Project, it) }
        }
        if (prefs.shortcutTiles) putAll(
            shortcutTiles(
                mode, parse, state, ui, today, open = { shortcut = it },
                startTodo = {
                    val b = state.body
                    val e = startLine(b.text, b.selection.min, TODO_MARKER)
                    state.preview = false
                    state.body = TextFieldValue(e.text, TextRange(e.cursor))
                    focusBody = true
                },
            ),
        )
    }.let { byToggle -> prefs.quickToggles.normalized().order.mapNotNull { byToggle[it] } }

    // the same in the row above the keyboard; for a list, also the item's indent (one step in, or back out)
    val projectPill = projectTile?.let { Tile(projectLabel ?: "Project", it.icon, it.set, menu = projectMenu, onClick = noop) }
    val pills: List<Tile> = when {
        isList -> listOfNotNull(
            Tile(if (checks) "Checks" else "Bullets", styleTile.icon, false, onClick = styleTile.onClick),
            Tile("Indent", AppIcons.Indent, false) { list.focused?.let(list::indent) },
            Tile("Outdent", AppIcons.Outdent, false) { list.focused?.let(list::outdent) },
            projectPill,
        )
        else -> listOfNotNull(projectPill)
    }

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
        isNote && !isList && !isBookmark && parse.dateSet && !body.contains('\n') && (title + body).length < 90 -> "Looks like a task · switch" to { setMode(AddMode.Task) }
        else -> null
    }

    // Values the long-lived gesture handlers read.
    val hasText = if (isBookmark) state.bookmarkUrl.text.isNotEmpty() || title.isNotEmpty() || body.isNotEmpty() else if (isNote) title.isNotEmpty() || noteText.isNotEmpty() else text.isNotEmpty()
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
        // with Search at the top, a swipe down here opens it (not while listening: that has its own gestures)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pullDown(enabled = searchOnTop && !listening && !state.transcribing) {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    openSearch()
                },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // top bar: with Search at the top, its bar between the logo and the profile; the word pallino gives way when
                // the bar would be too short for it
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wordmark = !searchOnTop || maxWidth >= TopBarWithWordmark
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button, onClickLabel = "Pallino information") { showPallinoInfo = true }
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PallinoLogo()
                            if (wordmark) PallinoWordmark(
                                color = if (Appearance.lowColour && !Appearance.dark) Brand.Brown else Color.White,
                                dotColor = if (Appearance.lowColour) Brand.Beige else Color.White,
                            )
                        }
                        if (searchOnTop && onClose == null) SearchBar(h, Modifier.weight(1f), ::openSearch) else Spacer(Modifier.weight(1f))
                        if (onClose != null) {
                            RoundIconButton(AppIcons.Close, "Close Add", { clearFocus(); cancelListening(); onClose() }, iconSize = 22.dp, background = h.fill, tint = h.fg)
                        } else Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(h.fill)
                                .clickable(role = Role.Button) { clearFocus(); onOpenProfile() }
                                .semantics { contentDescription = "Profile and settings" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!ProfilePhotoImage(44.dp)) Text(prefs.initials, color = h.fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // space switcher + task/note toggle, one row of the same height: the modes keep their room, a long
                // space name gives way
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 8.dp)) {
                        SpacePill(cur.name, ui.spaces.indexOfFirst { it.id == idx }, h) { go(1) }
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
                        !isNote -> BasicTextField(
                            value = state.text,
                            onValueChange = { state.text = it },
                            textStyle = TextStyle(color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp),
                            cursorBrush = SolidColor(h.fg),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier
                                .reachIntoMargin()
                                .fillMaxSize()
                                .padding(top = 4.dp, end = endPad)
                                .focusRequester(taskFocus)
                                .onFocusChanged { taskFocused = it.isFocused },
                            decorationBox = { inner ->
                                Box(Modifier.padding(start = WritingGutter)) {
                                    if (state.text.text.isEmpty()) {
                                        Text("What needs doing?", color = h.fg.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp)
                                    }
                                    inner()
                                }
                            },
                        )
                        // a note or a list: title and text (or items), as on the note's page; a title left empty is
                        // taken from the text, or from the list's items
                        else -> Column(Modifier.fillMaxSize().padding(end = endPad)) {
                            val bodyFocus = remember { FocusRequester() }
                            val shownTitle = remember(noteText, isList, isBookmark, webPreview) {
                                if (isBookmark) webPreview?.title else if (noteText.isBlank()) null else autoTitle(if (isList) NoteType.List else NoteType.Note, noteText)
                            }
                            val titleStyle = NoteText.title.copy(color = h.fg)
                            BasicTextField(
                                value = state.title,
                                onValueChange = { state.title = it },
                                singleLine = true,
                                textStyle = titleStyle,
                                cursorBrush = SolidColor(h.fg),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = {
                                    state.preview = false
                                    if (isList) list.focusEnd() else runCatching { bodyFocus.requestFocus() }
                                }),
                                modifier = Modifier
                                    .reachIntoMargin()
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .onFocusChanged { titleFocused = it.isFocused },
                                decorationBox = { inner ->
                                    Box(Modifier.padding(start = WritingGutter)) {
                                        if (state.title.text.isEmpty()) {
                                            // the title the note will take, while none is written
                                            Text(
                                                shownTitle ?: "Title",
                                                style = titleStyle.copy(color = h.fg.copy(alpha = if (shownTitle != null) 0.5f else 0.8f)),
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            if (!isList && titleFocused) NoteShortcuts(state.title) { state.title = it }
                            TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(top = 8.dp))
                            if (isBookmark) {
                                BookmarkComposer(
                                    state.bookmarkUrl, { state.bookmarkUrl = it }, state.body, { state.body = it },
                                    webPreview, ui.bookmarkLoading && ui.bookmarkUrl == bookmarkUrl,
                                    ui.bookmarkFailed && ui.bookmarkUrl == bookmarkUrl, h,
                                    onPreview = { clearFocus(); onAction(CaptureAction.PreviewBookmark(state.bookmarkUrl.text)) },
                                    onUrlLeft = { onAction(CaptureAction.PreviewBookmark(state.bookmarkUrl.text, asked = false)) },
                                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp),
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
                                BasicTextField(
                                    value = state.body,
                                    onValueChange = { state.body = noteTextTyped(state.body, it) },
                                    textStyle = NoteText.body.copy(color = h.fg),
                                    cursorBrush = SolidColor(h.fg),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier
                                        .reachIntoMargin()
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(top = 10.dp)
                                        .focusRequester(bodyFocus)
                                        .onFocusChanged { bodyFocused = it.isFocused },
                                    decorationBox = { inner ->
                                        Box(Modifier.padding(start = WritingGutter)) {
                                            if (state.body.text.isEmpty()) Text("Write freely. Markdown works here.", style = NoteText.body, color = h.fg.copy(alpha = 0.8f))
                                            inner()
                                        }
                                    },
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
                                NotePreview(body, h, Modifier.weight(1f).padding(top = 10.dp)) { line ->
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

            // the bare dots, with the shared navigation too: no pill, and no All spaces (what is written needs a space);
            // the writing area keeps their width free, so the handles of a list's items aren't under them. They are
            // where the overviews' rail has its dots, at the middle of the screen; with the keyboard up, above Preview
            // and the send button
            SpaceDots(
                count = ui.spaces.size, current = ui.spaces.indexOfFirst { it.id == idx }, color = h.accent, names = ui.spaces.map { it.name },
                onPick = { i -> onAction(CaptureAction.SpacePicked(ui.spaces[i].id)); haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) },
                modifier = Modifier.align(Alignment.CenterEnd).spaceDotsPlace(bare = true, bottom = BottomActionsHeight),
            )
        }

        // ---------- below: quick-settings tiles + navigation, or the bar above the keyboard ----------
        if (!showKb) {
            // the quick toggles' panel has round top corners; the navigation bar alone is square, as on the other screens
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
                if (onClose != null) Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
                else BottomNav(
                    preferences = prefs.navigation,
                    selected = NavTab.Add,
                    activeBg = cur.container,
                    activeFg = cur.ink,
                    onSelect = { tab -> if (tab != NavTab.Add) { clearFocus(); cancelListening(); onNav(tab) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (typingProject != null) {
            // writing "&…": the space's projects that match, or a new one
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Project", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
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
        } else if (personOptions.isNotEmpty()) {
            // writing "@…": who the task is for
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Person", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                personOptions.forEach { (name, mention) ->
                    val label = if (name == ME) "You" else name
                    Pill(onClick = { completePerson(mention) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "Person $label" }) {
                        Icon(if (name == ME) AppIcons.User else AppIcons.Person, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                        Text(label, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        } else if (placeSuggestions.isNotEmpty()) {
            // writing "at …": the known locations that match
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Place", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                placeSuggestions.forEach { p ->
                    Pill(onClick = { completePlace(p) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "Place $p" }) {
                        Icon(AppIcons.Place, null, tint = cur.ink, modifier = Modifier.size(18.dp))
                        Text(p, color = cur.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        } else if (typingDuration != null) {
            // writing "~…": how long it takes
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Takes", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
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
        } else if (typingReminder != null) {
            // writing ";…": when to be reminded
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Remind", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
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
        } else if (prefs.keyboardBar && pills.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Ink.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pills.forEach { p ->
                    // keepKeyboard: a menu opened from here must not close the keyboard (and this bar with it)
                    WithMenu(p, Modifier, keepKeyboard = true) { tap ->
                        Pill(onClick = tap, background = if (p.set) cur.main else Ink.Chip, startPad = 12.dp, endPad = 14.dp,
                            modifier = Modifier.semantics { contentDescription = p.label }) {
                            val fg = if (p.set) Color.White else Ink.Text
                            Icon(p.icon, null, tint = fg, modifier = Modifier.size(18.dp))
                            Text(p.label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showPallinoInfo) PallinoInfoSheet(ui.counts) { showPallinoInfo = false }

    shortcut?.let { AddShortcutSheet(it, mode, parse, state, ui) { shortcut = null } }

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
 * The space what is written goes in, as on the pages of a task or a note (its dot, then its name); the arrows say a
 * tap goes on to the next. The name slides the way the side dots moved ([index] is its place among them).
 */
/** The width of the top row that holds the logo, the word pallino, a search bar of at least 140dp and the profile. */
private val TopBarWithWordmark = 40.dp + 10.dp + 32.dp * (2883f / 1021f) + 8.dp + 140.dp + 8.dp + 44.dp

/** Search at the top: a bar on Add's top row that opens Search, which takes the typing. */
@Composable
private fun SearchBar(h: Header, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(h.fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Open search" }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(AppIcons.Search, null, tint = h.fg, modifier = Modifier.size(20.dp))
        Text("Search", color = h.fg.copy(alpha = 0.8f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SpacePill(name: String, index: Int, h: Header, onNext: () -> Unit) {
    Pill(onClick = onNext, background = h.fill, height = TopRowHeight, startPad = 14.dp, endPad = 12.dp,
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
        Icon(AppIcons.UpDown, null, tint = h.title.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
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
            deadlineLabel(task)?.let { add(AppIcons.Alarm to "Deadline $it") }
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

