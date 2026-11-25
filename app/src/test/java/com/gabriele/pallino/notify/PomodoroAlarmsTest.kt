package com.gabriele.pallino.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The pomodoro rings when its focus ends and when its break ends, with the app closed too: once each. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PomodoroAlarmsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val pomodoro get() = (context as PallinoApp).container.pomodoro!!
    private val alarmManager get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
    private val titles get() = notifications.map { shadowOf(it).contentTitle.toString() }

    /** When the pomodoro's alarms are set for, if they are. */
    private val alarms get() = alarmManager.scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.component?.className == PomodoroAlarmReceiver::class.java.name }
        .map { Instant.ofEpochMilli(it.triggerAtTime) }.toSet()

    // to the millisecond, as alarms are set
    private val start = Instant.now().minusSeconds(1).truncatedTo(ChronoUnit.MILLIS)
    private val running = PomodoroTimer.Running(start, PomodoroLengths(25, 5))

    /** Lets the app's work run (the watch on the pomodoro) until [done], for a while at most. */
    private fun waitFor(done: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
    }

    /**
     * [block], in the app's scope, until it is done: the test runs on the main thread, where the app's coroutines go on,
     * so it lets them run instead of blocking it.
     */
    private fun onApp(block: suspend () -> Unit) {
        val job = (context as PallinoApp).container.appScope.launch { block() }
        waitFor { job.isCompleted }
        assertTrue("still running", job.isCompleted)
    }

    private fun set(timer: PomodoroTimer) = onApp { pomodoro.setTimer(timer) }
    private fun fireDue(at: Instant) = onApp { PomodoroAlarms.fireDue(context, at) }

    @Before fun setUp() {
        (context as PallinoApp).container // starts watching the pomodoro
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context.getSharedPreferences("pomodoro", Context.MODE_PRIVATE).edit().clear().commit()
        set(PomodoroTimer.Stopped)
        waitFor { alarms.isEmpty() }
    }

    @Test fun startingSetsTheAlarmForTheEndOfTheFocusAndStoppingTakesItAway() {
        set(running)
        waitFor { alarms.isNotEmpty() }
        assertEquals(setOf(start + Duration.ofMinutes(25)), alarms)
        set(PomodoroTimer.Paused(Duration.ofMinutes(3), running.lengths))
        waitFor { alarms.isEmpty() }
        assertEquals(emptySet<Instant>(), alarms)
    }

    @Test fun theEndOfTheFocusThenOfTheBreakRingOnceEach() {
        val focusEnd = start + Duration.ofMinutes(25)
        set(running)
        waitFor { alarms == setOf(focusEnd) }
        fireDue(focusEnd)
        assertEquals(listOf("Time for a break"), titles)
        // the alarm is now for the end of the break
        assertEquals(setOf(focusEnd + Duration.ofMinutes(5)), alarms)
        // a second alarm for the same end (without exact alarms there are two) says nothing more
        fireDue(focusEnd + Duration.ofSeconds(30))
        assertEquals(1, notifications.size)

        fireDue(focusEnd + Duration.ofMinutes(5))
        assertEquals(listOf("Break over"), titles)
        assertEquals(emptySet<Instant>(), alarms)
    }

    @Test fun anEndLongMissedIsNotAnnounced() {
        set(running)
        waitFor { alarms.isNotEmpty() }
        // the phone was off for hours
        fireDue(start + Duration.ofHours(3))
        assertTrue(notifications.isEmpty())
        assertEquals(emptySet<Instant>(), alarms)
    }

    @Test fun changingThePomodoroTakesAwayWhatWasAnnounced() {
        set(running)
        waitFor { alarms.isNotEmpty() }
        fireDue(start + Duration.ofMinutes(26))
        assertEquals(listOf("Time for a break"), titles)
        // the user stops it: what was said goes
        set(PomodoroTimer.Stopped)
        waitFor { notifications.isEmpty() }
        assertTrue(notifications.isEmpty())
    }
}
