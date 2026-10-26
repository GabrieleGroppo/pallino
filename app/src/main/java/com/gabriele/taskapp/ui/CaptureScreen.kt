package com.gabriele.taskapp.ui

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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.logic.projectTokenAtCursor
import com.gabriele.taskapp.logic.projectSlug
import com.gabriele.taskapp.logic.projectNameFrom
import com.gabriele.taskapp.logic.projectKey
import com.gabriele.taskapp.data.Project
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Space
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.data.dayLabel
import com.gabriele.taskapp.data.dateLabel
import com.gabriele.taskapp.data.People
import com.gabriele.taskapp.data.Task
import com.gabriele.taskapp.logic.NoteStats
import com.gabriele.taskapp.logic.TaskParse
import com.gabriele.taskapp.logic.prioLabel
import com.gabriele.taskapp.logic.buildNote
import com.gabriele.taskapp.logic.continueLists
import com.gabriele.taskapp.logic.noteTags
import com.gabriele.taskapp.logic.toggleTodoLine
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs

/** What is being written on Capture; kept above the screen so it survives a trip to Search or Tasks. */
class CaptureState {
    var isNote by mutableStateOf(false)
    /** Meeting mode (AI): listens to a meeting and pulls out tasks and minutes. */
    var meeting by mutableStateOf(false)
    var text by mutableStateOf(TextFieldValue(""))
    var title by mutableStateOf(TextFieldValue(""))
    var body by mutableStateOf(TextFieldValue(""))
    var preview by mutableStateOf(false)
    var listening by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var holding by mutableStateOf(false)
    /** Project for what is being written; ignored if it isn't in the current space. */
    var projectId by mutableStateOf<String?>(null)
}

