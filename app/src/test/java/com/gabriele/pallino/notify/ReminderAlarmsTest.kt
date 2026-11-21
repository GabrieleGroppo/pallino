package com.gabriele.pallino.notify

import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.data.inDays
import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.store
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderAlarmsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store get() = (context as PallinoApp).store
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
    private fun LocalDateTime.millis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val now = LocalDateTime.now().withSecond(0).withNano(0)

    /** Lets the app's work run (the database, the watch on tasks and preferences) until [done], for a while at most. */
    private fun waitFor(done: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
    }

    @Before
    fun setUp() {
        (context as PallinoApp).container // starts watching the reminders
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        store.tasks.toList().forEach { store.deleteTask(it.id) } // no sample tasks: only the test's
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit() // never checked yet
    }

    @Test
    fun theNextReminderIsTheAlarm() {
        runBlocking { ReminderAlarms.reschedule(context, now) }
        assertNull(shadowOf(alarmManager).nextScheduledAlarm) // nothing to remind
        store.addTask(Task(tid(0), sid(0), "Call the dentist", reminders = listOf(Reminder.At(now.plusHours(2)))))
        store.addTask(Task(tid(0), sid(0), "Water the plants", reminders = listOf(Reminder.At(now.plusHours(1)))))
        // adding a task sets the alarm already (the app watches the tasks); the earlier one comes first
        waitFor { shadowOf(alarmManager).nextScheduledAlarm?.triggerAtTime == now.plusHours(1).millis() }
        assertEquals(now.plusHours(1).millis(), shadowOf(alarmManager).nextScheduledAlarm!!.triggerAtTime)
    }

    @Test
    fun dueRemindersShowAndGoAway() {
        runBlocking { ReminderAlarms.reschedule(context, now.minusMinutes(5)) } // checked until five minutes ago
        val t = store.addTask(Task(tid(0), sid(0), "Call the dentist", reminders = listOf(Reminder.At(now.minusMinutes(1)), Reminder.Before(30))))
        // written beside the app's repositories, which hear of it a moment later (Room's invalidation tracker)
        waitFor { runBlocking { (context as PallinoApp).container.tasks.getTasks() }.isNotEmpty() }
        runBlocking { ReminderAlarms.fireDue(context, now) }
        assertEquals(1, notifications.size)
        assertEquals("Call the dentist", shadowOf(notifications.single()).contentTitle)
        // gone off: taken off the task, while one counting back from the task stays
        assertEquals(listOf(Reminder.Before(30)), store.task(t.id)!!.reminders)
        // nothing new: nothing more shows
        runBlocking { ReminderAlarms.fireDue(context, now.plusMinutes(1)) }
        assertEquals(1, notifications.size)
    }

    @Test
    fun aTaskWithATimeRemindsAtItsTimeUnlessOff() {
        val inAnHour = now.plusHours(1)
        if (inAnHour.toLocalDate() != now.toLocalDate()) return // too close to midnight for "today"
        runBlocking { ReminderAlarms.reschedule(context, now) }
        val time = "%d:%02d %s".format((inAnHour.hour + 11) % 12 + 1, inAnHour.minute, if (inAnHour.hour < 12) "AM" else "PM")
        store.addTask(Task(tid(0), sid(0), "Dinner", day = inDays(0), time = time))
        waitFor { shadowOf(alarmManager).nextScheduledAlarm != null }
        assertEquals(inAnHour.millis(), shadowOf(alarmManager).nextScheduledAlarm!!.triggerAtTime)
        store.reminderLead = null
        waitFor { shadowOf(alarmManager).nextScheduledAlarm == null }
        assertNull(shadowOf(alarmManager).nextScheduledAlarm)
    }

    @Test
    fun doneLaterAndTomorrowFromTheNotification() {
        val a = store.addTask(Task(tid(0), sid(0), "Call the dentist", day = inDays(0)))
        val b = store.addTask(Task(tid(0), sid(0), "Water the plants", day = inDays(0)))
        val c = store.addTask(Task(tid(0), sid(0), "Buy a gift"))
        fun tap(action: String, id: TaskId, done: () -> Boolean) {
            ReminderActionReceiver().onReceive(context, Intent(action).putExtra(Notifier.EXTRA_TASK, id.value))
            waitFor(done)
        }
        tap(ReminderActionReceiver.DONE, a.id) { store.task(a.id)!!.done }
        assertTrue(store.task(a.id)!!.done)
        tap(ReminderActionReceiver.LATER, b.id) { store.task(b.id)!!.reminders.isNotEmpty() }
        val later = (store.task(b.id)!!.reminders.single() as Reminder.At).time
        assertTrue(later.isAfter(LocalDateTime.now().plusMinutes(58)) && later.isBefore(LocalDateTime.now().plusMinutes(61)))
        tap(ReminderActionReceiver.TOMORROW, c.id) { store.task(c.id)!!.day != null }
        assertEquals(inDays(1), store.task(c.id)!!.day) // no date before: tomorrow
    }

    @Test
    fun theMorningSummaryComesWhenItIsOn() {
        store.addTask(Task(tid(0), sid(0), "Call the dentist", day = inDays(0)))
        val at = now.minusMinutes(1)
        runBlocking { ReminderAlarms.reschedule(context, now.minusMinutes(5)) }
        runBlocking { ReminderAlarms.fireDue(context, now) }
        assertTrue(notifications.isEmpty()) // off by default
        store.summaryAt = at.toLocalTime()
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { ReminderAlarms.reschedule(context, now.minusMinutes(5)) }
        runBlocking { ReminderAlarms.fireDue(context, now) }
        if (at.toLocalDate() == now.toLocalDate()) {
            assertEquals("Today: 1 task", shadowOf(notifications.single()).contentTitle)
        }
    }

    @Test
    fun theEveningSummaryComesBesideTheMorningOne() {
        val at = now.minusMinutes(1)
        if (at.toLocalDate() != now.toLocalDate()) return // too close to midnight
        store.addTask(Task(tid(0), sid(0), "Water the plants", day = inDays(0)))
        store.summaryAt = at.toLocalTime()
        store.eveningAt = at.toLocalTime()
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { ReminderAlarms.reschedule(context, now.minusMinutes(5)) }
        runBlocking { ReminderAlarms.fireDue(context, now) }
        val titles = notifications.map { shadowOf(it).contentTitle.toString() }.toSet()
        assertEquals(setOf("Today: 1 task", "Still open today: 1 task"), titles)
    }
}
