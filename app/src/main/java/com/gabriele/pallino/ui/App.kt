package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.notes.NoteRoute
import com.gabriele.pallino.ui.notes.NoteViewModel
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesRoute
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.ui.notes.rememberNotesScroll
import com.gabriele.pallino.ui.notes.StartFormulaFonts
import com.gabriele.pallino.ui.capture.CaptureRoute
import com.gabriele.pallino.ui.capture.CaptureViewModel
import com.gabriele.pallino.ui.focus.FocusRoute
import com.gabriele.pallino.ui.focus.FocusViewModel
import com.gabriele.pallino.BuildConfig
import com.gabriele.pallino.ui.account.AccountRoute
import com.gabriele.pallino.ui.keys.ApiKeysRoute
import com.gabriele.pallino.ui.keys.ApiKeysViewModel
import com.gabriele.pallino.ui.account.AccountViewModel
import com.gabriele.pallino.ui.profile.ProfileRoute
import com.gabriele.pallino.ui.profile.ProfileViewModel
import com.gabriele.pallino.ui.welcome.WelcomeRoute
import com.gabriele.pallino.ui.welcome.WelcomeViewModel
import com.gabriele.pallino.ui.spaces.SpaceConflictDialog
import com.gabriele.pallino.ui.sharing.JoinSpaceRoute
import com.gabriele.pallino.ui.notes.NoteHistoryViewModel
import com.gabriele.pallino.ui.sharing.JoinSpaceViewModel
import com.gabriele.pallino.ui.spaces.SpaceConflictViewModel
import com.gabriele.pallino.ui.spaces.SpaceRoute
import com.gabriele.pallino.ui.spaces.SpaceViewModel
import com.gabriele.pallino.ui.search.SearchRoute
import com.gabriele.pallino.ui.tasks.TaskRoute
import com.gabriele.pallino.ui.tasks.TaskViewModel
import com.gabriele.pallino.ui.tasks.TasksRoute
import com.gabriele.pallino.ui.tasks.TasksViewModel
import com.gabriele.pallino.ui.search.SearchViewModel
import com.gabriele.pallino.ui.common.LocalPageGestures
import com.gabriele.pallino.ui.common.PageGestures
import com.gabriele.pallino.ui.common.pullDown
import com.gabriele.pallino.ui.menu.MenuActions
import com.gabriele.pallino.ui.menu.MenuSection
import com.gabriele.pallino.ui.menu.SideMenuRoute
import com.gabriele.pallino.ui.menu.SideMenuViewModel
import com.gabriele.pallino.ui.spaces.NEW_SPACE
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.ui.theme.*
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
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
import java.time.LocalDate
import androidx.compose.runtime.mutableIntStateOf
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
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.time.LocalDateTime
import com.gabriele.pallino.ui.common.LocalMessages
import com.gabriele.pallino.ui.notes.PictureFiles
import com.gabriele.pallino.ui.notes.LocalPictureFiles

