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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import kotlinx.coroutines.delay

enum class Screen { Capture, Search, Tasks }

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
    val store = remember { AppStore() }
    val capture = remember { CaptureState() }
    val toaster = remember { Toaster() }
    var screen by remember { mutableStateOf(Screen.Capture) }

    // Dark status-bar icons only on the light Search screen.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = screen == Screen.Search
        }
    }

    BackHandler(enabled = screen != Screen.Capture) { screen = Screen.Capture }

    LaunchedEffect(toaster.key) {
        if (toaster.message != null) {
            delay(2200)
            toaster.hide()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        AnimatedContent(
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
                    onOpenTasks = { screen = Screen.Tasks },
                )
                Screen.Search -> SearchScreen(store = store, onClose = { screen = Screen.Capture })
                Screen.Tasks -> TasksScreen(store = store, onAdd = { screen = Screen.Capture })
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
