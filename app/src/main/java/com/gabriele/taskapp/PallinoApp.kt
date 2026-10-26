package com.gabriele.taskapp

import android.app.Application
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.SqlitePersistence
import com.gabriele.taskapp.notify.Notifier
import com.gabriele.taskapp.notify.ReminderAlarms

/** The app process. It holds the data, so every screen and the reminders work on the same store. */
class PallinoApp : Application() {
    val store: AppStore by lazy {
        AppStore(SqlitePersistence(this)).also { s -> s.onRemindersChanged = { ReminderAlarms.reschedule(this) } }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
