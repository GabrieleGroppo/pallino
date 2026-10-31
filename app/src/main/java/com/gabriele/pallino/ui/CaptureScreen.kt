package com.gabriele.pallino.ui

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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Appearance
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
import com.gabriele.pallino.data.Ink
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.whenLabel
import com.gabriele.pallino.data.deadlineLabel
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.prioLabel
import com.gabriele.pallino.logic.buildNote
import com.gabriele.pallino.logic.continueLists
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.toggleTodoLine
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs

/** What is being written on Capture; kept above the screen so it survives a trip to Search or Tasks. */
class CaptureState {
    /** A note or a list (see [isList]); otherwise a task. */
    var isNote by mutableStateOf(false)
    /** With [isNote]: a list (a note of type List) instead of text. */
    var isList by mutableStateOf(false)
    /** The list being written in List mode; the title is the note's. */
    var list by mutableStateOf(ListDraft())
    /** Meeting mode (AI): listens to a meeting and pulls out tasks and minutes. */
    var meeting by mutableStateOf(false)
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
    var projectId by mutableStateOf<String?>(null)
}

/** What Add writes: a task, a note (text) or a list. */
enum class AddMode { Task, Note, List }

private class Tile(
    val label: String,
    val icon: ImageVector,
    val set: Boolean,
    val sub: String = "",
    /** When set, a tap opens this menu instead of running [onClick]. */
    val menu: List<MenuEntry>? = null,
    val onClick: () -> Unit,
)

/** Rows of a tile's context menu. */
private sealed class MenuEntry {
    class Header(val label: String) : MenuEntry()
    class Item(val label: String, val icon: ImageVector? = null, val tint: Color? = null, val selected: Boolean = false, val action: () -> Unit) : MenuEntry()
    data object Divider : MenuEntry()
}

private class Coords {
    var area: LayoutCoordinates? = null
    var writing: LayoutCoordinates? = null
    var dots: LayoutCoordinates? = null
}


private fun TextFieldValue.withText(s: String) = TextFieldValue(s, TextRange(s.length))

