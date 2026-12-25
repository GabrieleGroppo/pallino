package me.pallino.ui

import me.pallino.ui.pool.OpenedTask
import me.pallino.ui.pool.PoolAction
import me.pallino.ui.pool.PoolNotesViewModel
import me.pallino.ui.pool.PoolRoute
import me.pallino.ui.pool.PoolViewModel
import me.pallino.ui.pool.rememberPoolPages
import me.pallino.ui.notes.NoteRoute
import me.pallino.ui.notes.LocalNoteTasks
import me.pallino.ui.notes.NoteTasks
import me.pallino.ui.notes.NoteViewModel
import me.pallino.ui.focus.FocusRoute
import me.pallino.ui.focus.FocusViewModel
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
import me.pallino.ui.welcome.QuickTour
import me.pallino.ui.spaces.SpaceConflictDialog
import me.pallino.ui.sharing.JoinSpaceRoute
import me.pallino.ui.notes.NoteHistoryViewModel
import me.pallino.ui.sharing.JoinSpaceViewModel
import me.pallino.ui.spaces.SpaceConflictViewModel
import me.pallino.ui.spaces.SpaceRoute
import me.pallino.ui.spaces.SpaceViewModel
import me.pallino.ui.tasks.TaskRoute
import me.pallino.ui.tasks.TaskViewModel
import me.pallino.ui.about.PallinoInfoSheet
import me.pallino.ui.spaces.NEW_SPACE
import me.pallino.ui.spaces.SPACES_FULL
import me.pallino.ui.pool.UserPlace
import me.pallino.ui.spaces.SpacesAction
import me.pallino.ui.spaces.SpacesScreen
import me.pallino.ui.spaces.SpacesViewModel
import me.pallino.data.spaces.MAX_SPACES
import me.pallino.ui.theme.*
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.layout.imePadding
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
import me.pallino.data.TaskId
import me.pallino.notify.Notifier
import me.pallino.notify.ReminderAlarms
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import me.pallino.ui.common.LocalMessages
import me.pallino.ui.common.CelebrationLayer
import me.pallino.ui.common.CelebrationStage
import me.pallino.ui.common.LocalCelebrationStage
import me.pallino.ui.common.Mascot
import me.pallino.ui.common.PallinoMascot
import me.pallino.logic.focus.Mood
import me.pallino.ui.notes.PictureFiles
import me.pallino.ui.notes.LocalPictureFiles

/** The pages: the pool holds the tasks, the days at their left and the notes at their right. */
enum class Screen { Pool, Spaces, Focus, Note, Task, Profile, Account, Space, Keys }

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
 * or the line, ready for a task, from the launcher's New task shortcut or widget.
 */
