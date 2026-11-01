package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.notes.NoteRoute
import com.gabriele.pallino.ui.notes.NoteViewModel
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesRoute
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.ui.capture.CaptureRoute
import com.gabriele.pallino.ui.capture.CaptureState
import com.gabriele.pallino.ui.capture.CaptureViewModel
import com.gabriele.pallino.ui.focus.FocusRoute
import com.gabriele.pallino.ui.focus.FocusViewModel
import com.gabriele.pallino.ui.profile.ProfileRoute
import com.gabriele.pallino.ui.profile.ProfileViewModel
import com.gabriele.pallino.ui.spaces.NEW_SPACE
import com.gabriele.pallino.ui.welcome.WelcomeRoute
import com.gabriele.pallino.ui.welcome.WelcomeViewModel
import com.gabriele.pallino.ui.spaces.SpaceRoute
import com.gabriele.pallino.ui.spaces.SpaceViewModel
import com.gabriele.pallino.ui.meeting.MeetingReviewScreen
import com.gabriele.pallino.ui.meeting.MeetingScreen
import com.gabriele.pallino.ui.meeting.MeetingViewModel
import com.gabriele.pallino.ui.search.SearchRoute
import com.gabriele.pallino.ui.tasks.TaskRoute
import com.gabriele.pallino.ui.tasks.TaskViewModel
import com.gabriele.pallino.ui.tasks.TasksRoute
import com.gabriele.pallino.ui.tasks.TasksViewModel
import com.gabriele.pallino.ui.search.SearchViewModel
import com.gabriele.pallino.ui.theme.*
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.gabriele.pallino.data.AppStore
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.logic.alarms
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import kotlinx.coroutines.delay
import java.time.LocalDateTime

enum class Screen { Capture, Search, Focus, Tasks, Notes, Archive, Templates, Note, Task, Meeting, MeetingReview, Profile, Space }

/** Shows a short confirmation at the top of the screen, like the design's toast, with an [action] such as Undo. */
class Toaster {
    var message by mutableStateOf<String?>(null)
        private set
    var key by mutableIntStateOf(0)
        private set
    var action by mutableStateOf<Pair<String, () -> Unit>?>(null)
        private set

    fun show(msg: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        message = msg
        action = if (actionLabel != null && onAction != null) actionLabel to onAction else null
        key++
    }

    fun hide() {
        message = null
        action = null
    }
}

/** "[msg]" with Undo, which puts trash entry [trashed] back (Profile → Trash keeps it 30 days otherwise). */
fun Toaster.deleted(msg: String, store: AppStore, trashed: Long?) {
    if (trashed == null) show(msg) else show(msg, "Undo") { if (store.restore(trashed)) show("Put back") }
}

/** Where a notification sends the app: a task's page (a reminder), Tasks (the morning), Focus's review (the evening). */
sealed interface Open {
    data object App : Open
    data class Task(val id: TaskId) : Open
    data object Tasks : Open
    data object Review : Open
}

