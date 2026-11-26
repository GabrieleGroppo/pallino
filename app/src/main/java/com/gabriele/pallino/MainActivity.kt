package com.gabriele.pallino

import com.gabriele.pallino.ui.theme.*
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.gabriele.pallino.data.AutoBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.ui.Open
import com.gabriele.pallino.ui.Pallino
import com.gabriele.pallino.data.logProblem
import com.gabriele.pallino.logic.sharing.InvitationLink

class MainActivity : ComponentActivity() {
    /** Where a notification, the New task shortcut or widget send the app; the app clears it once there. */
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
        // a new wallpaper recreates the activity too (Android 12 and later), so its colours are read here as well
        Appearance.wallpaper = WallpaperColours.of(this)
        if (savedInstanceState == null) pendingOpening = openIn(intent) ?: Open.App
        if (savedInstanceState == null) takeInvite(intent)
        // the launcher's New task shortcut, off the main thread: it is a call to the system
        if (savedInstanceState == null) lifecycleScope.launch(Dispatchers.IO) {
            runCatching { NewTask.publishShortcut(applicationContext) }.onFailure { logProblem("setting the New task shortcut", it) }
        }
        setContent {
            PallinoTheme {
                Pallino(open = toOpen.value, onOpened = { toOpen.value = null })
            }
        }
    }

    /**
     * An invitation the app was opened with, from its QR code (`pallino://invite#…`) or its link (`…/invite#…`): the
     * root of the UI asks whether to join.
     */
    private fun takeInvite(intent: Intent) {
        val link = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW && !it.fragment.isNullOrEmpty() }
            ?.takeIf { it.path == "/invite" || (it.scheme == InvitationLink.SCHEME && it.host == InvitationLink.HOST) } ?: return
        (application as PallinoApp).container.openedInvite.value = link.toString()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpening = openIn(intent) ?: Open.App
        takeInvite(intent)
    }

    override fun onRestart() {
        super.onRestart()
        if (pendingOpening == null) pendingOpening = Open.App
    }

    override fun onStart() {
        super.onStart()
        // while on screen, a change to the spaces on another phone shows here at once
        (application as PallinoApp).container.keepInSync?.listen()
    }

    override fun onStop() {
        (application as PallinoApp).container.keepInSync?.stopListening()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        pendingOpening?.let { toOpen.value = it; pendingOpening = null }
        val c = (application as PallinoApp).container
        lifecycleScope.launch {
            // back after midnight: "Today" is the new day; and the next reminder is set (after an update, say)
            c.today.refresh()
            ReminderAlarms.reschedule(this@MainActivity)
            // a name changed on another phone comes here, one changed here goes there (in the app scope: it may take a while)
            c.appScope.launch { c.syncProfile() }
            // spaces changed on another phone come here, and what changed here goes there
            c.keepInSync?.now()
            // the day's automatic backup, written off the main thread
            val hasOwnData = c.tasks.getTasks().isNotEmpty() || c.notes.getNotes().isNotEmpty()
            AutoBackup.due(this@MainActivity, c.settings.getSettings(), hasOwnData) { c.transfer.exportBackup() }?.let { p ->
                withContext(Dispatchers.IO) { runCatching { AutoBackup.write(applicationContext, p) }.onFailure { logProblem("writing the day's backup", it) } }
            }
        }
    }

    /** New task was used, by the shortcut or the widget: the launcher learns it (off the main thread: a call to the system). */
    private fun reportNewTask() = lifecycleScope.launch(Dispatchers.IO) {
        runCatching { NewTask.reportUsed(applicationContext) }.onFailure { logProblem("reporting the New task shortcut", it) }
    }

    private fun openIn(intent: Intent?): Open? = when {
        intent == null -> null
        NewTask.isIn(intent) -> Open.NewTask.also { reportNewTask() }
        Notifier.taskIn(intent) != null -> Open.Task(Notifier.taskIn(intent)!!)
        intent.getStringExtra(Notifier.EXTRA_OPEN) == Notifier.OPEN_TASKS -> Open.Tasks
        intent.getStringExtra(Notifier.EXTRA_OPEN) == Notifier.OPEN_REVIEW -> Open.Review
        intent.getStringExtra(Notifier.EXTRA_OPEN) == Notifier.OPEN_POMODORO -> Open.Pomodoro
        else -> null
    }
}
