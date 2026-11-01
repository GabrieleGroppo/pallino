package com.gabriele.pallino

import android.app.Application
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.AppRepositories
import com.gabriele.pallino.data.SqlitePersistence
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms

/** The app process. It holds the data, so every screen and the reminders work on the same store. */
class PallinoApp : Application() {
    val repositories: AppRepositories by lazy { AppRepositories(store) }
    val store: AppStore by lazy {
        AppStore(SqlitePersistence(this)).also { s -> s.onRemindersChanged = { ReminderAlarms.reschedule(this) } }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
