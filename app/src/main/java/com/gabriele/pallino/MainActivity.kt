package com.gabriele.pallino

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.gabriele.pallino.data.Appearance
import com.gabriele.pallino.data.AutoBackup
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.ui.Open
import com.gabriele.pallino.ui.PallinoTheme
import com.gabriele.pallino.ui.Pallino

class MainActivity : ComponentActivity() {
    /** Where a notification sends the app (a task, Tasks, Focus's review); the app clears it once there. */
    private val toOpen = mutableStateOf<Open?>(null)
    private var pendingOpening: Open? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // the activity is recreated when the phone switches between light and dark, so reading it here is enough
        Appearance.systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (savedInstanceState == null) pendingOpening = openIn(intent) ?: Open.App
        setContent {
            PallinoTheme {
                Pallino(open = toOpen.value, onOpened = { toOpen.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpening = openIn(intent) ?: Open.App
    }

    override fun onRestart() {
        super.onRestart()
        if (pendingOpening == null) pendingOpening = Open.App
    }

    override fun onResume() {
        super.onResume()
        pendingOpening?.let { toOpen.value = it; pendingOpening = null }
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
