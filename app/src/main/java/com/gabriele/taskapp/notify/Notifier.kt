package com.gabriele.taskapp.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gabriele.taskapp.MainActivity
import com.gabriele.taskapp.R
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.data.Task
import com.gabriele.taskapp.data.whenLabel
import java.time.LocalDateTime
import java.time.ZoneId

/** Builds and shows the notifications: one per task, with Done, In 1 h and Tomorrow. */
object Notifier {
    private const val CHANNEL_REMINDERS = "reminders"
    private const val TAG_TASK = "task"

    /** The intent extra that opens a task's page from its notification. */
    const val EXTRA_TASK = "com.gabriele.taskapp.TASK"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "A task's reminders, at the time you chose"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Notifications are allowed: the permission (Android 13+) and the app's switch in the system settings. */
    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission") // checked by canNotify
    fun showReminder(context: Context, t: Task, at: LocalDateTime) {
        if (!canNotify(context)) return
        val space = Spaces.getOrNull(t.space)
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(t.title)
            .setContentText(listOfNotNull(whenLabel(t), space?.name).joinToString(" · "))
            .apply { space?.let { setColor(it.main.toArgb()) } }
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openTask(context, t.id))
            .addAction(0, "Done", action(context, ReminderActionReceiver.DONE, t.id))
            .addAction(0, "In 1 h", action(context, ReminderActionReceiver.LATER, t.id))
            .addAction(0, "Tomorrow", action(context, ReminderActionReceiver.TOMORROW, t.id))
            .build()
        NotificationManagerCompat.from(context).notify(TAG_TASK, t.id, n)
    }

    fun cancel(context: Context, taskId: Int) = NotificationManagerCompat.from(context).cancel(TAG_TASK, taskId)

    private fun openTask(context: Context, id: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_TASK, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(context: Context, what: String, id: Int): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).setAction(what).putExtra(EXTRA_TASK, id)
        // one per task and action, so they don't replace each other
        val code = id * 4 + ReminderActionReceiver.ACTIONS.indexOf(what)
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
