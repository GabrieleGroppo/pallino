package me.pallino.ui

import me.pallino.data.settings.ColourMode
import me.pallino.ui.notes.NoteRoute
import me.pallino.ui.capture.CaptureAction
import me.pallino.ui.capture.NoteTarget
import me.pallino.ui.notes.LocalNoteTasks
import me.pallino.ui.notes.NoteTasks
import me.pallino.ui.notes.TaskClips
import me.pallino.ui.notes.NoteViewModel
import me.pallino.ui.notes.NotesAction
import me.pallino.data.settings.HomeSection
import me.pallino.ui.notes.NotesMode
import me.pallino.ui.notes.NotesRoute
import me.pallino.ui.notes.NotesViewModel
import me.pallino.ui.notes.rememberNotesScroll
import me.pallino.ui.notes.StartFormulaFonts
import me.pallino.ui.capture.CaptureRoute
import me.pallino.ui.capture.CaptureViewModel
import me.pallino.ui.focus.FocusRoute
import me.pallino.ui.focus.FocusViewModel
import me.pallino.ui.focus.PomodoroRoute
import me.pallino.ui.focus.PomodoroViewModel
import me.pallino.ui.timeline.TimelineRoute
import me.pallino.ui.timeline.TimelineViewModel
import me.pallino.BuildConfig
import me.pallino.ui.account.AccountRoute
import me.pallino.ui.keys.ApiKeysRoute
import me.pallino.ui.keys.ApiKeysViewModel
import me.pallino.ui.account.AccountViewModel
import me.pallino.ui.profile.ProfileRoute
import me.pallino.ui.profile.ProfileViewModel
import me.pallino.ui.welcome.WelcomeRoute
import me.pallino.ui.welcome.WelcomeViewModel
import me.pallino.ui.spaces.SpaceConflictDialog
import me.pallino.ui.sharing.JoinSpaceRoute
import me.pallino.ui.notes.NoteHistoryViewModel
import me.pallino.ui.sharing.JoinSpaceViewModel
import me.pallino.ui.spaces.SpaceConflictViewModel
import me.pallino.ui.spaces.SpaceRoute
import me.pallino.ui.spaces.SpaceViewModel
import me.pallino.ui.search.SearchRoute
import me.pallino.ui.tasks.TaskRoute
import me.pallino.ui.tasks.TaskViewModel
import me.pallino.ui.tasks.TasksRoute
import me.pallino.ui.tasks.TasksViewModel
import me.pallino.ui.search.SearchViewModel
import me.pallino.ui.common.LocalPageGestures
import me.pallino.ui.common.PageGestures
import me.pallino.ui.common.pullDown
import me.pallino.ui.menu.PallinoInfoSheet
import me.pallino.ui.menu.SideMenuAction
import me.pallino.ui.menu.SideMenuViewModel
import me.pallino.ui.spaces.NEW_SPACE
import me.pallino.ui.spaces.SPACES_FULL
import me.pallino.ui.spaces.SpacesScreen
import me.pallino.ui.home.HomeRoute
import me.pallino.ui.home.HomeViewModel
import me.pallino.ui.workspace.GoToFolderSheet
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.data.spaces.MAX_SPACES
import me.pallino.data.ProjectId
import me.pallino.logic.NO_PROJECT
import me.pallino.ui.theme.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.LocalDate
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import me.pallino.PallinoApp
import me.pallino.data.Note
import me.pallino.data.NoteType
import me.pallino.data.NoteId
import me.pallino.data.TaskId
import me.pallino.notify.Notifier
import me.pallino.notify.ReminderAlarms
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.time.LocalDateTime
import me.pallino.ui.common.LocalMessages
import me.pallino.ui.common.CelebrationLayer
import me.pallino.ui.common.CelebrationStage
import me.pallino.ui.common.LocalCelebrationStage
import me.pallino.ui.common.Mascot
import me.pallino.ui.common.PallinoMascot
import me.pallino.logic.focus.Mood
import me.pallino.ui.notes.PictureFiles
import me.pallino.ui.notes.LocalPictureFiles
import me.pallino.ui.notes.LocalDiagrams