private class Tile(
    val label: String,
    val icon: ImageVector,
    val set: Boolean,
    val big: Boolean = false,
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

private val PrioColors = mapOf(1 to Color(0xFFC62A3D), 2 to Color(0xFFC25E00), 3 to Color(0xFF2F5FD0), 4 to Color(0xFF6B6B76))

private class Coords {
    var area: LayoutCoordinates? = null
    var writing: LayoutCoordinates? = null
    var dots: LayoutCoordinates? = null
}

private const val VOICE_TASK = "Call the notary tomorrow at 5pm by friday !!! #docs"
private const val VOICE_NOTE = "- [ ] Ask Luca about the venue\n- [ ] Check the budget per person\n- [ ] Send the menu to the caterer"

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
    val main by animateColorAsState(cur.main, tween(300), label = "space")
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val taskFocus = remember { FocusRequester() }
    var taskFocused by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    val coords = remember { Coords() }

    val meeting = state.meeting && store.cloudConnected
    val isNote = state.isNote && !meeting
    val text = state.text.text
    val title = state.title.text
    val body = state.body.text
    val listening = state.listening
    val locked = state.locked

    val showKb = WindowInsets.isImeVisible && (taskFocused || titleFocused || bodyFocused) && !listening && !meeting
    val haptic = LocalHapticFeedback.current

    val parse = remember(isNote, text, title, body) { TaskParse(if (isNote) "$title $body" else text) }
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

    fun appendToken(tok: String) {
        val t = state.text.text
        state.text = state.text.withText((if (t.isNotEmpty() && !t.last().isWhitespace()) "$t " else t) + tok)
        if (!state.listening && (tok == "#" || tok == "@" || tok.endsWith(" "))) {
            runCatching { taskFocus.requestFocus() }
        }
    }

    fun setMode(note: Boolean) {
        if (state.meeting) {
            state.meeting = false
            state.isNote = note
            return
        }
        if (note == state.isNote) return
        clearFocus()
        if (note) {
            val t = state.text.text.trim()
            if (state.title.text.isEmpty() && state.body.text.isBlank() && t.isNotEmpty()) state.title = state.title.withText(t)
            state.isNote = true
            state.preview = false
        } else {
            if (state.text.text.isBlank()) {
                state.text = state.text.withText(
                    listOf(state.title.text.trim(), firstLine(state.body.text)).filter { it.isNotEmpty() }.joinToString(" "),
                )
            }
            state.isNote = false
            state.preview = false
        }
    }

    fun setMeeting() {
        clearFocus()
        state.listening = false
        state.meeting = true
    }

    val canAdd = !meeting && if (isNote) title.isNotBlank() || body.isNotBlank() else text.isNotBlank()

    fun add() {
        if (!canAdd) return
        if (isNote) {
            // an &project written in the note wins over the one picked from the tile (see AppStore.commitNote)
            store.addNote(buildNote(idx, title, body).copy(projectId = chosenProject?.id))
        } else {
            store.addTask(parse.toTask(idx).copy(projectId = parse.projectToken?.let { store.resolveProject(idx, it).id }))
        }
        state.projectId = null
        state.text = TextFieldValue("")
        state.title = TextFieldValue("")
        state.body = TextFieldValue("")
        state.preview = false
        clearFocus()
        toaster.show((if (isNote) "Note saved to " else "Task added to ") + cur.name)
    }

    // Voice is simulated: the prototype "hears" a sample sentence.
    fun startListening() {
        clearFocus()
        state.listening = true
        state.locked = false
        state.holding = true
    }

    fun stopListening() {
        state.listening = false
        state.locked = false
        state.holding = false
    }

    fun finishListening() {
        stopListening()
        if (state.isNote) {
            val b = state.body.text.trim()
            if (state.title.text.isEmpty()) state.title = state.title.withText("Charity dinner ideas")
            state.body = state.body.withText((if (b.isNotEmpty()) b + "\n" else "") + VOICE_NOTE)
            state.preview = false
        } else {
            val t = state.text.text.trim()
            state.text = state.text.withText((if (t.isNotEmpty()) "$t " else "") + VOICE_TASK)
        }
    }

    fun togglePreview() {
        clearFocus()
        state.preview = !state.preview
    }

    // ---------- context menus for Date and Priority ----------
    fun setText(t: String) {
        state.text = state.text.withText(t)
    }
    val dateWordNow = parse.dateWord?.lowercase()
    val dateMenu = buildList {
        add(MenuEntry.Header("Day"))
        listOf("Today" to "today", "Tomorrow" to "tomorrow", "This weekend" to "sat", "Next week" to "next week").forEach { (label, word) ->
            add(MenuEntry.Item(label, AppIcons.Cal, selected = dateWordNow == word || (word == "sat" && dateWordNow?.startsWith("sat") == true)) {
                setText(parse.withDate(word))
            })
        }
        add(MenuEntry.Item("Pick a date…", AppIcons.CalSmall) { pickDate = true })
        add(MenuEntry.Divider)
        add(MenuEntry.Header("Time"))
        listOf("Morning · 9:00" to "9am", "Afternoon · 14:00" to "2pm", "Evening · 19:00" to "7pm").forEach { (label, t) ->
            add(MenuEntry.Item(label, AppIcons.Clock, selected = parse.time?.replace(" ", "") == t) { setText(parse.withTime(t)) })
        }
        if (parse.dateSet) {
            add(MenuEntry.Divider)
            add(MenuEntry.Item("No date", AppIcons.Close) { setText(parse.withoutDate()) })
        }
    }
    val prioMenu = buildList {
        (1..4).forEach { p ->
            add(MenuEntry.Item(prioLabel(p), AppIcons.FlagFilled, PrioColors[p], selected = parse.prio == p) {
                setText(parse.withPrio(p))
            })
        }
        if (parse.prio != null) {
            add(MenuEntry.Divider)
            add(MenuEntry.Item("No priority", AppIcons.Close) { setText(parse.withPrio(null)) })
        }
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
        isNote && bodyFocused -> state.body
        else -> null
    }
    val typingProject = activeField?.let { projectTokenAtCursor(it.text, it.selection.end) }
    val projectSuggestions = typingProject?.let { part -> projectsHere.filter { projectKey(it.name).startsWith(projectKey(part)) } }.orEmpty()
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

    // ---------- tiles ----------
    val noop = {}
    // only when the space has projects
    val projectTile = if (projectsHere.isEmpty() && projectLabel == null) null else
        Tile("Project", AppIcons.Folder, projectLabel != null, big = true, sub = projectLabel ?: "None", menu = projectMenu, onClick = noop)
    val previewTile = Tile("Preview", AppIcons.Eye, state.preview, big = true, sub = if (state.preview) "On" else "Off") { togglePreview() }
    val tiles: List<Tile> = when {
        meeting -> listOf(
            Tile("Tasks", AppIcons.TaskCircle, store.meetingTasks, big = true, sub = if (store.meetingTasks) "Automatic" else "Off") {
                store.meetingTasks = !store.meetingTasks
            },
            Tile("Minutes", AppIcons.NoteDoc, store.meetingMinutes, big = true, sub = if (store.meetingMinutes) "Automatic" else "Off") {
                store.meetingMinutes = !store.meetingMinutes
            },
        )
        // Notes: Markdown is typed directly, so the controls are the Preview switch and the project.
        isNote -> listOfNotNull(previewTile, projectTile)
        else -> listOf(
            Tile("Date", AppIcons.Cal, parse.dateSet, big = true, sub = if (parse.dateSet) parse.dateVal else "No date", menu = dateMenu, onClick = noop),
            Tile("Priority", AppIcons.Flag, parse.prio != null, big = true, sub = if (parse.prio != null) parse.prioVal else "None", menu = prioMenu, onClick = noop),
            Tile(if (parse.deadlineWord != null) "Deadline: ${parse.deadlineVal}" else "Deadline", AppIcons.Alarm, parse.deadlineWord != null,
                onClick = if (parse.deadlineWord != null) noop else ({ appendToken("by friday") })),
            Tile(if (parse.tags.isNotEmpty()) "Tags: ${parse.tagVal}" else "Tags", AppIcons.Tag, parse.tags.isNotEmpty(),
                onClick = if (parse.tags.isNotEmpty()) noop else ({ appendToken("#") })),
            Tile(if (parse.who != null) "Assigned to ${parse.whoVal}" else "Assign", AppIcons.User, parse.who != null,
                onClick = if (parse.who != null) noop else ({ appendToken("@") })),
            Tile(if (parse.location != null) "Location: ${parse.locVal}" else "Location", AppIcons.Place, parse.location != null,
                onClick = if (parse.location != null) noop else ({ appendToken("at ") })),
        ) + listOfNotNull(projectTile, previewTile)
    }

    // Variant A: one scrollable row above the keyboard (set items first for tasks).
    val projectPill = projectTile?.let { Tile(projectLabel ?: "Project", it.icon, it.set, menu = projectMenu, onClick = noop) }
    val previewPill = Tile("Preview", AppIcons.Eye, state.preview) { togglePreview() }
    val pills: List<Tile> = if (isNote) {
        listOfNotNull(previewPill, projectPill)
    } else if (meeting) {
        emptyList()
    } else {
        val raw = listOf(
            Tile(if (parse.dateSet) parse.dateVal else "Date", AppIcons.Cal, parse.dateSet, menu = dateMenu, onClick = noop),
            Tile(if (parse.prio != null) parse.prioVal else "Priority", AppIcons.Flag, parse.prio != null, menu = prioMenu, onClick = noop),
            Tile(if (parse.deadlineWord != null) "By ${parse.deadlineVal}" else "Deadline", AppIcons.Alarm, parse.deadlineWord != null, onClick = tiles[2].onClick),
            Tile(if (parse.tags.isNotEmpty()) parse.tagVal else "Tags", AppIcons.Tag, parse.tags.isNotEmpty(), onClick = tiles[3].onClick),
            Tile(if (parse.who != null) parse.whoVal else "Assign", AppIcons.User, parse.who != null, onClick = tiles[4].onClick),
            Tile(if (parse.location != null) parse.locVal else "Location", AppIcons.Place, parse.location != null, onClick = tiles[5].onClick),
        ) + listOfNotNull(projectPill, previewPill)
        raw.filter { it.set } + raw.filter { !it.set }
    }

    // ---------- feedback row ----------
    val taskPreview = !isNote && state.preview
    val chips: List<String> = when {
        // the task preview already shows what was understood
        meeting || taskPreview -> emptyList()
        isNote -> buildList {
            if (stats.todos > 0) add("${stats.todos} " + if (stats.todos == 1) "to-do" else "to-dos")
            if (stats.hasHeading) add("Headings")
            val tags = noteTags("$title $body")
            if (tags.isNotEmpty()) add("#" + tags[0] + if (tags.size > 1) " +${tags.size - 1}" else "")
        }
        else -> parse.chips
    }

    val suggest: Pair<String, () -> Unit>? = when {
        listening || meeting || taskPreview -> null
        !isNote && (text.contains('\n') || text.length > 120) -> "Looks like a note · switch" to { setMode(true) }
        isNote && parse.dateSet && !body.contains('\n') && (title + body).length < 90 -> "Looks like a task · switch" to { setMode(false) }
        else -> null
    }

    // Values the long-lived gesture handlers read.
    val hasText = if (isNote) title.isNotEmpty() || body.isNotEmpty() else text.isNotEmpty()
    val latestHasText by rememberUpdatedState(hasText)
    val latestCanAdd by rememberUpdatedState(canAdd)
    val latestMeeting by rememberUpdatedState(meeting)
    val onSwipeRight by rememberUpdatedState({ clearFocus(); stopListening(); onOpenSearch() })
    val onSwipeVertical by rememberUpdatedState({ d: Int -> go(d) })
    val onAddAction by rememberUpdatedState({ add() })
    val onStartListening by rememberUpdatedState({ startListening() })
    val onFinishListening by rememberUpdatedState({ finishListening() })
    val onMeetingStart by rememberUpdatedState(onStartMeeting)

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
                    Pill(onClick = { clearFocus(); onOpenSearch() }, background = OnColorFill, modifier = Modifier.weight(1f)) {
                        Icon(AppIcons.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Search notes & tasks", color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(OnColorFill)
                            .clickable(role = Role.Button) { clearFocus(); onOpenProfile() }
                            .semantics { contentDescription = "Profile and settings" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(store.initials, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // space switcher + task/note toggle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(onClick = { go(1) }, background = OnColorFill, startPad = 18.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "Switch space. Current: ${cur.name}" }) {
                        Text(cur.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Icon(AppIcons.UpDown, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(OnColorFill)
                            .padding(2.dp),
                    ) {
                        Segment("Task", AppIcons.TaskCircle, !isNote && !meeting, cur) { setMode(false) }
                        Segment("Note", AppIcons.NoteDoc, isNote, cur) { setMode(true) }
                        // meetings need the remote AI: without a cloud account the app is offline-only and hides them
                        if (store.cloudConnected) Segment("Meeting", AppIcons.Sparkle, meeting, cur) { setMeeting() }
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
                        meeting -> MeetingIntro(cur, store.meetingTasks, store.meetingMinutes)
                        listening -> ListeningView(isNote, locked)
                        !isNote && state.preview -> TaskPreview(
                            parse.toTask(idx), projectNow?.name,
                            Modifier.fillMaxSize().padding(top = 4.dp, end = endPad),
                        ) { state.preview = false }
                        !isNote -> BasicTextField(
                            value = state.text,
                            onValueChange = { state.text = it },
                            textStyle = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 4.dp, end = endPad)
                                .focusRequester(taskFocus)
                                .onFocusChanged { taskFocused = it.isFocused },
                            decorationBox = { inner ->
                                Box {
                                    if (state.text.text.isEmpty()) {
                                        Text("What needs doing?", color = Color.White.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp)
                                    }
                                    inner()
                                }
                            },
                        )
                        else -> Column(Modifier.fillMaxSize().padding(end = endPad)) {
                            val bodyFocus = remember { FocusRequester() }
                            BasicTextField(
                                value = state.title,
                                onValueChange = { state.title = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
                                cursorBrush = SolidColor(Color.White),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { state.preview = false; runCatching { bodyFocus.requestFocus() } }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .onFocusChanged { titleFocused = it.isFocused },
                                decorationBox = { inner ->
                                    Box {
                                        if (state.title.text.isEmpty()) Text("Title", color = Color.White.copy(alpha = 0.8f), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                                        inner()
                                    }
                                },
                            )
                            if (!state.preview) {
                                BasicTextField(
                                    value = state.body,
                                    onValueChange = { state.body = continueLists(state.body, it) },
                                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp, lineHeight = 25.sp),
                                    cursorBrush = SolidColor(Color.White),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(top = 10.dp)
                                        .focusRequester(bodyFocus)
                                        .onFocusChanged { bodyFocused = it.isFocused },
                                    decorationBox = { inner ->
                                        Box {
                                            if (state.body.text.isEmpty()) Text("Write freely. Markdown works here.", color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp, lineHeight = 25.sp)
                                            inner()
                                        }
                                    },
                                )
                            } else {
                                NotePreview(body, cur.main, Modifier.weight(1f).padding(top = 10.dp)) { line ->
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
                                Pill(onClick = action, background = Color.White, height = 36.dp, startPad = 10.dp, endPad = 14.dp,
                                    modifier = Modifier.shadow(4.dp, RoundedCornerShape(18.dp))) {
                                    Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                    Text(label, color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (!listening && !showKb && chips.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    chips.forEach { c ->
                                        Pill(onClick = null, background = OnColorFill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                                            Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text(c, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                            if (!listening && !showKb && !meeting && chips.isEmpty() && suggest == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(AppIcons.Sparkle, null, tint = Color.White, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                                    Text(
                                        when {
                                            isNote -> "Markdown works: # heading, - list, - [ ] to-do. #tag and &project too."
                                            taskPreview -> "Preview: this is how the task will be saved in ${cur.name}. Tap it to keep writing."
                                            else -> "Write it or say it: tomorrow 5pm, !!!, #tag, &project. Swipe up or down to change space."
                                        },
                                        color = Color.White, fontSize = 14.sp, lineHeight = 20.sp,
                                    )
                                }
                            }
                            if (locked) {
                                Pill(onClick = { stopListening() }, background = OnColorFill, startPad = 12.dp, endPad = 16.dp) {
                                    Icon(AppIcons.Trash, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // Mic when empty (hold to talk, slide up to lock, tap for hands-free), send when there is text.
                        val holdScale by animateFloatAsState(if (state.holding && !locked) 1.18f else 1f, label = "hold")
                        val aria = when {
                            meeting -> "Start meeting"
                            listening -> if (locked) "Done" else "Release to finish"
                            canAdd -> if (isNote) "Save note" else "Add task"
                            else -> "Hold to talk, tap for hands-free"
                        }
                        Box(
                            Modifier
                                .scale(holdScale)
                                .size(56.dp)
                                .shadow(8.dp, CircleShape)
                                .clip(CircleShape)
                                .background(if (listening && locked) Ink.Toast else Color.White)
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
                                !listening && canAdd -> AppIcons.Send
                                else -> AppIcons.Mic
                            }
                            Icon(icon, null, tint = if (listening && locked) Color.White else cur.main, modifier = Modifier.size(24.dp))
                        }
                    }
                    if (listening && state.holding && !locked) {
                        LockPill(cur, Modifier.align(Alignment.BottomEnd).padding(end = 6.dp).floatAbove(78.dp))
                    }
                }
            }

            SpaceDots(
                count = Spaces.size,
                current = idx,
                names = Spaces.map { it.name },
                onPick = { i ->
                    store.space = i
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 140.dp, end = 8.dp)
                    .onGloballyPositioned { coords.dots = it },
            )
        }

        // ---------- below: quick-settings tiles + navigation, or the bar above the keyboard ----------
        if (!showKb) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(Color.White),
            ) {
                // the quick options for tasks can be turned off in Profile
                // the tiles can be turned off in Profile, separately for tasks and notes
                if (meeting || if (isNote) store.showNoteTiles else store.showTaskTiles) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                        TileGrid(tiles, cur, onColor = false)
                    }
                }
                BottomNav(
                    selected = NavTab.Add,
                    activeBg = cur.container,
                    activeFg = cur.dark,
                    onSelect = { tab -> if (tab != NavTab.Add) { clearFocus(); stopListening(); onNav(tab) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (typingProject != null) {
            // writing "&…": the space's projects that match, or a new one
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Project", color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                projectSuggestions.forEach { p ->
                    Pill(onClick = { completeProject(p.name) }, background = cur.container, startPad = 12.dp, endPad = 14.dp,
                        modifier = Modifier.semantics { contentDescription = "Project ${p.name}" }) {
                        Icon(AppIcons.Folder, null, tint = cur.dark, modifier = Modifier.size(18.dp))
                        Text(p.name, color = cur.dark, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
        } else if (store.showKeyboardBar) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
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

    if (pickDate) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickDate = false
                    picker.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        setText(parse.withDate("${d.dayOfMonth}/${d.monthValue}"))
                    }
                }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = picker)
        }
    }
}

@Composable
private fun Segment(label: String, icon: ImageVector, on: Boolean, cur: Space, onClick: () -> Unit) {
    Pill(onClick = onClick, background = if (on) Color.White else Color.Transparent, height = 40.dp, startPad = 12.dp, endPad = if (on) 14.dp else 12.dp,
        modifier = Modifier.semantics { contentDescription = if (on) "$label, selected" else label }) {
        val fg = if (on) cur.dark else Color.White
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        // only the selected mode shows its name, so three modes fit next to the space switcher
        if (on) Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The dots on the right, one per space. Tap one, or slide along them, to change space; each change ticks.
 */
@Composable
private fun SpaceDots(count: Int, current: Int, names: List<String>, onPick: (Int) -> Unit, modifier: Modifier) {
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
            .semantics { contentDescription = "Space: ${names.getOrNull(current)}, ${current + 1} of $count. Tap or slide to change." },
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
                        .background(if (i == current) Color.White else Color.White.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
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
                containerColor = Color.White,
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
private fun TaskPreview(task: Task, project: String?, modifier: Modifier, onEdit: () -> Unit) {
    Column(
        modifier.clickable(onClickLabel = "Edit the task", onClick = onEdit),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (task.title.isBlank()) {
            Text("Nothing to preview yet", color = Color.White.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 6.dp).size(26.dp).border(2.5.dp, Color.White, CircleShape))
            Text(task.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 35.sp, letterSpacing = (-0.3).sp)
        }
        val facts = buildList {
            add(AppIcons.Cal to (dayLabel(task.day) + if (task.time.isNotEmpty()) " · ${task.time}" else ""))
            task.deadline?.let { add(AppIcons.Alarm to "Deadline ${dateLabel(it)}") }
            if (task.prio < 4) add(AppIcons.FlagFilled to prioLabel(task.prio))
            project?.let { add(AppIcons.Folder to it) }
            task.tags.forEach { add(AppIcons.Tag to "#$it") }
            if (task.who.isNotEmpty()) add(AppIcons.User to (People[task.who] ?: task.who))
            if (task.location.isNotEmpty()) add(AppIcons.Place to task.location)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.forEach { (icon, label) ->
                Pill(onClick = null, background = OnColorFill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** Quick-settings style tiles: big ones two per row on top, small ones below. */
@Composable
private fun TileGrid(tiles: List<Tile>, cur: Space, onColor: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val bigs = tiles.filter { it.big }
        val smalls = tiles.filter { !it.big }
        bigs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { BigTile(it, cur, onColor, Modifier.weight(1f)) }
            }
        }
        if (smalls.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            smalls.forEach { SmallTile(it, cur, onColor, Modifier.weight(1f)) }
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
            else -> Color.White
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
private fun SmallTile(t: Tile, cur: Space, onColor: Boolean, modifier: Modifier) = WithMenu(t, modifier) { tap ->
    val (bg, fg) = tileColors(t.set, cur, onColor)
    val shape = RoundedCornerShape(if (onColor) 16.dp else 18.dp)
    val tileBg by animateColorAsState(bg, label = "tile")
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (onColor) 44.dp else 52.dp)
            .clip(shape)
            .background(tileBg)
            .clickable(role = Role.Button, onClick = tap)
            .semantics { contentDescription = t.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(t.icon, null, tint = fg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ListeningView(isNote: Boolean, locked: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(end = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        val transition = rememberInfiniteTransition(label = "wave")
        Row(Modifier.height(96.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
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
                        .graphicsLayer { scaleY = s }
                        .background(Color.White, RoundedCornerShape(3.dp)),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (isNote) "Ramble away…" else "Listening…", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
            if (locked) {
                Pill(onClick = null, background = OnColorFill, height = 28.dp, startPad = 8.dp, endPad = 10.dp) {
                    Icon(AppIcons.Lock, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Locked", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Text(
            (if (locked) "Hands-free. Tap done when you’re finished, or cancel." else "Release to finish. Slide up to lock and talk hands-free.") +
                if (isNote) " I’ll turn it into a tidy note." else "",
            color = Color.White, fontSize = 15.sp, lineHeight = 22.sp,
        )
    }
}

/** Places the element [gap] above its slot without taking any height, so it floats over the layout. */
private fun Modifier.floatAbove(gap: Dp) = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    layout(p.width, 0) { p.place(0, -p.height - gap.roundToPx()) }
}

@Composable
private fun LockPill(cur: Space, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "nudge")
    val y by transition.animateFloat(0f, -6f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "nudgeY")
    Column(
        modifier
            .graphicsLayer { translationY = y * density }
            .size(width = 44.dp, height = 100.dp)
            .background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(22.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(AppIcons.Lock, null, tint = cur.dark, modifier = Modifier.size(20.dp))
        Icon(AppIcons.ChevronUp, null, tint = cur.dark, modifier = Modifier.size(18.dp))
    }
}

/** Meeting mode, before starting: what the AI will do. */
@Composable
private fun MeetingIntro(cur: Space, tasks: Boolean, minutes: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 4.dp, end = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Meeting", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
        Text(
            "Put the phone on the table and tap the button. This phone transcribes; afterwards Pallino Cloud " + when {
                tasks && minutes -> "pulls out the tasks and writes the minutes."
                tasks -> "pulls out the tasks."
                minutes -> "writes the minutes."
                else -> "keeps the transcript."
            },
            color = Color.White, fontSize = 17.sp, lineHeight = 25.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tasks) Pill(onClick = null, background = OnColorFill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                Icon(AppIcons.TaskCircle, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text("Tasks", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            if (minutes) Pill(onClick = null, background = OnColorFill, height = 32.dp, startPad = 10.dp, endPad = 12.dp) {
                Icon(AppIcons.NoteDoc, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text("Minutes", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Prototype: plays a sample ${cur.name} meeting; transcription and cloud are simulated.",
            color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp,
        )
    }
}
