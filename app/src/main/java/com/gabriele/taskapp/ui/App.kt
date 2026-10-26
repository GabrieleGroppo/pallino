package com.gabriele.taskapp.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Appearance
import com.gabriele.taskapp.data.SqlitePersistence
import com.gabriele.taskapp.data.Ink
import kotlinx.coroutines.delay

enum class Screen { Capture, Search, Focus, Tasks, Notes, Note, Task, Meeting, MeetingReview, Profile, Space }

/** Shows a short confirmation at the top of the screen, like the design's toast. */
class Toaster {
    var message by mutableStateOf<String?>(null)
        private set
    var key by mutableIntStateOf(0)
        private set

    fun show(msg: String) {
        message = msg
        key++
    }

    fun hide() {
        message = null
    }
}

@Composable
fun TaskApp() {
    val context = LocalContext.current
    val store = remember { AppStore(SqlitePersistence(context.applicationContext)) }
    val capture = remember { CaptureState() }
    val toaster = remember { Toaster() }
    var screen by remember { mutableStateOf(Screen.Capture) }
    var openNote by remember { mutableStateOf("") }
    var tasksNoteFilter by remember { mutableStateOf<String?>(null) }
    var noteBack by remember { mutableStateOf(Screen.Notes) }
    var openTask by remember { mutableIntStateOf(-1) }
    var taskBack by remember { mutableStateOf(Screen.Tasks) }
    // task pages opened from task pages (parent ↔ subtask), so Back walks the same way
    val taskTrail = remember { mutableStateListOf<Int>() }

    fun taskBackStep() {
        if (taskTrail.isNotEmpty()) openTask = taskTrail.removeAt(taskTrail.lastIndex) else screen = taskBack
    }

    var openMeeting by remember { mutableStateOf("") }
    var openSpace by remember { mutableIntStateOf(0) }

    fun nav(tab: NavTab) {
        tasksNoteFilter = null
        screen = when (tab) {
            NavTab.Add -> Screen.Capture
            NavTab.Tasks -> Screen.Tasks
            NavTab.Focus -> Screen.Focus
            NavTab.Notes -> Screen.Notes
        }
    }

    fun openNoteFrom(from: Screen, id: String) {
        openNote = id
        noteBack = from
        screen = Screen.Note
    }

    fun openTaskFrom(from: Screen, id: Int) {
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
            Screen.Task -> taskBackStep()
            Screen.Tasks -> screen = if (tasksNoteFilter != null) Screen.Note.also { tasksNoteFilter = null } else Screen.Capture
            Screen.MeetingReview -> screen = Screen.Focus
            Screen.Space -> screen = Screen.Profile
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

    LaunchedEffect(toaster.key) {
        if (toaster.message != null) {
            delay(2200)
            toaster.hide()
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.Surface)) {
        if (!store.hasUser) WelcomeScreen(store, toaster) else AnimatedContent(
            targetState = screen,
            transitionSpec = {
                when {
                    targetState == Screen.Search ->
                        slideInHorizontally { -it / 6 } + fadeIn() togetherWith fadeOut()
                    initialState == Screen.Search ->
                        fadeIn() togetherWith slideOutHorizontally { -it / 6 } + fadeOut()
                    else -> fadeIn() togetherWith fadeOut()
                }
            },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Capture -> CaptureScreen(
                    store = store,
                    state = capture,
                    toaster = toaster,
                    onOpenSearch = { screen = Screen.Search },
                    onNav = ::nav,
                    onStartMeeting = { screen = Screen.Meeting },
                    onOpenProfile = { screen = Screen.Profile },
                )
                Screen.Search -> SearchScreen(
                    store = store,
                    onClose = { screen = Screen.Capture },
                    onOpenNote = { openNoteFrom(Screen.Search, it.id) },
                    onOpenTask = { openTaskFrom(Screen.Search, it) },
                )
                Screen.Tasks -> TasksScreen(
                    store = store,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Tasks, it) },
                    noteFilter = tasksNoteFilter,
                    onClearNoteFilter = { tasksNoteFilter = null },
                )
                Screen.Task -> TaskScreen(
                    store = store,
                    taskId = openTask,
                    toaster = toaster,
                    onBack = ::taskBackStep,
                    onOpenNote = { openNoteFrom(Screen.Task, it) },
                    onOpenTask = { id ->
                        taskTrail.add(openTask)
                        openTask = id
                    },
                )
                Screen.Profile -> ProfileScreen(
                    store = store,
                    toaster = toaster,
                    onBack = { screen = Screen.Capture },
                    onOpenSpace = {
                        openSpace = it
                        screen = Screen.Space
                    },
                )
                Screen.Space -> SpaceScreen(store = store, index = openSpace, toaster = toaster, onBack = { screen = Screen.Profile })
                Screen.Focus -> FocusScreen(
                    store = store,
                    toaster = toaster,
                    onNav = ::nav,
                    onOpenTask = { openTaskFrom(Screen.Focus, it) },
                    onOpenMeeting = { id ->
                        openMeeting = id
                        screen = Screen.MeetingReview
                    },
                )
                Screen.Notes -> NotesScreen(store = store, onNav = ::nav, onOpenNote = { openNoteFrom(Screen.Notes, it.id) })
                Screen.Note -> NoteDetailScreen(
                    store = store,
                    noteId = openNote,
                    toaster = toaster,
                    onBack = { screen = noteBack },
                    onOpenTasksForNote = { id ->
                        tasksNoteFilter = id
                        screen = Screen.Tasks
                    },
                    onOpenNote = { id -> openNote = id },
                )
                Screen.MeetingReview -> MeetingReviewScreen(store = store, jobId = openMeeting, toaster = toaster, onDone = { screen = Screen.Focus })
                Screen.Meeting -> MeetingScreen(
                    store = store,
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
            ToastBar(toaster.message.orEmpty())
        }
    }
}

@Composable
private fun ToastBar(message: String) {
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
            Text(message, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}
