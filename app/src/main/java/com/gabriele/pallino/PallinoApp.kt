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
import com.gabriele.pallino.data.account.remote.HttpCloudApi
import com.gabriele.pallino.data.account.remote.VaultCloudSession
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.sync.remote.CloudContentSyncRepository
import com.gabriele.pallino.data.sync.remote.HttpSyncApi
import com.gabriele.pallino.data.sync.SyncScheduler
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import com.gabriele.pallino.data.push.remote.FcmPushRegistrar
import com.gabriele.pallino.data.remote.NetworkMonitor
import com.gabriele.pallino.background.WorkSyncScheduler
import com.gabriele.pallino.data.spaces.remote.SseSpaceEvents
import com.gabriele.pallino.data.spaces.remote.HttpSpacesApi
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

    /** Queues a sync and keeps the periodic check; a push asks it without opening the database. */
    val syncScheduler: SyncScheduler by lazy { WorkSyncScheduler(this) }
    val container: AppContainer by lazy {
        val cloudHttp = CloudHttp(UrlConnectionTransport())
        // Pallino Cloud: each part is made here, once, and the others know it by its interface
        val cloudApi = HttpCloudApi(cloudHttp)
        val session = VaultCloudSession(cloudApi, KeystoreSessionVault(this))
        val account = CloudAccountRepository(cloudApi, session)
        val spaceStore = RoomSpaceSyncStore(data)
        val contentSync = CloudContentSyncRepository(session, HttpSyncApi(cloudHttp), HttpSpacesApi(cloudHttp), spaceStore,
            RoomContentSyncStore(data, spaceStore), SseSpaceEvents(session, UrlConnectionEventStream()))
        val push = FcmPushRegistrar(this, session, cloudHttp)
        val models = FileLocalModelRepository(File(noBackupFilesDir, "ai-models"))
        val aiKeys = KeystoreAiKeyVault(this)
        // a model answering a long note takes longer than Pallino Cloud
        val aiTransport = UrlConnectionTransport(timeoutMs = 90_000)
        val ai = RoutingAiProvider(onDevice = LiteRtAiProvider(models), cloud = GeminiAiProvider(aiKeys, aiTransport))
        AppContainer(data, account, models, ai, GoogleAiKeyRepository(aiKeys, aiTransport), contentSync = contentSync, scheduler = syncScheduler, push = push, network = NetworkMonitor(this).changes(), drafts = FileCaptureDraftRepository(File(noBackupFilesDir, "add-draft.json"))).also { c ->
            watchReminders(c)
            c.keepInSync?.start()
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