enum class Screen { Capture, Search, Home, Spaces, Focus, Pomodoro, Timeline, Tasks, Notes, Archive, Templates, Note, Task, Profile, Account, Space, Keys }

/** The page of a tab of the bar. */
private fun screenOf(tab: NavTab) = when (tab) {
    NavTab.Home -> Screen.Home
    NavTab.Tasks -> Screen.Tasks
    NavTab.Focus -> Screen.Focus
    NavTab.Timeline -> Screen.Timeline
    NavTab.Notes -> Screen.Notes
    NavTab.Spaces -> Screen.Spaces
    NavTab.Profile -> Screen.Profile
}

/** The pages of folders, with the path bar at the top, on the page's light colour. */
private val WORKSPACE_SCREENS = setOf(Screen.Home, Screen.Spaces, Screen.Tasks, Screen.Notes, Screen.Focus, Screen.Timeline)

/** The page of an overview of the path. */
private fun screenOf(section: WorkspaceSection) = when (section) {
    WorkspaceSection.Tasks -> Screen.Tasks
    WorkspaceSection.Notes -> Screen.Notes
    WorkspaceSection.Focus -> Screen.Focus
    WorkspaceSection.Timeline -> Screen.Timeline
}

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

/**
 * Where a notification sends the app: a task's page (a reminder), Tasks (the morning), Focus's review (the evening),
 * the Pomodoro page (a focus or a break that ended); or Add for a task, from the launcher's New task shortcut or widget.
 */
sealed interface Open {
    data object App : Open
    data class Task(val id: TaskId) : Open
    data object Tasks : Open
    data object Review : Open
    data object Pomodoro : Open
    data object NewTask : Open
}

