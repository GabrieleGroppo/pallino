package me.pallino.notify

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import me.pallino.PallinoApp
import me.pallino.AppContainer
import me.pallino.logic.Alarm
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.pallino.logic.AlarmKind
import me.pallino.logic.alarms
import me.pallino.logic.eveningSummary
import me.pallino.logic.morningSummary
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Sets the system alarm for reminders. Only the next one is set: when it goes off, every reminder due since the last
 * check is shown, and the one after is set. Whatever changes (a task, a setting, the phone restarting, the clock or
 * the time zone) sets it again from the tasks, so nothing has to be kept in step one alarm at a time.
 */
object ReminderAlarms {
    private const val PREFS = "reminders"
    private const val CHECKED = "checkedUntil"
    private const val ASKED = "askedPermission"
    private const val ASKED_EXACT = "askedExact"

    /** Without exact alarms, Android shows a reminder at most this late while the phone is in use. */
    private const val WINDOW_MS = 10 * 60 * 1000L

    /** Reminders missed while the phone was off still show when it comes back, if they're this recent. */
    private val KEPT_WHEN_MISSED: Duration = Duration.ofHours(24)

    private fun container(context: Context): AppContainer = (context.applicationContext as PallinoApp).container

    /** Every alarm still to come from the tasks and the preferences as they are now. */
    private suspend fun alarmsNow(c: AppContainer): List<Alarm> {
        val s = c.settings.getSettings()
        return alarms(c.tasks.getTasks(), c.today.observeToday().first(), s.reminderLead, s.summaryAt, s.eveningAt)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun LocalDateTime.millis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Up to when reminders have been shown; the first time, now (nothing from the past goes off). */
    private fun checkedUntil(context: Context, now: LocalDateTime): LocalDateTime {
        val ms = prefs(context).getLong(CHECKED, -1)
        if (ms < 0) {
            prefs(context).edit { putLong(CHECKED, now.millis()) }
            return now
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    }

    /** Whether the app has asked for the notification permission already (it asks once, then Profile offers it). */
    fun askedForPermission(context: Context): Boolean = prefs(context).getBoolean(ASKED, false)

    fun markAsked(context: Context) = prefs(context).edit { putBoolean(ASKED, true) }

    /** Whether the app has offered exact alarms already (once; then Profile offers it). */
    fun askedForExact(context: Context): Boolean = prefs(context).getBoolean(ASKED_EXACT, false)

    fun markAskedExact(context: Context) = prefs(context).edit { putBoolean(ASKED_EXACT, true) }

    /** Exact alarms are allowed: without them (Android 12+, until the user allows it) reminders can come late. */
    fun exact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** [which] 0: the exact (or windowed) alarm; 1: the one that also goes off while the phone sleeps. */
    private fun pending(context: Context, which: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            context, which, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Sets the alarm for the next reminder still to show, or clears it when there is none. */
    suspend fun reschedule(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val after = checkedUntil(context, now)
        val next = alarmsNow(container(context)).firstOrNull { it.at.isAfter(after) }
        val am = context.getSystemService(AlarmManager::class.java)
        if (next == null) {
            am.cancel(pending(context, 0))
            am.cancel(pending(context, 1))
            return
        }
        // one that should have gone off already (a late or missed alarm) goes off now
        val at = maxOf(next.at, now).millis()
        if (exact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, 0))
            am.cancel(pending(context, 1))
        } else {
            // Not exact, two alarms: a 10-minute window (on time, give or take, while the phone is in use), and one
            // that also goes off while it sleeps but that Android may hold back longer. Whichever comes first shows
            // the reminder; the other finds nothing new.
            am.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending(context, 0))
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, 1))
        }
    }

    /** Shows the reminders due since the last check (not older than a day), then sets the next alarm. */
    suspend fun fireDue(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val c = container(context)
        c.today.refresh(now.toLocalDate())
        val tasks = c.tasks.getTasks()
        val spaces = c.spaces.getSpaces()
        val today = c.today.observeToday().first()
        val after = checkedUntil(context, now)
        val oldest = now.minus(KEPT_WHEN_MISSED)
        alarmsNow(c)
            .filter { it.at.isAfter(after) && !it.at.isAfter(now) && !it.at.isBefore(oldest) }
            .groupBy { it.kind to it.taskId }
            .forEach { (key, due) ->
                when (key.first) {
                    AlarmKind.Morning -> Notifier.showSummary(context, morningSummary(tasks, today), evening = false)
                    AlarmKind.Evening -> Notifier.showSummary(context, eveningSummary(tasks, today), evening = true)
                    AlarmKind.Reminder -> tasks.firstOrNull { it.id == key.second }?.let { t ->
                        Notifier.showReminder(context, t, spaces.firstOrNull { it.id == t.space }, due.last().at)
                    }
                }
            }
        prefs(context).edit { putLong(CHECKED, now.millis()) }
        c.tasks.dropPastReminders(now)
        reschedule(context, now)
    }

    /** Runs [block] in the app's scope, keeping [receiver] alive until it ends (receivers must not block). */
    internal fun inBackground(receiver: BroadcastReceiver, context: Context, block: suspend () -> Unit) {
        // null when called directly, as tests do
        val result: BroadcastReceiver.PendingResult? = receiver.goAsync()
        container(context).appScope.launch {
            try { block() } finally { result?.finish() }
        }
    }
}

/** The system alarm going off: show what is due. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ReminderAlarms.inBackground(this, context) { ReminderAlarms.fireDue(context) }
}

/**
 * The phone restarted, the app was updated, the clock or time zone changed, or exact alarms were allowed: system
 * alarms may be gone or wrong, so show what was missed and set the next one again, for reminders and the pomodoro.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // it is exported for the system's broadcasts: anything else is ignored
        if (intent.action in ACTIONS) ReminderAlarms.inBackground(this, context) {
            ReminderAlarms.fireDue(context)
            // the pomodoro's alarm too: an end missed while the phone was off is said, the next one set again
            PomodoroAlarms.fireDue(context)
        }
    }

    private companion object {
        // the exact-alarm broadcast exists from Android 12; before, it never comes, which is fine
        @SuppressLint("InlinedApi")
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}

/** Done, In 1 h and Tomorrow on a reminder. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // a notification from before task ids were text has a number: there is nothing to do with it
        val id = Notifier.taskIn(intent) ?: return
        val action = intent.action
        ReminderAlarms.inBackground(this, context) {
            val tasks = (context.applicationContext as PallinoApp).container.let { c -> c.today.refresh(); c.tasks }
            when (action) {
                DONE -> tasks.complete(id)
                LATER -> tasks.remindAgain(id, LocalDateTime.now().plusHours(1).withSecond(0).withNano(0))
                TOMORROW -> tasks.moveToTomorrow(id)
            }
            Notifier.cancel(context, id)
        }
    }

    companion object {
        // the names from before the package was me.pallino, kept for the notifications already shown
        const val DONE = "com.gabriele.pallino.DONE"
        const val LATER = "com.gabriele.pallino.LATER"
        const val TOMORROW = "com.gabriele.pallino.TOMORROW"
        val ACTIONS = listOf(DONE, LATER, TOMORROW)
    }
}