private fun firstLine(s: String) =
    (s.split('\n').firstOrNull { it.isNotBlank() } ?: "").replace(Regex("^[\\s>#*-]*(\\[[ xX]]\\s*)?"), "")

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    store: AppStore,
    state: CaptureState,
    toaster: Toaster,
    onOpenSearch: () -> Unit,
    onNav: (NavTab) -> Unit,
    onStartMeeting: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val idx = store.space
    val cur = Spaces[idx]
    val h = cur.header
    val main by animateColorAsState(h.bg, tween(300), label = "space")
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val taskFocus = remember { FocusRequester() }
    var taskFocused by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    val coords = remember { Coords() }

    val meeting = state.meeting && store.cloudConnected
    // a note or a list: both have a title and no microphone, and are saved as notes
    val isNote = state.isNote && !meeting
    val isList = isNote && state.isList
    val text = state.text.text
    val title = state.title.text
    val body = state.body.text
    val list = state.list
    // what the note says: its text, or the list as Markdown
    val noteText = if (isList) list.body() else body
    val listening = state.listening
    val locked = state.locked

    val showKb = WindowInsets.isImeVisible && (taskFocused || titleFocused || bodyFocused) && !listening && !meeting
    val haptic = LocalHapticFeedback.current

    val placeNames = store.placeNames
    val context = LocalContext.current
    // several tasks heard at once: picked on a sheet before they're added
    var heardTasks by remember { mutableStateOf<List<String>?>(null) }
    val parse = remember(isNote, text, title, noteText, placeNames) { TaskParse(if (isNote) "$title $noteText" else text, placeNames) }
    val projectsHere = store.projectsIn(idx)
    // notes can also take a project from the tile; tasks keep it in the text (&project)
    val chosenProject = if (isNote) projectsHere.firstOrNull { it.id == state.projectId } else null
    val stats = remember(body) { NoteStats(body) }

    fun go(d: Int) {
        store.space = (idx + d + Spaces.size) % Spaces.size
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
        if (state.meeting) {
            state.meeting = false
            state.isNote = mode != AddMode.Task
            state.isList = mode == AddMode.List
            return
        }
        val now = when {
            !state.isNote -> AddMode.Task
            state.isList -> AddMode.List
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
        }
        state.isNote = mode != AddMode.Task
        state.isList = mode == AddMode.List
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
        VoiceInput(context, { store.speechLanguage }, onText = { state.heard = it }, onDone = { onHeard(it) }, onFailed = { onVoiceFailed(it) })
    }
    DisposableEffect(Unit) { onDispose { voice.destroy() } }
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

    fun setMeeting() {
        clearFocus()
        cancelListening()
        state.meeting = true
    }

    val canAdd = !meeting && if (isNote) title.isNotBlank() || noteText.isNotBlank() else text.isNotBlank()

    fun add() {
        if (!canAdd) return
        if (isNote) {
            // an &project written in the note wins over the one picked from the tile (see AppStore.commitNote);
            // a title left empty is taken from the text, or from a list's items (buildNote)
            store.addNote(buildNote(idx, title, noteText, if (isList) NoteType.List else NoteType.Note).copy(projectId = chosenProject?.id))
        } else {
            store.addTask(parse.toTask(idx).copy(projectId = parse.projectToken?.let { store.resolveProject(idx, it).id }))
        }
        state.projectId = null
        state.text = TextFieldValue("")
        state.title = TextFieldValue("")
        state.body = TextFieldValue("")
        state.list = ListDraft(style = list.style)
        state.preview = false
        clearFocus()
        toaster.show(
            when {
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
        val text = state.text
        val title = state.title
        val body = state.body
        val project = state.projectId
        val preview = state.preview
        val written = state.list
        state.text = TextFieldValue("")
        state.title = TextFieldValue("")
        state.body = TextFieldValue("")
        // a list starts again empty, in the same style
        state.list = ListDraft(style = written.style)
        state.projectId = null
        state.preview = false
        toaster.show("Cleared", "Undo") {
            state.text = text
            state.title = title
            state.body = body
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
        if (isNote) state.projectId = p?.id else setText(parse.withProject(p?.let { projectSlug(it.name) }))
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

    // ---------- tiles: only Preview and Project; everything else is typed (tomorrow 5pm, !!!, #tag, &project) ----------
    val noop = {}
    // Project only when the space has projects, or one is being written
    val projectTile = if (projectsHere.isEmpty() && projectLabel == null) null else
        Tile("Project", AppIcons.Folder, projectLabel != null, sub = projectLabel ?: "None", menu = projectMenu, onClick = noop)
    val previewTile = Tile("Preview", AppIcons.Eye, state.preview, sub = if (state.preview) "On" else "Off") { togglePreview() }
    // a list: ticks or dots, in place of Preview (the editor already shows the list as it is)
    val checks = list.style == ListStyle.Checks
    val styleTile = Tile("Style", if (checks) AppIcons.Todo else AppIcons.Bullets, false, sub = if (checks) "Checks" else "Bullets") {
        list.style = if (checks) ListStyle.Bullets else ListStyle.Checks
    }
    val tiles: List<Tile> = if (meeting) {
        listOf(
            Tile("Tasks", AppIcons.TaskCircle, store.meetingTasks, sub = if (store.meetingTasks) "Automatic" else "Off") {
                store.meetingTasks = !store.meetingTasks
            },
            Tile("Minutes", AppIcons.NoteDoc, store.meetingMinutes, sub = if (store.meetingMinutes) "Automatic" else "Off") {
                store.meetingMinutes = !store.meetingMinutes
            },
        )
    } else {
        listOfNotNull(if (isList) styleTile else previewTile, projectTile)
    }

    // the same two in the row above the keyboard; for a list, also the item's indent (one step in, or back out)
    val projectPill = projectTile?.let { Tile(projectLabel ?: "Project", it.icon, it.set, menu = projectMenu, onClick = noop) }
    val pills: List<Tile> = when {
        meeting -> emptyList()
        isList -> listOfNotNull(
            Tile(if (checks) "Checks" else "Bullets", styleTile.icon, false, onClick = styleTile.onClick),
            Tile("Indent", AppIcons.Indent, false) { list.focused?.let(list::indent) },
            Tile("Outdent", AppIcons.Outdent, false) { list.focused?.let(list::outdent) },
            projectPill,
        )
        else -> listOfNotNull(Tile("Preview", AppIcons.Eye, state.preview) { togglePreview() }, projectPill)
    }

    // ---------- feedback row ----------
    val taskPreview = !isNote && state.preview
    val chips: List<String> = when {
        // the task preview already shows what was understood
        meeting || taskPreview -> emptyList()
        isNote -> buildList {
            if (isList) {
                val n = listItems(noteText).size
                if (n > 0) add("$n " + if (n == 1) "item" else "items")
            } else {
                if (stats.todos > 0) add("${stats.todos} " + if (stats.todos == 1) "to-do" else "to-dos")
                if (stats.hasHeading) add("Headings")
            }
            val tags = capTags(noteTags("$title $noteText"))
            if (tags.isNotEmpty()) add("#" + tags[0] + if (tags.size > 1) " +${tags.size - 1}" else "")
        }
        else -> parse.chips
    }

    val suggest: Pair<String, () -> Unit>? = when {
        listening || meeting || taskPreview -> null
        !isNote && (text.contains('\n') || text.length > 120) -> "Looks like a note · switch" to { setMode(AddMode.Note) }
        isNote && !isList && parse.dateSet && !body.contains('\n') && (title + body).length < 90 -> "Looks like a task · switch" to { setMode(AddMode.Task) }
        else -> null
    }

    // Values the long-lived gesture handlers read.
    val hasText = if (isNote) title.isNotEmpty() || noteText.isNotEmpty() else text.isNotEmpty()
    val latestHasText by rememberUpdatedState(hasText)
    val latestCanAdd by rememberUpdatedState(canAdd)
    val latestIsNote by rememberUpdatedState(isNote)
    val latestMeeting by rememberUpdatedState(meeting)
    val onSwipeRight by rememberUpdatedState({ clearFocus(); cancelListening(); onOpenSearch() })
    val onSwipeVertical by rememberUpdatedState({ d: Int -> go(d) })
    val onAddAction by rememberUpdatedState({ add() })
    val onStartListening by rememberUpdatedState({ startListening() })
    val onFinishListening by rememberUpdatedState({ finishListening() })
    val onMeetingStart by rememberUpdatedState(onStartMeeting)

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(main)
            .imePadding(),
    ) {
        // ---------- the coloured area: swipe up/down for spaces, right for search ----------
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { coords.area = it }
                .pointerInput(Unit) {
                    val swipeX = 60.dp.toPx()
                    val swipeY = 40.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val start = down.position
                        var end = start
                        var consumed = false
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Final)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            end = c.position
                            if (!c.pressed) {
                                consumed = c.isConsumed
                                break
                            }
                        }
                        val area = coords.area
                        fun inside(c: LayoutCoordinates?) = area != null && c != null && area.isAttached && c.isAttached &&
                            area.localBoundingBoxOf(c).contains(start)
                        // the side dots handle their own drags; a field with text keeps its own gestures
                        val blocked = inside(coords.dots) || (inside(coords.writing) && latestHasText) || consumed
                        val dx = end.x - start.x
                        val dy = end.y - start.y
                        when {
                            blocked -> Unit
                            abs(dx) > swipeX && abs(dx) > abs(dy) -> if (dx > 0) onSwipeRight()
                            abs(dy) > swipeY && abs(dy) > abs(dx) -> onSwipeVertical(if (dy < 0) 1 else -1)
                        }
                    }
                },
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
                    PallinoLogo()
                    Pill(onClick = { clearFocus(); onOpenSearch() }, background = h.fill, modifier = Modifier.weight(1f)) {
                        Icon(AppIcons.Search, null, tint = h.fg, modifier = Modifier.size(18.dp))
                        Text("Search notes & tasks", color = h.fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(h.fill)
                            .clickable(role = Role.Button) { clearFocus(); onOpenProfile() }
                            .semantics { contentDescription = "Profile and settings" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!ProfilePhotoImage(44.dp)) Text(store.initials, color = h.fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // space switcher + task/note toggle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(onClick = { go(1) }, background = h.fill, startPad = 18.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "Switch space. Current: ${cur.name}" }) {
                        Text(cur.name, color = h.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Icon(AppIcons.UpDown, null, tint = h.title, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(h.fill)
                            .padding(2.dp),
                    ) {
                        Segment("Task", AppIcons.TaskCircle, !isNote && !meeting, h) { setMode(AddMode.Task) }
                        Segment("Note", AppIcons.NoteDoc, isNote && !isList, h) { setMode(AddMode.Note) }
                        Segment("List", AppIcons.Bullets, isList, h) { setMode(AddMode.List) }
                        // meetings need the remote AI: without a cloud account the app is offline-only and hides them
                        if (store.cloudConnected) Segment("Meeting", AppIcons.Sparkle, meeting, h) { setMeeting() }
                    }
                }

                // writing / listening area
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { coords.writing = it },
                ) {
                    val endPad = 36.dp
                    when {
                        meeting -> MeetingIntro(cur, h, store.meetingTasks, store.meetingMinutes)
                        listening || state.transcribing -> ListeningView(locked, state.transcribing, state.heard, h)
                        !isNote && state.preview -> TaskPreview(
                            // who as the space knows them (@anna → Anna Maria), before the task is saved
                            parse.toTask(idx).let { it.copy(who = store.personFor(idx, it.who)) }, projectNow?.name, h,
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
                            val shownTitle = remember(noteText, isList) {
                                if (noteText.isBlank()) null else autoTitle(if (isList) NoteType.List else NoteType.Note, noteText)
                            }
                            val titleStyle = TextStyle(color = h.fg, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp)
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
                            TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(top = 8.dp))
                            if (isList) {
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
                                    onValueChange = { state.body = continueLists(state.body, it) },
                                    textStyle = TextStyle(color = h.fg, fontSize = 17.sp, lineHeight = 25.sp),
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
                                            if (state.body.text.isEmpty()) Text("Write freely. Markdown works here.", color = h.fg.copy(alpha = 0.8f), fontSize = 17.sp, lineHeight = 25.sp)
                                            inner()
                                        }
                                    },
                                )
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
                            if (hasText && !listening && !state.transcribing && !meeting) {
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

                        // Mic when empty (hold to talk, slide up to lock, tap for hands-free), send when there is text.
                        // A note has no mic (its dictation isn't ready): send, faded until there is text.
                        val holdScale by animateFloatAsState(if (state.holding && !locked) 1.18f else 1f, label = "hold")
                        val aria = when {
                            meeting -> "Start meeting"
                            listening -> if (locked) "Done" else "Release to finish"
                            canAdd -> if (isList) "Save list" else if (isNote) "Save note" else "Add task"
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
                                            latestMeeting -> {
                                                if (waitForUpOrCancellation() != null) onMeetingStart()
                                            }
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
                    if (listening && state.holding && !locked) {
                        LockPill(h, Modifier.align(Alignment.BottomEnd).padding(end = 6.dp).floatAbove(78.dp))
                    }
                }
            }

            SpaceDots(
                count = Spaces.size,
                current = idx,
                color = h.accent,
                names = Spaces.map { it.name },
                onPick = { i ->
                    store.space = i
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                },
                // halfway down the screen, where the thumb reaches
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .onGloballyPositioned { coords.dots = it },
            )
        }

        // ---------- below: quick-settings tiles + navigation, or the bar above the keyboard ----------
        if (!showKb) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(Ink.Surface),
            ) {
                // the quick options for tasks can be turned off in Profile
                // Preview and Project can be turned off in Profile
                if (meeting || store.showAddTiles) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                        TileGrid(tiles, cur, onColor = false)
                    }
                }
                BottomNav(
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
                if (typingProject.isNotEmpty() && !exact) {
                    val name = projectNameFrom(typingProject)
                    Pill(onClick = { completeProject(name) }, background = Ink.Chip, startPad = 12.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "New project $name" }) {
                        Icon(AppIcons.Plus, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                        Text("New “$name”", color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
                if (projectSuggestions.isEmpty() && typingProject.isEmpty()) {
                    Text("Type a name: a new project is made when you save", color = Ink.Faint, fontSize = 13.sp)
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
        } else if (store.showKeyboardBar) {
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

    heardTasks?.let { tasks ->
        HeardTasksSheet(
            tasks = tasks,
            cur = cur,
            places = placeNames,
            onDismiss = { heardTasks = null },
            onKeepOne = {
                heardTasks = null
                state.text = state.text.withText(appendSpoken(state.text.text, tasks.joinToString(" ")))
            },
            onAdd = { picked ->
                heardTasks = null
                picked.forEach { t -> store.addTask(TaskParse(t, placeNames).toTask(idx).copy(projectId = TaskParse(t).projectToken?.let { store.resolveProject(idx, it).id })) }
                toaster.show("${picked.size} " + (if (picked.size == 1) "task" else "tasks") + " added to ${cur.name}")
            },
        )
    }
    }
}

@Composable
private fun Segment(label: String, icon: ImageVector, on: Boolean, h: Header, onClick: () -> Unit) {
    Pill(onClick = onClick, background = if (on) h.strong else Color.Transparent, height = 40.dp, startPad = 12.dp, endPad = if (on) 14.dp else 12.dp,
        modifier = Modifier.semantics { contentDescription = if (on) "$label, selected" else label }) {
        val fg = if (on) h.onStrong else h.fg
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        // only the selected mode shows its name, so three modes fit next to the space switcher
        if (on) Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The dots on the right, one per space. Tap one, or slide along them, to change space; each change ticks.
 */
@Composable
private fun SpaceDots(count: Int, current: Int, color: Color, names: List<String>, onPick: (Int) -> Unit, modifier: Modifier) {
    val slot = 24.dp
    val gap = 6.dp
    val latestCurrent by rememberUpdatedState(current)
    val latestPick by rememberUpdatedState(onPick)
    Column(
        modifier
            .width(36.dp)
            .pointerInput(count) {
                val step = (slot + gap).toPx()
                fun at(y: Float) = (y / step).toInt().coerceIn(0, count - 1)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var shown = latestCurrent
                    fun pick(y: Float) {
                        val i = at(y)
                        if (i != shown) {
                            shown = i
                            latestPick(i)
                        }
                    }
                    pick(down.position.y)
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        pick(c.position.y)
                        c.consume()
                        if (!c.pressed) break
                    }
                }
            }
            .semantics {
                contentDescription = "Space: ${names.getOrNull(current)}, ${current + 1} of $count. Tap or slide to change."
                onClick(label = "Next space") {
                    latestPick((latestCurrent + 1) % count)
                    true
                }
            },
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(count) { i ->
            Box(Modifier.height(slot).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val h by animateDpAsState(if (i == current) 24.dp else 8.dp, label = "dot")
                Box(
                    Modifier
                        .width(8.dp)
                        .height(h)
                        .background(if (i == current) color else color.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

/** Runs the tile's action on tap, or opens its context menu when it has one. */
@Composable
private fun WithMenu(t: Tile, modifier: Modifier, keepKeyboard: Boolean = false, content: @Composable (tap: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        content { if (t.menu != null) open = true else t.onClick() }
        if (t.menu != null) {
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                // a focusable popup takes the focus from the text field, the keyboard goes down and the bar it
                // was opened from disappears under it
                properties = PopupProperties(focusable = !keepKeyboard),
                shape = RoundedCornerShape(16.dp),
                containerColor = Ink.Elevated,
            ) {
                t.menu.forEach { e ->
                    when (e) {
                        is MenuEntry.Header -> Text(
                            e.label, color = Ink.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                        )
                        MenuEntry.Divider -> HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Ink.Line)
                        is MenuEntry.Item -> DropdownMenuItem(
                            text = { Text(e.label, color = Ink.Text, fontSize = 15.sp, fontWeight = if (e.selected) FontWeight.Bold else null) },
                            onClick = {
                                open = false
                                e.action()
                            },
                            leadingIcon = if (e.icon != null) ({ Icon(e.icon, null, tint = e.tint ?: Ink.Muted, modifier = Modifier.size(20.dp)) }) else null,
                            trailingIcon = if (e.selected) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
            }
        }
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
        val facts = buildList {
            whenLabel(task)?.let { add(AppIcons.Cal to it) }
            task.recurrence?.let { add(AppIcons.Repeat to it.label) }
            deadlineLabel(task)?.let { add(AppIcons.Alarm to "Deadline $it") }
            if (task.prio < 4) add(AppIcons.FlagFilled to prioLabel(task.prio))
            project?.let { add(AppIcons.Folder to it) }
            task.tags.forEach { add(AppIcons.Tag to "#$it") }
            if (task.who.isNotEmpty()) add(AppIcons.Person to whoLabel(task.who))
            if (task.location.isNotEmpty()) add(AppIcons.Place to task.location)
            task.reminders.forEach { add(AppIcons.Bell to reminderLabel(it)) }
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

/** The tiles under the text, two per row. */
@Composable
private fun TileGrid(tiles: List<Tile>, cur: Space, onColor: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { BigTile(it, cur, onColor, Modifier.weight(1f)) }
            }
        }
    }
}

private fun tileColors(set: Boolean, cur: Space, onColor: Boolean): Pair<Color, Color> = when {
    onColor && set -> Color.White to cur.dark
    onColor -> OnColorFill to Color.White
    set -> cur.main to Color.White
    else -> Ink.Chip to Ink.Text
}

@Composable
private fun BigTile(t: Tile, cur: Space, onColor: Boolean, modifier: Modifier) = WithMenu(t, modifier) { tap ->
    val (bg, fg) = tileColors(t.set, cur, onColor)
    val shape = RoundedCornerShape(if (onColor) 18.dp else 20.dp)
    val tileBg by animateColorAsState(bg, label = "tile")
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (onColor) 52.dp else 64.dp)
            .clip(shape)
            .background(tileBg)
            .clickable(role = Role.Button, onClick = tap)
            .semantics { contentDescription = "${t.label}: ${t.sub}" }
            .padding(start = if (onColor) 8.dp else 10.dp, end = if (onColor) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (onColor) 8.dp else 10.dp),
    ) {
        val icoBg = when {
            onColor && t.set -> cur.container
            onColor -> Color.White.copy(alpha = 0.16f)
            t.set -> Color.White.copy(alpha = 0.22f)
            else -> Ink.Surface
        }
        Box(
            Modifier
                .size(if (onColor) 36.dp else 40.dp)
                .background(icoBg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, tint = fg, modifier = Modifier.size(if (onColor) 18.dp else 20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(t.label, color = fg, fontSize = if (onColor) 13.sp else 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                t.sub,
                color = if (onColor || t.set) fg else Ink.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    onDismiss: () -> Unit,
    onKeepOne: () -> Unit,
    onAdd: (List<String>) -> Unit,
) {
    var skipped by remember(tasks) { mutableStateOf(setOf<Int>()) }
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
            Text("${tasks.size} tasks heard", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                "One per sentence, or after “then”. Read word for word for now; the AI will understand them better.",
                color = Ink.Muted, fontSize = 14.sp, lineHeight = 19.sp,
            )
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tasks.forEachIndexed { i, said ->
                    val on = i !in skipped
                    val t = remember(said, places) { TaskParse(said, places) }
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
                            Text(t.toTask(0).title, color = if (on) Ink.Text else Ink.Faint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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

/** Meeting mode, before starting: what the AI will do. */
@Composable
private fun MeetingIntro(cur: Space, h: Header, tasks: Boolean, minutes: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 4.dp, end = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Meeting", color = h.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
        Text(
            "Put the phone on the table and tap the button. This phone transcribes; afterwards Pallino Cloud " + when {
                tasks && minutes -> "pulls out the tasks and writes the minutes."
                tasks -> "pulls out the tasks."
                minutes -> "writes the minutes."
                else -> "keeps the transcript."
            },
            color = h.fg, fontSize = 17.sp, lineHeight = 25.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tasks) Pill(onClick = null, background = h.fill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                Icon(AppIcons.TaskCircle, null, tint = h.fg, modifier = Modifier.size(14.dp))
                Text("Tasks", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            if (minutes) Pill(onClick = null, background = h.fill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                Icon(AppIcons.NoteDoc, null, tint = h.fg, modifier = Modifier.size(14.dp))
                Text("Minutes", color = h.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Prototype: plays a sample ${cur.name} meeting; transcription and cloud are simulated.",
            color = h.fg.copy(alpha = 0.75f), fontSize = 13.sp,
        )
    }
}