/** The app's screens. [open] is where a notification asks to go; [onOpened] says it has been done. */
@Composable
fun Pallino(open: Open? = null, onOpened: () -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ProfilePhoto.load(context) }
    val container = remember { (context.applicationContext as PallinoApp).container }
    val appModel: AppViewModel = viewModel(factory = AppViewModel.factory(container))
    val app by appModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // the theme, light or dark, the colour and the note font chosen in Profile: set before the screens below read them, so none draws with the old
    if (!app.isLoading) {
        if (Appearance.theme != app.theme) Appearance.theme = app.theme
        if (Appearance.colour != app.colour) Appearance.colour = app.colour
        if (Appearance.appTheme != app.appTheme) Appearance.appTheme = app.appTheme
        if (Appearance.noteFont != app.noteFont) Appearance.noteFont = app.noteFont
    }
    val search: SearchViewModel = viewModel(factory = SearchViewModel.factory(container))
    val notesModel: NotesViewModel = viewModel(key = "notes", factory = NotesViewModel.factory(container, NotesMode.Notes))
    val archiveModel: NotesViewModel = viewModel(key = "archive", factory = NotesViewModel.factory(container, NotesMode.Archive))
    val templatesModel: NotesViewModel = viewModel(key = "templates", factory = NotesViewModel.factory(container, NotesMode.Templates))
    // where each list of notes is, kept here: the screens come and go, a note opened from a list comes back to it
    val notesScroll = rememberNotesScroll()
    val archiveScroll = rememberNotesScroll()
    val templatesScroll = rememberNotesScroll()
    val tasksModel: TasksViewModel = viewModel(factory = TasksViewModel.factory(container))
    val captureModel: CaptureViewModel = viewModel(factory = CaptureViewModel.factory(container))
    val capture = captureModel.draft
    val focusModel: FocusViewModel = viewModel(factory = FocusViewModel.factory(container))
    val pomodoroModel: PomodoroViewModel? = if (container.pomodoro != null) viewModel(factory = PomodoroViewModel.factory(container)) else null
    val timelineModel: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(container))
    val toaster = remember { Toaster() }
    val navigation = appModel.navigation
    var screen by navigation::screen
    var openNote by navigation::openNote
    var noteStartEditing by navigation::noteStartEditing
    var tasksNoteFilter by navigation::tasksNoteFilter
    var openTask by navigation::openTask
    val taskTrail = navigation.taskTrail
    var openSpace by navigation::openSpace
    var addBack by navigation::addBack
    // the spaces and projects as folders in the path bar and on the pages, Add as the + over them, the first tab where Back ends
    val sideMenuModel: SideMenuViewModel = viewModel(factory = SideMenuViewModel.factory(container))
    val folders by sideMenuModel.uiState.collectAsStateWithLifecycle()
    val homeModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val gestures = remember { PageGestures() }

    fun taskBackStep() = navigation.backFromTask()

    fun openSearch() {
        tasksNoteFilter = null
        navigation.openSearch()
    }

    fun nav(tab: NavTab) {
        tasksNoteFilter = null
        screen = screenOf(tab)
    }

    fun openNoteFrom(from: Screen, id: NoteId, edit: Boolean = false) = navigation.showNote(from, id, edit)

    fun openTaskFrom(from: Screen, id: TaskId) = navigation.showTask(from, id)

    /** Add has nothing written on it, and isn't listening: it can be set up afresh. */
    fun nothingWritten() = capture.text.text.isBlank() && me.pallino.ui.notes.noteTextEmpty(capture.body.text) && !capture.listening

    /**
     * The + over a list: Add as a page of its own, closed back to [from]. Empty, it takes what is shown there: a note from
     * Notes, a task elsewhere, in the project chosen in the menu.
     */
    fun openAdd(from: Screen) {
        capture.fromOutside = false
        if (nothingWritten()) {
            capture.isNote = from == Screen.Notes
            capture.preview = false
            val project = when (from) {
                Screen.Tasks -> tasksModel.uiState.value.filters.project
                Screen.Notes -> notesModel.uiState.value.projectFilter
                else -> null
            }
            capture.projectId = project?.takeIf { it != NO_PROJECT }?.let(::ProjectId)
        }
        tasksNoteFilter = null
        addBack = from
        screen = Screen.Capture
    }

    /**
     * A note's New task: Add for a task in the note's space and project, with the keyboard up; saved, the task is the
     * note's, a block of it where its cursor was ([at]), and Add goes back to the note.
     */
    fun openAddForNote(id: NoteId, at: Int) {
        scope.launch {
            val n = appModel.note(id) ?: return@launch
            captureModel.onAction(CaptureAction.SpacePicked(n.space))
            capture.isNote = false
            capture.preview = false
            capture.projectId = n.projectId
            capture.forNote = NoteTarget(id, at)
            capture.writeNow = true
            capture.fromOutside = false
            tasksNoteFilter = null
            addBack = Screen.Note
            screen = Screen.Capture
        }
    }

    /**
     * The launcher's New task shortcut or the widget: Add for a task, in no project, with the keyboard up. What is
     * already written there stays as it is; Back returns to where the app was.
     */
    fun openNewTask() {
        if (nothingWritten()) {
            capture.isNote = false
            capture.preview = false
            capture.projectId = null
        }
        capture.writeNow = true
        capture.fromOutside = true
        tasksNoteFilter = null
        if (screen != Screen.Capture) addBack = screen
        screen = Screen.Capture
    }

    /**
     * Add came from the New task shortcut or widget and has been saved or closed: the app goes back, to the home screen or
     * the app the user was in, and shows what it was showing before when they come back.
     */
    fun leaveAdd() {
        capture.fromOutside = false
        screen = addBack
        (context as? android.app.Activity)?.moveTaskToBack(true)
    }

    // ~/about, over the page it was opened from
    var about by rememberSaveable { mutableStateOf(false) }
    if (about) PallinoInfoSheet(folders.counts) { about = false }

    /**
     * A folder of the path opened: Home, Spaces, or an overview; in Tasks and Notes, a space and a project, which both
     * show from then on, as the side menu did ([SideMenuAction.Picked]).
     */
    fun go(target: PathTarget) {
        tasksNoteFilter = null
        when (target) {
            PathTarget.Home -> screen = Screen.Home
            PathTarget.Spaces -> screen = Screen.Spaces
            PathTarget.Profile -> screen = Screen.Profile
            PathTarget.About -> about = true
            // over the page it is opened from, which Back returns to
            PathTarget.Search -> openSearch()
            PathTarget.Pomodoro -> if (pomodoroModel != null) {
                navigation.pomodoroBack = screen
                screen = Screen.Pomodoro
            }
            is PathTarget.Overview -> {
                // Focus and Timeline are free, for now: opening them leaves the folders of Tasks and Notes as they are
                if (target.section.hasFolders) sideMenuModel.onAction(SideMenuAction.Picked(target.space, target.project))
                screen = screenOf(target.section)
            }
        }
    }

    fun openSpaceSettings(id: me.pallino.data.SpaceId, from: Screen) {
        openSpace = id
        navigation.spaceBack = from
        screen = Screen.Space
    }

    // the path pulled down, over any page
    var choosingFolder by rememberSaveable { mutableStateOf(false) }
    if (choosingFolder) GoToFolderSheet(
        folders, from = when (screen) { Screen.Tasks -> WorkspaceSection.Tasks; Screen.Notes -> WorkspaceSection.Notes; else -> null },
        onGo = { choosingFolder = false; go(it) }, onDismiss = { choosingFolder = false },
    )

    /** What a page of folders does with its path bar, Profile and the +. */
    fun workspace(from: Screen) = Workspace(
        folders = folders,
        onGo = ::go,
        onAdd = { openAdd(from) },
        onProfile = { screen = Screen.Profile },
    )

    // Dark status-bar icons only on the light screens (in the light theme): Search, the beige welcome, and every
    // header in low colour; the navigation bar sits on the page, so it follows the theme.
    val view = LocalView.current
    val dark = Appearance.dark
    // a note in Fireworks is on its space's pale tint up to the top; the pages of folders are on the page's colour
    val lightTop = Appearance.lowColour || !app.hasUser || screen == Screen.Search || screen in WORKSPACE_SCREENS ||
        (screen == Screen.Note && Appearance.colour == ColourMode.Extra)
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
    var launching by remember { mutableStateOf(true) }
    // the first tab of the bar: the app opened after it was closed starts there, and Back ends there. Before what the
    // app was opened for (below), which may open another page
    LaunchedEffect(open, app.isLoading, app.firstTab, app.hasUser) {
        if (app.isLoading) return@LaunchedEffect
        navigation.start(screenOf(app.firstTab))
        if (!app.hasUser) return@LaunchedEffect
        if (open != null) {
            when (open) {
                Open.App -> Unit
                Open.NewTask -> openNewTask()
                is Open.Task -> if (appModel.openTask(open.id)) openTaskFrom(Screen.Tasks, open.id)
                Open.Tasks -> {
                    tasksNoteFilter = null
                    screen = Screen.Tasks
                }
                Open.Review -> {
                    reviewNow = true
                    screen = Screen.Focus
                }
                Open.Pomodoro -> if (pomodoroModel != null) screen = Screen.Pomodoro
            }
        }
        // Subscribe only to the initial destination. Its StateFlow keeps this first result for the route,
        // including a genuinely empty list. Later navigation and refreshes never bring the mascot back.
        if (launching) {
            when (screen) {
                Screen.Tasks -> tasksModel.uiState.first { !it.isLoading }
                Screen.Notes -> notesModel.uiState.first { !it.isLoading }
                Screen.Focus -> focusModel.uiState.first { !it.isLoading }
                Screen.Timeline -> timelineModel.uiState.first { !it.isLoading }
                Screen.Capture -> captureModel.uiState.first { !it.isLoading }
                Screen.Pomodoro -> pomodoroModel?.uiState?.first { !it.isLoading }
                else -> Unit
            }
            launching = false
        }
        if (open != null) onOpened()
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
    val needsNotifications = app.needsNotifications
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

    // two spaces the sync found with one name: wherever the user is, they decide
    val spaceConflicts: SpaceConflictViewModel = viewModel(factory = SpaceConflictViewModel.factory(container))
    val spaceConflict by spaceConflicts.uiState.collectAsStateWithLifecycle()
    if (app.hasUser) spaceConflict.conflict?.let { SpaceConflictDialog(it, spaceConflict.moves, spaceConflicts::onAction) }

    // a note's earlier texts, from a server that keeps them
    val versionsFlow = remember(container) { container.noteVersions?.observeAvailable() ?: kotlinx.coroutines.flow.flowOf(false) }
    val versionsAvailable by versionsFlow.collectAsStateWithLifecycle(false)

    // the app opened with an invitation's link: wherever the user is, it asks whether to join
    val invite by container.openedInvite.collectAsStateWithLifecycle()
    if (app.hasUser && container.sharing != null) invite?.let { link ->
        JoinSpaceRoute(JoinSpaceViewModel.factory(container, link), "join-$link") { container.openedInvite.value = null }
    }

    // No name saved (first launch, or after Erase data): start over from the welcome screen.
    LaunchedEffect(app.isLoading, app.hasUser) {
        if (!app.isLoading && !app.hasUser) {
            screen = navigation.home
            tasksNoteFilter = null
            taskTrail.clear()
            capture.emptied()
            capture.isNote = false
        }
    }

    // Back ends on the first tab of the bar (navigation.home), from where it leaves the app
    BackHandler(enabled = app.hasUser && (screen != navigation.home || tasksNoteFilter != null)) {
        when (screen) {
            Screen.Note -> navigation.backFromNote()
            Screen.Search -> navigation.backFromSearch(navigation.home)
            Screen.Task -> taskBackStep()
            // with the tasks of one note shown: back to the note
            Screen.Tasks -> if (tasksNoteFilter != null) screen = Screen.Note.also { tasksNoteFilter = null } else screen = navigation.home
            // Add goes back to where its + was
            Screen.Capture -> if (capture.fromOutside) leaveAdd() else screen = addBack
            Screen.Space -> screen = navigation.spaceBack
            Screen.Account, Screen.Keys -> screen = Screen.Profile
            Screen.Spaces -> screen = Screen.Home
            Screen.Archive, Screen.Templates -> screen = Screen.Notes
            Screen.Pomodoro -> screen = navigation.pomodoroBack
            else -> screen = navigation.home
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

    // the formulas' fonts load in the background from the start: they are there when a note with formulas opens
    StartFormulaFonts()
    // the app's clock and day, for what the screens write or count from it
    val today by container.today.observeToday().collectAsStateWithLifecycle(LocalDate.now(container.clock))
    val pictureFiles = remember(container) { container.attachments?.let { PictureFiles(it::location, it::thumbnail) } }
    // where Focus's Pallino is, for the rockets of the tasks done
    val stage = remember { CelebrationStage() }
    // the tasks written in notes: drawn as they are, ticked or opened from there; one clipboard of them for the app
    val tasksById by appModel.tasksById.collectAsStateWithLifecycle()
    val taskClips = remember { TaskClips() }
    val noteTasks = remember(tasksById) {
        NoteTasks(tasksById, toggle = { appModel.toggleTask(TaskId(it)) }, open = { id -> openTaskFrom(screen, TaskId(id)) }, clips = taskClips)
    }
    CompositionLocalProvider(
        LocalNoteTasks provides noteTasks,
        LocalClock provides container.clock, LocalToday provides today, LocalMessages provides container.messages,
        LocalPictureFiles provides pictureFiles, LocalPageGestures provides gestures, LocalDiagrams provides container.diagrams,
        LocalCelebrationStage provides stage,
    ) {
    Box(Modifier.fillMaxSize().background(Ink.Surface)) {
        if (app.isLoading || (launching && app.hasUser)) {
            Box(Modifier.fillMaxSize().background(Brand.Beige), contentAlignment = Alignment.Center) {
                PallinoMascot(
                    Mood.Calm,
                    Modifier.size(144.dp).background(Mascot.Night, CircleShape).padding(10.dp)
                        .semantics { contentDescription = "Loading Pallino" },
                )
            }
        } else if (!app.hasUser) WelcomeRoute(WelcomeViewModel.factory(container, BuildConfig.CLOUD_URL), toaster) else PullForPath(
            // not on a note's page: pulling down there is going back up the text, or writing; nowhere when turned off in Profile
            on = app.pullForPath && !gestures.held && screen != Screen.Note, typingToo = screen == Screen.Capture,
            onPull = { choosingFolder = true },
        ) { ScreenSwitch(screen) { s ->
            when (s) {
                Screen.Capture -> CaptureRoute(
                    viewModel = captureModel,
                    state = capture,
                    toaster = toaster,
                    onClose = {
                        capture.forNote = null
                        if (capture.fromOutside) leaveAdd() else screen = addBack
                    },
                    onSaved = { message ->
                        // a note's task, saved: back to the note, which has it
                        if (capture.forNote != null) {
                            capture.forNote = null
                            screen = addBack
                        }
                        if (capture.fromOutside) {
                            // the app's own toast goes with it: the system's stays over the home screen
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                            leaveAdd()
                        }
                    },
                )
                Screen.Home -> HomeRoute(
                    homeModel, focusModel, workspace(Screen.Home), onNav = ::nav,
                    onReview = { reviewNow = true; screen = Screen.Focus },
                    onOpenTask = { openTaskFrom(Screen.Home, it) },
                    onOpenNote = { openNoteFrom(Screen.Home, it) },
                    onSeeAll = { section ->
                        when (section) {
                            HomeSection.Overdue, HomeSection.Today, HomeSection.Next -> go(PathTarget.Overview(WorkspaceSection.Tasks))
                            HomeSection.Recent, HomeSection.Unfinished -> {
                                notesModel.onAction(NotesAction.EveryNoteShown)
                                go(PathTarget.Overview(WorkspaceSection.Notes))
                            }
                            HomeSection.Focus -> go(PathTarget.Overview(WorkspaceSection.Focus))
                            HomeSection.Pallino, HomeSection.Shortcuts -> {}
                        }
                    },
                )
                Screen.Spaces -> {
                    val home by homeModel.uiState.collectAsStateWithLifecycle()
                    SpacesScreen(
                        workspace(Screen.Spaces), home.navigation, onNav = ::nav,
                        onMove = { from, to -> sideMenuModel.onAction(SideMenuAction.Moved(from, to)) },
                        onOpenSettings = { openSpaceSettings(it, Screen.Spaces) },
                        onNewSpace = {
                            if (folders.spaces.size >= MAX_SPACES) toaster.show(SPACES_FULL) else openSpaceSettings(NEW_SPACE, Screen.Spaces)
                        },
                    )
                }
                Screen.Search -> SearchRoute(
                    viewModel = search,
                    onNav = ::nav,
                    onOpenNote = { openNoteFrom(Screen.Search, it) },
                    onOpenTask = { openTaskFrom(Screen.Search, it) },
                )
                Screen.Tasks -> TasksRoute(
                    viewModel = tasksModel,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Tasks, it) },
                    noteFilter = tasksNoteFilter,
                    onClearNoteFilter = { tasksNoteFilter = null },
                    workspace = workspace(Screen.Tasks),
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
                    factory = ProfileViewModel.factory(container, BuildConfig.CLOUD_URL),
                    toaster = toaster,
                    // no link yet: the dialog asks for one
                    onJoinSpace = { container.openedInvite.value = "" },
                    onBack = { screen = navigation.home },
                    onOpenSpace = { openSpaceSettings(it, Screen.Profile) },
                    onOpenAccount = { screen = Screen.Account },
                    onOpenKeys = { screen = Screen.Keys },
                )
                Screen.Account -> AccountRoute(
                    factory = AccountViewModel.factory(container),
                    onBack = { screen = Screen.Profile },
                )
                Screen.Keys -> ApiKeysRoute(
                    factory = ApiKeysViewModel.factory(container),
                    onBack = { screen = Screen.Profile },
                )
                Screen.Space -> SpaceRoute(
                    factory = SpaceViewModel.factory(container, openSpace), spaceId = openSpace,
                    onBack = { screen = navigation.spaceBack },
                    onCreated = { openSpace = it },
                )
                Screen.Focus -> FocusRoute(
                    viewModel = focusModel,
                    startReview = reviewNow,
                    onReviewStarted = { reviewNow = false },
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Focus, it) },
                    workspace = workspace(Screen.Focus),
                )
                Screen.Pomodoro -> if (pomodoroModel != null) PomodoroRoute(pomodoroModel, onBack = { screen = navigation.pomodoroBack })
                Screen.Timeline -> TimelineRoute(
                    viewModel = timelineModel,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Timeline, it) },
                    workspace = workspace(Screen.Timeline),
                )
                Screen.Notes -> NotesRoute(
                    notesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Notes, it) },
                    onOpenArchive = { screen = Screen.Archive },
                    onOpenTemplates = { screen = Screen.Templates },
                    scroll = notesScroll,
                    workspace = workspace(Screen.Notes),
                )
                // the archived notes and lists: a note opened from here comes back here
                Screen.Archive -> NotesRoute(
                    archiveModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Archive, it) },
                    onBack = { screen = Screen.Notes },
                    scroll = archiveScroll,
                    workspace = workspace(Screen.Notes),
                )
                Screen.Templates -> NotesRoute(
                    templatesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Templates, it) },
                    onBack = { screen = Screen.Notes },
                    scroll = templatesScroll,
                    workspace = workspace(Screen.Notes),
                    onCreateTemplate = { space ->
                        scope.launch { openNoteFrom(Screen.Templates, appModel.newTemplate(space), edit = true) }
                    },
                )
                Screen.Note -> NoteRoute(
                    factory = NoteViewModel.factory(container, openNote),
                    noteId = openNote,
                    toaster = toaster,
                    history = if (versionsAvailable) NoteHistoryViewModel.factory(container, openNote) else null,
                    onBack = navigation::backFromNote,
                    onNewTask = ::openAddForNote,
                    onOpenTasksForNote = { id ->
                        tasksNoteFilter = id
                        screen = Screen.Tasks
                    },
                    onOpenNote = { id -> scope.launch { if (appModel.isTemplate(id)) openNoteFrom(Screen.Templates, id) else navigation.showNoteInstead(id) } },
                    initialEditing = noteStartEditing,
                    onUseTemplate = { id ->
                        scope.launch { appModel.useTemplate(id)?.let { created -> openNoteFrom(Screen.Notes, created, edit = true) } }
                    },
                )
            }
        } }

        // confetti and rockets for the tasks done, over every screen and under the toast with its Undo
        CelebrationLayer(container.celebrations, stage)

        // on Focus it goes above the bottom bar: at the top it would cover Pallino's face
        val low = screen == Screen.Focus
        AnimatedVisibility(
            visible = toaster.message != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(if (low) Alignment.BottomCenter else Alignment.TopCenter),
        ) {
            ToastBar(toaster.message.orEmpty(), toaster.action, low) { toaster.action?.second?.invoke() }
        }
    }
    }
}

