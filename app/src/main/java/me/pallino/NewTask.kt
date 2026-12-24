package me.pallino

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * A task written at once from the home screen: the launcher's New task shortcut (a long press on Pallino's icon) and
 * the widget ([NewTaskWidget]) open the sheet for a task, with the keyboard up. Other apps can send [ACTION] too.
 */
object NewTask {
    // the name from before the package was me.pallino, kept: automations and pinned shortcuts send it
    const val ACTION = "com.gabriele.pallino.NEW_TASK"
    private const val SHORTCUT = "new-task"

    /**
     * The sheet for a task, in the app as it is if it is open (as a notification does): a static shortcut couldn't, since
     * Android starts those clearing the app's task.
     */
    fun intent(context: Context): Intent = Intent(ACTION)
        .setClass(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Whether [intent] asks for a new task; not when Recents brings back the app it once opened. */
    fun isIn(intent: Intent?): Boolean =
        intent?.action == ACTION && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    /** The launcher's shortcut, set again on every start: the same one, so its label and icon follow the app's. */
    fun publishShortcut(context: Context) {
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT)
            .setShortLabel(context.getString(R.string.new_task))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_new_task))
            .setIntent(intent(context))
            .build()
        ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
    }

    /** A task is about to be written from the home screen: the launcher learns it, to offer the shortcut when it fits. */
    fun reportUsed(context: Context) = ShortcutManagerCompat.reportShortcutUsed(context, SHORTCUT)
}
