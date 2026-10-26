package com.gabriele.taskapp

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.gabriele.taskapp.data.Appearance
import com.gabriele.taskapp.notify.Notifier
import com.gabriele.taskapp.notify.ReminderAlarms
import com.gabriele.taskapp.ui.PallinoTheme
import com.gabriele.taskapp.ui.TaskApp

class MainActivity : ComponentActivity() {
    /** A task to open, from a reminder's notification; the app clears it once open. */
    private val taskToOpen = mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // the activity is recreated when the phone switches between light and dark, so reading it here is enough
        Appearance.systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (savedInstanceState == null) taskToOpen.value = taskIn(intent)
        setContent {
            PallinoTheme {
                TaskApp(openTask = taskToOpen.value, onTaskOpened = { taskToOpen.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        taskIn(intent)?.let { taskToOpen.value = it }
    }

    override fun onResume() {
        super.onResume()
        // back after midnight: "Today" is the new day; and the next reminder is set (after an update, say)
        (application as PallinoApp).store.keepDates()
        ReminderAlarms.reschedule(this)
    }

    private fun taskIn(intent: Intent?): Int? = intent?.getIntExtra(Notifier.EXTRA_TASK, -1)?.takeIf { it >= 0 }
}