enum class Screen { Capture, Search, Focus, Tasks, Notes, Archive, Templates, Note, Task, Profile, Account, Space, Keys }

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
    val container = remember { (context.applicationContext as PallinoApp).container }
    val appModel: AppViewModel = viewModel(factory = AppViewModel.factory(container))
    val app by appModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // the theme, low colour and Material You chosen in Profile: set before the screens below read them, so none draws with the old
    if (!app.isLoading) {
        if (Appearance.theme != app.theme) Appearance.theme = app.theme
        if (Appearance.lowColour != app.lowColour) Appearance.lowColour = app.lowColour
        if (Appearance.materialYou != app.materialYou) Appearance.materialYou = app.materialYou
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
    var searchFocusRequest by remember { mutableIntStateOf(0) }
    val toaster = remember { Toaster() }
    val navigation = appModel.navigation
    var screen by navigation::screen
    var openNote by navigation::openNote
    var noteStartEditing by navigation::noteStartEditing
    var tasksNoteFilter by navigation::tasksNoteFilter
    var noteBack by navigation::noteBack
    var openTask by navigation::openTask
    var taskBack by navigation::taskBack
    val taskTrail = navigation.taskTrail
    var openSpace by navigation::openSpace
    var addBack by navigation::addBack
    // the Labs' side menu: the spaces and projects in a drawer, Add as the + over the lists, Tasks where Back ends
    val sideMenu = app.sideMenu
    val home = if (sideMenu) Screen.Tasks else Screen.Capture
    val sideMenuModel: SideMenuViewModel = viewModel(factory = SideMenuViewModel.factory(container))
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val gestures = remember { PageGestures() }

    fun taskBackStep() {
        if (taskTrail.isNotEmpty()) openTask = taskTrail.removeAt(taskTrail.lastIndex) else screen = taskBack
    }

    fun nav(tab: NavTab) {
        if (tab == NavTab.Search && screen == Screen.Search) { searchFocusRequest++; return }
        if (tab == NavTab.Add) appModel.goingToAdd()
        tasksNoteFilter = null
        when (tab) {
            NavTab.Add -> screen = Screen.Capture
            NavTab.Tasks -> screen = Screen.Tasks
            NavTab.Focus -> screen = Screen.Focus
            NavTab.Notes -> screen = Screen.Notes
            NavTab.Search -> navigation.openSearch()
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

    /**
     * With the side menu, the + over a list: Add as a page of its own, closed back to [from]. Empty, it takes what is
     * shown there: a note (a list, a bookmark) from Notes, a task elsewhere, in the project chosen in the menu.
     */
    fun openAdd(from: Screen) {
        val empty = capture.text.text.isBlank() && capture.title.text.isBlank() && capture.body.text.isBlank() &&
            capture.list.body().isBlank() && capture.bookmarkUrl.text.isBlank()
        if (empty && !capture.listening) {
            val notes = from == Screen.Notes
            val kind = if (notes) notesModel.uiState.value.filters.kind else NoteKind.Any
            capture.isNote = notes
            capture.isList = notes && kind == NoteKind.Lists
            capture.isBookmark = notes && kind == NoteKind.Bookmarks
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

    /** What Tasks, Notes and Focus do with the side menu on; null without it. */
    fun menuActions(from: Screen) = if (!sideMenu) null else MenuActions(
        onMenu = { scope.launch { drawer.open() } },
        onSearch = { nav(NavTab.Search) },
        onAdd = { openAdd(from) },
    )

    // Dark status-bar icons only on the light screens (in the light theme): Search, the beige welcome, and every
    // header in low colour; the navigation bar sits on the page, so it follows the theme.
    val view = LocalView.current
    val dark = Appearance.dark
    val lightTop = Appearance.lowColour || !app.hasUser || screen == Screen.Search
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
    LaunchedEffect(open, app.isLoading, app.hasUser) {
        if (open != null && !app.isLoading && app.hasUser) {
            when (open) {
                Open.App -> {
                    val hasDraft = capture.text.text.isNotBlank() || capture.title.text.isNotBlank() || capture.body.text.isNotBlank() || capture.list.body().isNotBlank()
                    val overview = screen in setOf(Screen.Capture, Screen.Tasks, Screen.Notes, Screen.Focus, Screen.Archive, Screen.Templates)
                    if (overview && !hasDraft && !capture.listening) {
                        // the space schedules pick the space; with the side menu the app stays where it is
                        if (appModel.openApp() && !sideMenu) screen = Screen.Capture
                    }
                }
                is Open.Task -> if (appModel.openTask(open.id)) openTaskFrom(home, open.id)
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
            screen = Screen.Capture
            tasksNoteFilter = null
            taskTrail.clear()
            capture.emptied()
            capture.isNote = false
        }
    }

    // with the side menu the app starts on Tasks, once: not again when the screen is built again with Add open
    LaunchedEffect(app.isLoading, sideMenu) {
        if (!app.isLoading && sideMenu && !navigation.startedOnHome) {
            navigation.startedOnHome = true
            if (screen == Screen.Capture) screen = Screen.Tasks
        }
    }
    // the drawer belongs to the overviews: leaving them (a notification, a page opened) closes it
    LaunchedEffect(screen) {
        if (sideMenu && drawer.isOpen && screen != Screen.Tasks && screen != Screen.Notes && screen != Screen.Focus) drawer.snapTo(DrawerValue.Closed)
    }

    BackHandler(enabled = app.hasUser && (screen != home || (screen == Screen.Tasks && tasksNoteFilter != null))) {
        when (screen) {
            Screen.Note -> screen = noteBack
            Screen.Search -> navigation.backFromSearch(home)
            Screen.Task -> taskBackStep()
            Screen.Tasks -> screen = if (tasksNoteFilter != null) Screen.Note.also { tasksNoteFilter = null } else home
            // only with the side menu: Add goes back to where its + was
            Screen.Capture -> screen = addBack
            Screen.Space, Screen.Account, Screen.Keys -> screen = Screen.Profile
            Screen.Archive, Screen.Templates -> screen = Screen.Notes
            else -> screen = home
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
    CompositionLocalProvider(
        LocalClock provides container.clock, LocalToday provides today, LocalMessages provides container.messages,
        LocalPictureFiles provides pictureFiles, LocalPageGestures provides gestures,
    ) {
    Box(Modifier.fillMaxSize().background(Ink.Surface)) {
        if (app.isLoading) Unit else if (!app.hasUser) WelcomeRoute(WelcomeViewModel.factory(container, BuildConfig.CLOUD_URL), toaster) else SideMenuHost(
            on = sideMenu, drawer = drawer,
            swipe = !gestures.held && (screen == Screen.Tasks || screen == Screen.Notes || screen == Screen.Focus),
            menu = {
                SideMenuRoute(
                    sideMenuModel,
                    section = if (screen == Screen.Notes) MenuSection.Notes else MenuSection.Tasks,
                    onClose = { scope.launch { drawer.close() } },
                    onOpenProfile = { screen = Screen.Profile },
                    onManageSpaces = { screen = Screen.Profile },
                    onNewSpace = {
                        openSpace = NEW_SPACE
                        screen = Screen.Space
                    },
                )
            },
        ) { PullToSearch(
            on = sideMenu && !gestures.held, typingToo = screen == Screen.Capture,
            onSearch = { if (screen != Screen.Search) { nav(NavTab.Search); true } else false },
        ) { ScreenSwitch(screen) { s ->
            when (s) {
                Screen.Capture -> CaptureRoute(
                    viewModel = captureModel,
                    state = capture,
                    toaster = toaster,
                    onNav = ::nav,
                    onOpenProfile = { screen = Screen.Profile },
                    onClose = if (sideMenu) { { screen = addBack } } else null,
                )
                Screen.Search -> SearchRoute(
                    viewModel = search,
                    onNav = ::nav,
                    focusRequest = searchFocusRequest,
                    onOpenNote = { openNoteFrom(Screen.Search, it) },
                    onOpenTask = { openTaskFrom(Screen.Search, it) },
                    sideMenu = sideMenu,
                )
                Screen.Tasks -> TasksRoute(
                    viewModel = tasksModel,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Tasks, it) },
                    noteFilter = tasksNoteFilter,
                    onClearNoteFilter = { tasksNoteFilter = null },
                    menu = menuActions(Screen.Tasks),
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
                    onBack = { screen = home },
                    onOpenSpace = {
                        openSpace = it
                        screen = Screen.Space
                    },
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
                    onBack = { screen = Screen.Profile },
                    onCreated = { openSpace = it },
                )
                Screen.Focus -> FocusRoute(
                    viewModel = focusModel,
                    startReview = reviewNow,
                    onReviewStarted = { reviewNow = false },
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Focus, it) },
                    menu = menuActions(Screen.Focus),
                )
                Screen.Notes -> NotesRoute(
                    notesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Notes, it) },
                    onOpenArchive = { screen = Screen.Archive },
                    onOpenTemplates = { screen = Screen.Templates },
                    scroll = notesScroll,
                    menu = menuActions(Screen.Notes),
                )
                // the archived notes and lists: a note opened from here comes back here
                Screen.Archive -> NotesRoute(
                    archiveModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Archive, it) },
                    onBack = { screen = Screen.Notes },
                    scroll = archiveScroll,
                )
                Screen.Templates -> NotesRoute(
                    templatesModel, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Templates, it) },
                    onBack = { screen = Screen.Notes },
                    scroll = templatesScroll,
                    onCreateTemplate = { space ->
                        scope.launch { openNoteFrom(Screen.Templates, appModel.newTemplate(space), edit = true) }
                    },
                )
                Screen.Note -> NoteRoute(
                    factory = NoteViewModel.factory(container, openNote),
                    noteId = openNote,
                    toaster = toaster,
                    history = if (versionsAvailable) NoteHistoryViewModel.factory(container, openNote) else null,
                    onBack = { screen = noteBack },
                    onOpenTasksForNote = { id ->
                        tasksNoteFilter = id
                        screen = Screen.Tasks
                    },
                    onOpenNote = { id -> scope.launch { openNoteFrom(if (appModel.isTemplate(id)) Screen.Templates else noteBack, id) } },
                    initialEditing = noteStartEditing,
                    onUseTemplate = { id ->
                        scope.launch { appModel.useTemplate(id)?.let { created -> openNoteFrom(Screen.Notes, created, edit = true) } }
                    },
                )
            }
        } } }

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
    // registered after the screens: Back closes the menu before anything else, also while it is still coming in
    BackHandler(enabled = sideMenu && (drawer.isOpen || drawer.targetValue == DrawerValue.Open)) { scope.launch { drawer.close() } }
}

/**
 * The Labs' side menu around the screens when [on]: [menu] slides in from the left, with ☰ or, where it can [swipe], a
 * swipe to the right anywhere on the page, and away with a swipe, a tap outside it or Back. Without it, the screens alone.
 */
@Composable
private fun SideMenuHost(on: Boolean, drawer: DrawerState, swipe: Boolean, menu: @Composable () -> Unit, content: @Composable () -> Unit) {
    if (!on) return content()
    ModalNavigationDrawer(
        // as on the web: at most 328 dp, and always some of the page beside it
        drawerContent = { BoxWithConstraints { Box(Modifier.width(minOf(328.dp, maxWidth - 56.dp))) { menu() } } },
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen || swipe,
        content = content,
    )
}

/**
 * The screens, where a pull down at the top of any page opens Search while [on]: with a tick, once it has gone far enough.
 * Not while typing, which a slip would interrupt, unless [typingToo] (Add, whose draft waits). [onSearch] says whether it
 * did.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PullToSearch(on: Boolean, typingToo: Boolean, onSearch: () -> Boolean, content: @Composable () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val typing = WindowInsets.isImeVisible && !typingToo
    Box(
        Modifier.fillMaxSize().pullDown(enabled = on && !typing) {
            if (onSearch()) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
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
