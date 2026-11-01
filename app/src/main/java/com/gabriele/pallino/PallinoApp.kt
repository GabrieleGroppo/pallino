package com.gabriele.pallino

import android.app.Application
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.AppRepositories
import com.gabriele.pallino.data.legacy.LegacyImporter
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms

/** The app process. It holds the data, so every screen and the reminders work on the same store. */
class PallinoApp : Application() {
    val database: PallinoDatabase by lazy { PallinoDatabase.open(this) }
    val repositories: AppRepositories by lazy { AppRepositories(store) }
    val store: AppStore by lazy {
        // the first start on Room moves the old database in (or fails, leaving it as it was, rather than start empty)
        LegacyImporter(this, database).importIfNeeded()
        AppStore(RoomPersistence(database)).also { s -> s.onRemindersChanged = { ReminderAlarms.reschedule(this) } }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