sealed interface Open {
    data object App : Open
    data class Task(val id: TaskId) : Open
    data object Tasks : Open
    data object Review : Open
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
    // the theme, light or dark, and the note font chosen in Profile: set before the screens below read them, so none draws with the old
    if (!app.isLoading) {
        if (Appearance.theme != app.theme) Appearance.theme = app.theme
        if (Appearance.appTheme != app.appTheme) Appearance.appTheme = app.appTheme
        if (Appearance.noteFont != app.noteFont) Appearance.noteFont = app.noteFont
    }
    val focusModel: FocusViewModel = viewModel(factory = FocusViewModel.factory(container))
    val timelineModel: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(container))
    val toaster = remember { Toaster() }
    val navigation = appModel.navigation
    var screen by navigation::screen
    var openNote by navigation::openNote
    var noteStartEditing by navigation::noteStartEditing
    var openTask by navigation::openTask
    val taskTrail = navigation.taskTrail
    var openSpace by navigation::openSpace
    val spacesModel: SpacesViewModel = viewModel(factory = SpacesViewModel.factory(container))
    val spaces by spacesModel.uiState.collectAsStateWithLifecycle()
    val poolModel: PoolViewModel = viewModel(factory = PoolViewModel.factory(container))
    val poolNotesModel: PoolNotesViewModel = viewModel(factory = PoolNotesViewModel.factory(container))
    val poolPages = rememberPoolPages()
    // the pool opened to add a task, on the sheet for it
    var addOnPool by rememberSaveable { mutableStateOf(false) }
    // Only a visit to Welcome offers the tour. The saved profile already distinguishes a fresh start
    // from a reopen or upgrade. A replay returns to Profile without changing the pool's page or draft.
    var tour by rememberSaveable { mutableStateOf(false) }

    fun taskBackStep() = navigation.backFromTask()

    fun openTaskFrom(from: Screen, id: TaskId) = navigation.showTask(from, id)

    // About, over the page it was opened from
    var about by rememberSaveable { mutableStateOf(false) }
    if (about) PallinoInfoSheet(spaces.counts) { about = false }

    fun go(place: UserPlace) = when (place) {
        UserPlace.Spaces -> screen = Screen.Spaces
        UserPlace.Profile -> screen = Screen.Profile
        UserPlace.Connections -> screen = Screen.Keys
        UserPlace.About -> about = true
    }

    fun openSpaceSettings(id: me.pallino.data.SpaceId) {
        openSpace = id
        screen = Screen.Space
    }

    // every page is on the theme's grey up to the top: the icons of the system's bars are dark in the light theme
    val view = LocalView.current
    val dark = Appearance.dark
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val bars = WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
        }
    }

    // a reminder's notification was tapped: its task's page, with Back going to the pool
    // (named apart from openTask above: the same name hid it, and a tapped reminder never opened its task)
    var reviewNow by remember { mutableStateOf(false) }
    var launching by remember { mutableStateOf(true) }
    // the pool: the app opened after it was closed starts there, and Back ends there. Before what the app was opened for
    // (below), which may open another page
    LaunchedEffect(open, app.isLoading, app.hasUser) {
        if (app.isLoading) return@LaunchedEffect
        if (!app.hasUser) return@LaunchedEffect
        if (open != null) {
            if (open != Open.App) tour = false
            when (open) {
                Open.App -> Unit
                Open.NewTask -> {
                    addOnPool = true
                    poolPages.toTasks()
                    screen = Screen.Pool
                }
                is Open.Task -> if (appModel.openTask(open.id)) openTaskFrom(Screen.Pool, open.id)
                Open.Tasks -> {
                    poolPages.toTasks()
                    screen = Screen.Pool
                }
                Open.Review -> {
                    reviewNow = true
                    screen = Screen.Focus
                }
            }
        }
        // Subscribe only to the initial destination. Its StateFlow keeps this first result for the route,
        // including a genuinely empty list. Later navigation and refreshes never bring the mascot back.
        if (launching) {
            when (screen) {
                Screen.Pool -> poolModel.uiState.first { !it.isLoading }
                Screen.Focus -> focusModel.uiState.first { !it.isLoading }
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
    LaunchedEffect(needsNotifications, tour) {
        if (!needsNotifications || tour) return@LaunchedEffect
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
            tour = invite == null
            screen = Screen.Pool
            taskTrail.clear()
        }
    }

    // Back ends on the pool, from where it leaves the app
    BackHandler(enabled = app.hasUser && screen != Screen.Pool) {
        when (screen) {
            Screen.Note -> navigation.backFromNote()
            Screen.Task -> taskBackStep()
            Screen.Space -> screen = Screen.Spaces
            Screen.Account -> screen = Screen.Profile
            else -> screen = Screen.Pool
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

    // the app's clock and day, for what the screens write or count from it
    val today by container.today.observeToday().collectAsStateWithLifecycle(LocalDate.now(container.clock))
    val pictureFiles = remember(container) { container.attachments?.let { PictureFiles(it::location, it::thumbnail) } }
    // where Focus's Pallino is, for the rockets of the tasks done
    val stage = remember { CelebrationStage() }
    // the tasks written in notes: drawn as they are, ticked or opened from there
    val tasksById by appModel.tasksById.collectAsStateWithLifecycle()
    val noteTasks = remember(tasksById, spaces.spaces) {
        NoteTasks(
            tasksById, toggle = { appModel.toggleTask(TaskId(it)) }, open = { id -> poolModel.onAction(PoolAction.Opened(TaskId(id))) },
            spaces = spaces.spaces.associate { it.space.id to it.space },
        )
    }
    CompositionLocalProvider(
        LocalNoteTasks provides noteTasks,
        LocalClock provides container.clock, LocalToday provides today, LocalMessages provides container.messages,
        LocalPictureFiles provides pictureFiles,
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
        } else if (!app.hasUser) {
            WelcomeRoute(WelcomeViewModel.factory(container, BuildConfig.CLOUD_URL), toaster)
        } else if (tour) {
            QuickTour { tour = false }
        } else ScreenSwitch(screen) { s ->
            when (s) {
                Screen.Pool -> PoolRoute(
                    poolModel, poolNotesModel, toaster, addNow = addOnPool, onWriting = { addOnPool = false },
                    onOpenTask = { openTaskFrom(Screen.Pool, it) }, onOpenNote = { navigation.showNote(it) }, onGo = ::go, onFocus = { screen = Screen.Focus },
                    onWriteNote = { navigation.showNote(it, edit = true) }, pages = poolPages,
                ) { beside ->
                    TimelineRoute(timelineModel, onOpenTask = { openTaskFrom(Screen.Pool, it) }, beside = beside)
                }
                Screen.Spaces -> SpacesScreen(
                    spaces.spaces,
                    onBack = { screen = Screen.Pool },
                    onMove = { from, to -> spacesModel.onAction(SpacesAction.Moved(from, to)) },
                    onOpenSettings = { openSpaceSettings(it) },
                    onNewSpace = {
                        if (spaces.spaces.size >= MAX_SPACES) toaster.show(SPACES_FULL) else openSpaceSettings(NEW_SPACE)
                    },
                )
                Screen.Task -> TaskRoute(
                    factory = TaskViewModel.factory(container, openTask),
                    taskId = openTask,
                    onBack = ::taskBackStep,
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
                    onBack = { screen = Screen.Pool },
                    onOpenAccount = { screen = Screen.Account },
                    onTour = { tour = true },
                )
                Screen.Account -> AccountRoute(
                    factory = AccountViewModel.factory(container),
                    onBack = { screen = Screen.Profile },
                )
                Screen.Keys -> ApiKeysRoute(
                    factory = ApiKeysViewModel.factory(container),
                    onBack = { screen = Screen.Pool },
                )
                Screen.Space -> SpaceRoute(
                    factory = SpaceViewModel.factory(container, openSpace), spaceId = openSpace,
                    onBack = { screen = Screen.Spaces },
                    onCreated = { openSpace = it },
                )
                Screen.Focus -> FocusRoute(
                    viewModel = focusModel,
                    startReview = reviewNow,
                    onReviewStarted = { reviewNow = false },
                    onOpenTask = { openTaskFrom(Screen.Focus, it) },
                    onExit = { screen = Screen.Pool },
                )
                Screen.Note -> NoteRoute(
                    factory = NoteViewModel.factory(container, openNote, isNew = noteStartEditing),
                    noteId = openNote,
                    toaster = toaster,
                    history = if (versionsAvailable) NoteHistoryViewModel.factory(container, openNote) else null,
                    onBack = navigation::backFromNote,
                    initialEditing = noteStartEditing,
                    openedTask = { takeOff ->
                        val pool by poolModel.uiState.collectAsStateWithLifecycle()
                        OpenedTask(pool, poolModel.draft.edit, poolModel::onAction, onDetails = { openTaskFrom(Screen.Note, it) }, takeOff)
                    },
                )
            }
        }

        // confetti and rockets for the tasks done, over every screen and under the toast with its Undo
        CelebrationLayer(container.celebrations, stage)

        // on Focus it goes at the bottom: at the top it would cover Pallino's face; on the pool, by the
        // line it is about, unless the next task is being written there or on its sheet
        val low = screen == Screen.Focus || (screen == Screen.Pool && poolModel.draft.line.text.isBlank() && !poolModel.draft.adding)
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
 * Every screen comes in the same way: a fade, and only that. Screens take the whole window, so their size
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
            // [low]: just above the line at the bottom
            if (low) Modifier.navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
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