/** The app's screens. [open] is where a notification asks to go; [onOpened] says it has been done. */
@Composable
fun Pallino(open: Open? = null, onOpened: () -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ProfilePhoto.load(context) }
    val store = remember { (context.applicationContext as PallinoApp).store }
    val capture = remember { CaptureState() }
    val container = remember { (context.applicationContext as PallinoApp).container }
    val search: SearchViewModel = viewModel(factory = SearchViewModel.factory(container))
    val notesModel: NotesViewModel = viewModel(key = "notes", factory = NotesViewModel.factory(container, NotesMode.Notes))
    val archiveModel: NotesViewModel = viewModel(key = "archive", factory = NotesViewModel.factory(container, NotesMode.Archive))
    val templatesModel: NotesViewModel = viewModel(key = "templates", factory = NotesViewModel.factory(container, NotesMode.Templates))
    val tasksModel: TasksViewModel = viewModel(factory = TasksViewModel.factory(container))
    val captureModel: CaptureViewModel = viewModel(factory = CaptureViewModel.factory(container))
    val focusModel: FocusViewModel = viewModel(factory = FocusViewModel.factory(container))
    val meetingModel: MeetingViewModel = viewModel(factory = MeetingViewModel.factory(container))
    var searchFocusRequest by remember { mutableIntStateOf(0) }
    var searchBack by remember { mutableStateOf(Screen.Capture) }
    val toaster = remember { Toaster() }
    var screen by remember { mutableStateOf(Screen.Capture) }
    var openNote by remember { mutableStateOf(NoteId("")) }
    var noteStartEditing by remember { mutableStateOf(false) }
    var tasksNoteFilter by remember { mutableStateOf<NoteId?>(null) }
    var noteBack by remember { mutableStateOf(Screen.Notes) }
    var openTask by remember { mutableStateOf(TaskId("")) }
    var taskBack by remember { mutableStateOf(Screen.Tasks) }
    // task pages opened from task pages (parent ↔ subtask), so Back walks the same way
    val taskTrail = remember { mutableStateListOf<TaskId>() }

    fun taskBackStep() {
        if (taskTrail.isNotEmpty()) openTask = taskTrail.removeAt(taskTrail.lastIndex) else screen = taskBack
    }

    var openMeeting by remember { mutableStateOf("") }
    var openSpace by remember { mutableStateOf(store.space) }

    fun nav(tab: NavTab) {
        if (tab == NavTab.Search && screen == Screen.Search) { searchFocusRequest++; return }
        if (tab == NavTab.Add && store.sharedSpaceNavigation && store.sharedSpaceScope == null) store.selectSpaceScope(store.space)
        if (tab == NavTab.Search && screen != Screen.Search) searchBack = screen
        tasksNoteFilter = null
        screen = when (tab) {
            NavTab.Add -> Screen.Capture
            NavTab.Tasks -> Screen.Tasks
            NavTab.Focus -> Screen.Focus
            NavTab.Notes -> Screen.Notes
            NavTab.Search -> Screen.Search
        }
    }

    fun openNoteFrom(from: Screen, id: NoteId, edit: Boolean = false) {
        openNote = id
        noteStartEditing = edit
        noteBack = from
        screen = Screen.Note
    }

    fun openTaskFrom(from: Screen, id: TaskId) {
        taskTrail.clear()
        openTask = id
        taskBack = from
        screen = Screen.Task
    }

    fun endMeeting() {
        capture.meeting = false
        capture.isNote = false
        screen = Screen.Capture
    }

    // Dark status-bar icons only on the light screens (in the light theme): Search, the beige welcome, and every
    // header in low colour; the navigation bar sits on the page, so it follows the theme.
    val view = LocalView.current
    val dark = Appearance.dark
    val lightTop = Appearance.lowColour || !store.hasUser || screen == Screen.Search
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val bars = WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = !dark && lightTop
            bars.isAppearanceLightNavigationBars = !dark
        }
    }

    // a reminder's notification was tapped: its task's page, with Back going to Add
    // (named apart from openTask above: the same name hid it, and a tapped reminder never opened its task)
    var reviewNow by remember { mutableStateOf(false) }
    LaunchedEffect(open, store.hasUser) {
        if (open != null && store.hasUser) {
            when (open) {
                Open.App -> {
                    val hasDraft = capture.text.text.isNotBlank() || capture.title.text.isNotBlank() || capture.body.text.isNotBlank() || capture.list.body().isNotBlank()
                    val overview = screen in setOf(Screen.Capture, Screen.Tasks, Screen.Notes, Screen.Focus, Screen.Archive, Screen.Templates)
                    if (overview && !hasDraft && !capture.listening && !capture.meeting) {
                        if (store.applyOpeningSpace() != null) screen = Screen.Capture
                    }
                }
                is Open.Task -> if (store.task(open.id) != null) {
                    store.applyOpeningSpace(notificationTaskId = open.id)
                    openTaskFrom(Screen.Capture, open.id)
                }
                Open.Tasks -> {
                    tasksNoteFilter = null
                    screen = Screen.Tasks
                }
                Open.Review -> {
                    reviewNow = true
                    screen = Screen.Focus
                }
            }
            onOpened()
        }
    }

    // Reminders need notifications: the first time one is set (a task with a time, or ";…"), the app asks.
    // Then, once, exact alarms: without them Android can show a reminder some minutes late.
    var offerExact by remember { mutableStateOf(false) }
    fun maybeOfferExact() {
        if (Notifier.canNotify(context) && !ReminderAlarms.exact(context) && !ReminderAlarms.askedForExact(context)) {
            ReminderAlarms.markAskedExact(context)
            offerExact = true
        }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) maybeOfferExact() else toaster.show("Reminders are off: you can allow notifications in Profile")
    }
    val needsNotifications = store.hasUser &&
        alarms(store.tasks, store.today, store.reminderLead, store.summaryAt, store.eveningAt).any { it.at.isAfter(LocalDateTime.now()) }
    LaunchedEffect(needsNotifications) {
        if (!needsNotifications) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(context) && !ReminderAlarms.askedForPermission(context)) {
            ReminderAlarms.markAsked(context)
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            maybeOfferExact()
        }
    }
    if (offerExact && Build.VERSION.SDK_INT >= 31) {
        AlertDialog(
            onDismissRequest = { offerExact = false },
            title = { Text("Reminders on the minute") },
            text = { Text("Android may show a reminder up to 10 minutes late unless Pallino can use exact alarms. You can change this later in Profile.") },
            confirmButton = {
                TextButton(onClick = {
                    offerExact = false
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                }) { Text("Allow") }
            },
            dismissButton = { TextButton(onClick = { offerExact = false }) { Text("Not now") } },
        )
    }

    // No name saved (first launch, or after Erase data): start over from the welcome screen.
    LaunchedEffect(store.hasUser) {
        if (!store.hasUser) {
            screen = Screen.Capture
            tasksNoteFilter = null
            taskTrail.clear()
            capture.meeting = false
            capture.isNote = false
        }
    }

    BackHandler(enabled = store.hasUser && screen != Screen.Capture) {
        when (screen) {
            Screen.Note -> screen = noteBack
            Screen.Search -> screen = searchBack
            Screen.Task -> taskBackStep()
            Screen.Tasks -> screen = if (tasksNoteFilter != null) Screen.Note.also { tasksNoteFilter = null } else Screen.Capture
            Screen.MeetingReview -> screen = Screen.Focus
            Screen.Space -> screen = Screen.Profile
            Screen.Archive, Screen.Templates -> screen = Screen.Notes
            Screen.Meeting -> endMeeting()
            else -> screen = Screen.Capture
        }
    }

    // Pallino Cloud, simulated: each meeting sent comes back processed after a few seconds.
    val processing = store.meetingJobs.filter { !it.ready }.map { it.id }
    LaunchedEffect(processing) {
        processing.forEach { id ->
            delay(6000)
            store.markMeetingReady(id)
            toaster.show("Meeting processed: review it in Focus")
        }
    }

    // the messages ViewModels post (with Undo, Open…): shown here, where they outlive the screen that posted them
    val message by container.messages.current.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let { m ->
            if (m.action == null) toaster.show(m.text) else toaster.show(m.text, m.action) { container.messages.act(m.id) }
            container.messages.shown(m.id)
        }
    }

    LaunchedEffect(toaster.key) {
        if (toaster.message != null) {
            // longer with an action, to reach it
            delay(if (toaster.action != null) 6000 else 2200)
            toaster.hide()
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.Surface)) {
        if (!store.hasUser) WelcomeRoute(WelcomeViewModel.factory(container), toaster) else AnimatedContent(
            targetState = screen,
            // every screen, Search too, comes in the same way
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Capture -> CaptureRoute(
                    viewModel = captureModel,
                    state = capture,
                    toaster = toaster,
                    onNav = ::nav,
                    onStartMeeting = { screen = Screen.Meeting },
                    onOpenProfile = { screen = Screen.Profile },
                )
                Screen.Search -> SearchRoute(
                    viewModel = search,
                    onNav = ::nav,
                    focusRequest = searchFocusRequest,
                    onOpenNote = { openNoteFrom(Screen.Search, it.id) },
                    onOpenTask = { openTaskFrom(Screen.Search, it) },
                )
                Screen.Tasks -> TasksRoute(
                    viewModel = tasksModel,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Tasks, it) },
                    noteFilter = tasksNoteFilter,
                    onClearNoteFilter = { tasksNoteFilter = null },
                )
                Screen.Task -> TaskRoute(
                    factory = TaskViewModel.factory(container, openTask),
                    taskId = openTask,
                    onBack = ::taskBackStep,
                    onOpenNote = { openNoteFrom(Screen.Task, it) },
                    onOpenTask = { id ->
                        taskTrail.add(openTask)
                        openTask = id
                    },
                )
                Screen.Profile -> ProfileRoute(
                    factory = ProfileViewModel.factory(container),
                    toaster = toaster,
                    onBack = { screen = Screen.Capture },
                    onOpenSpace = {
                        openSpace = it
                        screen = Screen.Space
                    },
                )
                Screen.Space -> SpaceRoute(
                    factory = SpaceViewModel.factory(container, openSpace), spaceId = openSpace,
                    onBack = { screen = Screen.Profile },
                    onCreated = { openSpace = it },
                )
                Screen.Focus -> FocusRoute(
                    viewModel = focusModel,
                    startReview = reviewNow,
                    onReviewStarted = { reviewNow = false },
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Focus, it) },
                    onOpenMeeting = { id ->
                        openMeeting = id
                        screen = Screen.MeetingReview
                    },
                )
                Screen.Notes -> NotesRoute(
                    notesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Notes, it.id) },
                    onOpenArchive = { screen = Screen.Archive },
                    onOpenTemplates = { screen = Screen.Templates },
                )
                // the archived notes and lists: a note opened from here comes back here
                Screen.Archive -> NotesRoute(
                    archiveModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Archive, it.id) },
                    onBack = { screen = Screen.Notes },
                )
                Screen.Templates -> NotesRoute(
                    templatesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Templates, it.id) },
                    onBack = { screen = Screen.Notes },
                    onCreateTemplate = { space ->
                        val template = store.addNote(Note(NoteId.new(), space, "New template", "", type = NoteType.Template))
                        openNoteFrom(Screen.Templates, template.id, edit = true)
                    },
                )
                Screen.Note -> NoteRoute(
                    factory = NoteViewModel.factory(container, openNote),
                    noteId = openNote,
                    toaster = toaster,
                    onBack = { screen = noteBack },
                    onOpenTasksForNote = { id ->
                        tasksNoteFilter = id
                        screen = Screen.Tasks
                    },
                    onOpenNote = { id -> openNoteFrom(if (store.note(id)?.isTemplate == true) Screen.Templates else noteBack, id) },
                    initialEditing = noteStartEditing,
                    onUseTemplate = { id ->
                        store.useTemplate(id)?.let { created ->
                            openNoteFrom(Screen.Notes, created.id, edit = true)
                            toaster.show("Note created from template")
                        }
                    },
                )
                Screen.MeetingReview -> MeetingReviewScreen(meetingModel, jobId = openMeeting, onDone = { screen = Screen.Focus })
                Screen.Meeting -> MeetingScreen(
                    viewModel = meetingModel,
                    space = store.space,
                    pullTasks = store.meetingTasks,
                    writeMinutes = store.meetingMinutes,
                    toaster = toaster,
                    onDone = ::endMeeting,
                )
            }
        }

        AnimatedVisibility(
            visible = toaster.message != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ToastBar(toaster.message.orEmpty(), toaster.action) { toaster.action?.second?.invoke() }
        }
    }
}

@Composable
private fun ToastBar(message: String, action: Pair<String, () -> Unit>?, onAction: () -> Unit) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 100.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .background(Ink.Toast, RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(message, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (action != null) {
                Text(
                    action.first, color = Brand.Beige, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                )
            }
        }
    }
}