/**
 * The screens, where a pull down at the top of any page opens the path while [on], to go to another folder with the thumb:
 * with a tick, once it has gone far enough ([onPull]). Not while typing, which a slip would interrupt, unless [typingToo]
 * (Add, whose draft waits).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PullForPath(on: Boolean, typingToo: Boolean, onPull: () -> Unit, content: @Composable () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val typing = WindowInsets.isImeVisible && !typingToo
    Box(
        Modifier.fillMaxSize().pullDown(enabled = on && !typing) {
            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        onPull()
        },
    ) { content() }
}

/**
 * Every screen, Search too, comes in the same way: a fade, and only that. Screens take the whole window, so their size
 * isn't animated: a page with nothing to show yet (Profile before its data) would shrink the one going away.
 */
@Composable
internal fun <S> ScreenSwitch(screen: S, content: @Composable (S) -> Unit) = AnimatedContent(
    targetState = screen,
    transitionSpec = { fadeIn() togetherWith fadeOut() using null },
    label = "screen",
) { content(it) }

@Composable
private fun ToastBar(message: String, action: Pair<String, () -> Unit>?, low: Boolean, onAction: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().then(
            // [low]: just above the bottom bar (80 dp)
            if (low) Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
            else Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 100.dp),
        ),
    ) {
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
