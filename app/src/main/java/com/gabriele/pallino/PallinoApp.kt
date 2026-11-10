package com.gabriele.pallino

import com.gabriele.pallino.data.capture.local.FileCaptureDraftRepository
import java.io.File
import com.gabriele.pallino.data.ai.local.LiteRtAiProvider
import com.gabriele.pallino.data.ai.local.FileLocalModelRepository
import com.gabriele.pallino.data.ai.local.KeystoreAiKeyVault
import com.gabriele.pallino.data.ai.remote.GeminiAiProvider
import com.gabriele.pallino.data.ai.remote.GoogleAiKeyRepository
import com.gabriele.pallino.data.ai.RoutingAiProvider
import android.app.Application
import com.gabriele.pallino.data.legacy.LegacyImporter
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.account.local.KeystoreSessionVault
import com.gabriele.pallino.data.account.remote.CloudAccountRepository
import com.gabriele.pallino.data.account.remote.CloudApi
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.sync.remote.CloudContentSyncRepository
import com.gabriele.pallino.data.sync.remote.SyncApi
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import com.gabriele.pallino.data.push.remote.FcmPushRegistrar
import com.gabriele.pallino.data.remote.NetworkMonitor
import com.gabriele.pallino.background.WorkSyncScheduler
import com.gabriele.pallino.data.spaces.remote.SpaceEvents
import com.gabriele.pallino.data.spaces.remote.SpacesApi
import com.gabriele.pallino.data.remote.UrlConnectionEventStream
import com.gabriele.pallino.data.remote.UrlConnectionTransport
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.logic.alarms
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** The app process: the database and the repositories every screen, receiver and alarm uses. */
class PallinoApp : Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()
    val database: PallinoDatabase by lazy { PallinoDatabase.open(this) }
    val container: AppContainer by lazy {
        val cloudHttp = CloudHttp(UrlConnectionTransport())
        val cloudApi = CloudApi(cloudHttp)
        val session = CloudSession(cloudApi, KeystoreSessionVault(this))
        val account = CloudAccountRepository(cloudApi, session)
        val spaceStore = RoomSpaceSyncStore(data)
        val spaceSync = CloudContentSyncRepository(session, SyncApi(cloudHttp), SpacesApi(cloudHttp), spaceStore,
            RoomContentSyncStore(data, spaceStore), SpaceEvents(session, UrlConnectionEventStream()))
        val scheduler = WorkSyncScheduler(this)
        val push = FcmPushRegistrar(this, session, cloudHttp)
        val models = FileLocalModelRepository(File(noBackupFilesDir, "ai-models"))
        val aiKeys = KeystoreAiKeyVault(this)
        // a model answering a long note takes longer than Pallino Cloud
        val aiTransport = UrlConnectionTransport(timeoutMs = 90_000)
        val ai = RoutingAiProvider(onDevice = LiteRtAiProvider(models), cloud = GeminiAiProvider(aiKeys, aiTransport))
        AppContainer(data, account, models, ai, GoogleAiKeyRepository(aiKeys, aiTransport), spaceSync = spaceSync, scheduler = scheduler, push = push, network = NetworkMonitor(this).changes(), drafts = FileCaptureDraftRepository(File(noBackupFilesDir, "add-draft.json"))).also { c ->
            watchReminders(c)
            c.keepInSync?.start()
            // notes saved before version 8: what their text gives, worked out once, in the background
            c.appScope.launch { data.deriveOldNotes() }
        }
    }
    private val data: RoomStore by lazy {
        // the first start on Room moves the old database in (or fails, leaving it as it was, rather than start empty)
        LegacyImporter(this, database).importIfNeeded()
        RoomStore(database).also { it.prepare() }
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
