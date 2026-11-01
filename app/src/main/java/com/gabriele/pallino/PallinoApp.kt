package com.gabriele.pallino

import android.app.Application
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.legacy.LegacyImporter
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.logic.alarms
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** The app process. It holds the data, so every screen and the reminders work on the same store. */
class PallinoApp : Application() {
    val database: PallinoDatabase by lazy { PallinoDatabase.open(this) }
    val container: AppContainer by lazy { AppContainer(store).also(::watchReminders) }
    val store: AppStore by lazy {
        // the first start on Room moves the old database in (or fails, leaving it as it was, rather than start empty)
        LegacyImporter(this, database).importIfNeeded()
        AppStore(RoomPersistence(database))
    }

    /** Whenever the alarms the tasks and preferences make change, the next one is set again. */
    private fun watchReminders(c: AppContainer) {
        c.appScope.launch {
            combine(c.tasks.observeTasks(), c.settings.observeSettings(), c.today.observeToday()) { tasks, s, today ->
                alarms(tasks, today, s.reminderLead, s.summaryAt, s.eveningAt)
            }.distinctUntilChanged().collect { ReminderAlarms.reschedule(this@PallinoApp) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
