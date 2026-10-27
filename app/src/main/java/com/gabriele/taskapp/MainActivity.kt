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
import com.gabriele.taskapp.data.AutoBackup
import com.gabriele.taskapp.notify.Notifier
import com.gabriele.taskapp.notify.ReminderAlarms
import com.gabriele.taskapp.ui.Open
import com.gabriele.taskapp.ui.PallinoTheme
import com.gabriele.taskapp.ui.TaskApp

class MainActivity : ComponentActivity() {
    /** Where a notification sends the app (a task, Tasks, Focus's review); the app clears it once there. */
    private val toOpen = mutableStateOf<Open?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // the activity is recreated when the phone switches between light and dark, so reading it here is enough
        Appearance.systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (savedInstanceState == null) toOpen.value = openIn(intent)
        setContent {
            PallinoTheme {
                TaskApp(open = toOpen.value, onOpened = { toOpen.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openIn(intent)?.let { toOpen.value = it }
    }

    override fun onResume() {
        super.onResume()
        // back after midnight: "Today" is the new day; and the next reminder is set (after an update, say)
        val store = (application as PallinoApp).store
        store.keepDates()
        ReminderAlarms.reschedule(this)
        // the day's automatic backup, written off the main thread
        AutoBackup.due(this, store)?.let { p -> Thread { runCatching { AutoBackup.write(applicationContext, p) } }.start() }
    }

    private fun openIn(intent: Intent?): Open? = when {
        intent == null -> null
        intent.getIntExtra(Notifier.EXTRA_TASK, -1) >= 0 -> Open.Task(intent.getIntExtra(Notifier.EXTRA_TASK, -1))
        intent.getStringExtra(Notifier.EXTRA_OPEN) == Notifier.OPEN_TASKS -> Open.Tasks
        intent.getStringExtra(Notifier.EXTRA_OPEN) == Notifier.OPEN_REVIEW -> Open.Review
        else -> null
    }
}
