package me.pallino.notify

import me.pallino.ui.theme.*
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
import me.pallino.MainActivity
import me.pallino.R
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.notificationKey
import me.pallino.data.Space
import me.pallino.logic.whenLabel
import java.time.LocalDate
import me.pallino.logic.Summary
import me.pallino.logic.focus.PomodoroPhase
import me.pallino.logic.focus.clockLabel
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Builds and shows the notifications: one per task, with Done, In 1 h and Tomorrow. */
object Notifier {
    private const val CHANNEL_REMINDERS = "reminders"
    private const val CHANNEL_SUMMARY = "summary"
    private const val CHANNEL_POMODORO = "pomodoro"
    private const val TAG_TASK = "task"
    private const val TAG_SUMMARY = "summary"
    private const val TAG_POMODORO = "pomodoro"

    /**
     * The intent extra that opens a task's page from its notification. Its name, and [EXTRA_OPEN]'s, are from before
     * the package was me.pallino: kept for the notifications already shown.
     */
    const val EXTRA_TASK = "com.gabriele.pallino.TASK"

    /** The intent extra that opens a page from a summary: Tasks in the morning, Focus's review in the evening. */
    const val EXTRA_OPEN = "com.gabriele.pallino.OPEN"
    const val OPEN_TASKS = "tasks"
    const val OPEN_REVIEW = "review"
    const val OPEN_POMODORO = "pomodoro"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "A task's reminders, at the time you chose"
        }
        val summary = NotificationChannel(CHANNEL_SUMMARY, "Summaries", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "The morning and the evening summary of your tasks"
        }
        val pomodoro = NotificationChannel(CHANNEL_POMODORO, "Pomodoro", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a pomodoro's focus or break ends"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, summary, pomodoro))
    }

    /** Notifications are allowed: the permission (Android 13+) and the app's switch in the system settings. */
    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission") // checked by canNotify
    fun showReminder(context: Context, t: Task, space: Space?, at: LocalDateTime) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(t.title)
            .setContentText(listOfNotNull(whenLabel(t, LocalDate.now()), space?.name).joinToString(" · "))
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
        NotificationManagerCompat.from(context).notify(TAG_TASK, t.id.notificationKey, n)
    }

    /** A summary, morning or [evening]: it comes also on a day with nothing planned (it says so). */
    @SuppressLint("MissingPermission") // checked by canNotify
    fun showSummary(context: Context, s: Summary, evening: Boolean) {
        if (!canNotify(context)) return
        // the morning one opens Tasks, the evening one Focus's review, swiping through what's left
        val open = PendingIntent.getActivity(
            context, if (evening) -2 else -1,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, if (evening) OPEN_REVIEW else OPEN_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(s.title)
            .setContentText(s.text)
            .setStyle(NotificationCompat.InboxStyle().also { style -> s.lines.forEach { style.addLine(it) } })
            .setColor(Brand.Beige.toArgb())
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        // one each, so the evening one doesn't replace the morning one
        NotificationManagerCompat.from(context).notify(TAG_SUMMARY, if (evening) 1 else 0, n)
    }

    /**
     * A pomodoro's [phase] has ended: after the focus, the break until [breakEndsAt] (counted down, gone when it ends);
     * after the break, back to focus. Each rings once, however many alarms go off for it.
     */
    @SuppressLint("MissingPermission") // checked by canNotify
    fun showPomodoroEnd(context: Context, phase: PomodoroPhase, breakEndsAt: Instant) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, -3,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, OPEN_POMODORO)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_POMODORO)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Brand.Beige.toArgb())
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(open)
        val manager = NotificationManagerCompat.from(context)
        when (phase) {
            PomodoroPhase.Focus -> {
                val left = Duration.between(Instant.now(), breakEndsAt)
                val until = clockLabel(breakEndsAt, ZoneId.systemDefault())
                builder.setContentTitle("Time for a break")
                    .setContentText("Focus done. Break until $until")
                    .setWhen(breakEndsAt.toEpochMilli())
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
                    .apply { if (!left.isNegative) setTimeoutAfter(left.toMillis()) }
                manager.notify(TAG_POMODORO, POMODORO_FOCUS_DONE, builder.build())
            }
            PomodoroPhase.Break -> {
                manager.cancel(TAG_POMODORO, POMODORO_FOCUS_DONE)
                builder.setContentTitle("Break over").setContentText("Back to focus: start the next pomodoro")
                manager.notify(TAG_POMODORO, POMODORO_BREAK_DONE, builder.build())
            }
        }
    }

    /** What was said about the pomodoro before the user changed it. */
    fun cancelPomodoro(context: Context) {
        NotificationManagerCompat.from(context).cancel(TAG_POMODORO, POMODORO_FOCUS_DONE)
        NotificationManagerCompat.from(context).cancel(TAG_POMODORO, POMODORO_BREAK_DONE)
    }

    private const val POMODORO_FOCUS_DONE = 0
    private const val POMODORO_BREAK_DONE = 1

    fun cancel(context: Context, taskId: TaskId) = NotificationManagerCompat.from(context).cancel(TAG_TASK, taskId.notificationKey)

    /** The task an intent from a notification is about; null for none, or one from before task ids were text. */
    fun taskIn(intent: Intent?): TaskId? = intent?.getStringExtra(EXTRA_TASK)?.let(::TaskId)

    private fun openTask(context: Context, id: TaskId): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_TASK, id.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, id.notificationKey, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(context: Context, what: String, id: TaskId): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).setAction(what).putExtra(EXTRA_TASK, id.value)
        // one per task and action, so they don't replace each other
        val code = (id.notificationKey and 0x03FFFFFF) * 4 + ReminderActionReceiver.ACTIONS.indexOf(what)
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
