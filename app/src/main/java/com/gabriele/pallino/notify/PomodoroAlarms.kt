package com.gabriele.pallino.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.logic.focus.lastEnd
import com.gabriele.pallino.logic.focus.nextEnd
import java.time.Duration
import java.time.Instant

/**
 * The system alarm for the pomodoro: it goes off when its focus ends and when its break ends, and the notification
 * says so, with the app closed too. Like the reminders' alarm, it is exact when Android allows it, else within
 * minutes ([ReminderAlarms.exact]).
 */
object PomodoroAlarms {
    private const val PREFS = "pomodoro"
    private const val ANNOUNCED = "announcedUntil"

    /** Without exact alarms, Android rings at most this late while the phone is in use. */
    private const val WINDOW_MS = 10 * 60 * 1000L

    /** An end missed while the phone was off is still announced when it comes back, if it is this recent. */
    private val KEPT_WHEN_MISSED: Duration = Duration.ofMinutes(30)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** [which] 0: the exact (or windowed) alarm; 1: the one that also goes off while the phone sleeps. */
    private fun pending(context: Context, which: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, which, Intent(context, PomodoroAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Sets the alarm for the next end of the [timer]'s focus or break, or clears it when it isn't running. */
    fun schedule(context: Context, timer: PomodoroTimer, now: Instant = Instant.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = timer.nextEnd(now)
        if (next == null) {
            am.cancel(pending(context, 0))
            am.cancel(pending(context, 1))
            return
        }
        val at = next.at.toEpochMilli()
        if (ReminderAlarms.exact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, 0))
            am.cancel(pending(context, 1))
        } else {
            // as for reminders: whichever of the two comes first rings, the other finds the end announced already
            am.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending(context, 0))
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, 1))
        }
    }

    /** The user changed the pomodoro (started, paused, stopped it…): what was announced of the one before goes. */
    fun changed(context: Context) = Notifier.cancelPomodoro(context)

    /** Announces the end that has just come (once, and only a recent one), then sets the alarm for the next. */
    suspend fun fireDue(context: Context, now: Instant = Instant.now()) {
        val pomodoro = (context.applicationContext as PallinoApp).container.pomodoro ?: return
        val timer = pomodoro.getTimer()
        val running = timer as? PomodoroTimer.Running
        val end = timer.lastEnd(now)
        val announced = prefs(context).getLong(ANNOUNCED, Long.MIN_VALUE)
        if (running != null && end != null && end.at.toEpochMilli() > announced && Duration.between(end.at, now) <= KEPT_WHEN_MISSED) {
            Notifier.showPomodoroEnd(context, end.phase, running.startedAt + running.lengths.focus + running.lengths.pause)
            prefs(context).edit { putLong(ANNOUNCED, end.at.toEpochMilli()) }
        }
        schedule(context, timer, now)
    }
}

/** The end of the pomodoro's focus or break: say it. */
class PomodoroAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ReminderAlarms.inBackground(this, context) { PomodoroAlarms.fireDue(context) }
}
