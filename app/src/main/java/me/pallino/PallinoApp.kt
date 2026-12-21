package me.pallino

import me.pallino.data.calendar.local.PhoneCalendarRepository
import me.pallino.data.capture.local.FileCaptureDraftRepository
import me.pallino.data.notes.local.FileNoteCursorRepository
import me.pallino.data.notes.local.FileNoteModeRepository
import me.pallino.data.spaces.local.FileFoldedSpacesRepository
import me.pallino.background.AttachmentCleanupWorker
import me.pallino.background.OldWorkers
import me.pallino.data.attachments.local.LocalAttachmentRepository
import me.pallino.data.diagrams.local.WebViewDiagramRenderer
import me.pallino.background.WorkBlobScheduler
import me.pallino.data.blobs.local.RoomBlobStore
import me.pallino.data.blobs.remote.CloudBlobRepository
import me.pallino.data.blobs.remote.HttpBlobApi
import me.pallino.data.remote.UrlConnectionByteTransport
import java.io.File
import me.pallino.data.ai.local.LiteRtAiProvider
import me.pallino.data.ai.local.MlKitAiProvider
import me.pallino.data.ai.local.PhotoJpeg
import me.pallino.data.ai.local.FileLocalModelRepository
import me.pallino.data.ai.local.KeystoreAiKeyVault
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.remote.CheckedAiKeyRepository
import me.pallino.data.ai.remote.CloudAiProvider
import me.pallino.data.ai.remote.GeminiApi
import me.pallino.data.ai.remote.MistralApi
import me.pallino.data.ai.RoutingAiProvider
import android.app.Application
import me.pallino.data.legacy.LegacyImporter
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.account.local.KeystoreSessionVault
import me.pallino.data.account.remote.CloudAccountRepository
import me.pallino.data.account.remote.HttpCloudApi
import me.pallino.data.account.remote.VaultCloudSession
import me.pallino.data.remote.CloudHttp
import me.pallino.data.spaces.local.RoomSpaceSyncStore
import me.pallino.data.sync.remote.CloudContentSyncRepository
import me.pallino.data.sync.remote.HttpSyncApi
import me.pallino.data.sync.SyncScheduler
import me.pallino.data.sync.local.RoomContentSyncStore
import me.pallino.data.push.remote.FcmPushRegistrar
import me.pallino.data.sharing.local.RoomSharingStore
import me.pallino.data.keys.local.RoomKeySpaces
import me.pallino.data.keys.remote.CloudApiKeyRepository
import me.pallino.data.keys.remote.HttpApiKeysApi
import me.pallino.data.notes.remote.CloudNoteVersionRepository
import me.pallino.data.notes.remote.HttpVersionsApi
import me.pallino.data.sharing.remote.CloudSharingRepository
import me.pallino.data.sharing.remote.HttpSharingApi
import me.pallino.data.push.remote.HttpDevicesApi
import me.pallino.data.sync.remote.CloudCapabilitiesRepository
import me.pallino.data.sync.remote.HttpCapabilitiesApi
import me.pallino.data.remote.NetworkMonitor
import me.pallino.background.WorkSyncScheduler
import me.pallino.data.spaces.remote.SseSpaceEvents
import me.pallino.data.spaces.remote.HttpSpacesApi
import me.pallino.data.remote.UrlConnectionEventStream
import me.pallino.data.remote.UrlConnectionTransport
import me.pallino.data.local.RoomStore
import me.pallino.notify.Notifier
import me.pallino.notify.ReminderAlarms
import me.pallino.notify.PomodoroAlarms
import me.pallino.data.focus.local.FilePomodoroRepository
import me.pallino.logic.alarms
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The app process: the database and the repositories every screen, receiver and alarm uses. The container is made at
 * once, on whatever thread first asks for it; the database is opened off the main thread ([open]), and the
 * repositories wait for it, as the screens do (they show nothing until the preferences come).
 */
open class PallinoApp : Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    /** Whether the database may be used on the main thread: never in the app; tests set data up on theirs. */
    protected open val mainThreadQueries = false

    val database: PallinoDatabase by lazy { PallinoDatabase.open(this, mainThreadQueries) }

    /** Queues a sync and keeps the periodic check; a push asks it without opening the database. */
    val syncScheduler: SyncScheduler by lazy { WorkSyncScheduler(this) }

    /** Done once [open] has run. */
    private val opened = CompletableDeferred<Unit>()

    val container: AppContainer by lazy {
        val cloudHttp = CloudHttp(UrlConnectionTransport())
        // Pallino Cloud: each part is made here, once, and the others know it by its interface
        val cloudApi = HttpCloudApi(cloudHttp)
        val session = VaultCloudSession(cloudApi, KeystoreSessionVault(this))
        val account = CloudAccountRepository(cloudApi, session)
        val spaceStore = RoomSpaceSyncStore(data)
        val capabilities = CloudCapabilitiesRepository(session, HttpCapabilitiesApi(cloudHttp))
        // POST /v1/sync may take the server up to 60 s (a long page, the lock of other writers): its own wait
        val syncHttp = CloudHttp(UrlConnectionTransport(timeoutMs = 60_000))
        val contentSync = CloudContentSyncRepository(session, HttpSyncApi(syncHttp), HttpSpacesApi(cloudHttp), spaceStore,
            RoomContentSyncStore(data, spaceStore), SseSpaceEvents(session, UrlConnectionEventStream()), capabilities)
        val sharing = CloudSharingRepository(session, HttpSharingApi(cloudHttp), RoomSharingStore(data), capabilities, contentSync)
        val versions = CloudNoteVersionRepository(session, HttpVersionsApi(cloudHttp), capabilities, contentSync)
        val keys = CloudApiKeyRepository(session, HttpApiKeysApi(cloudHttp), RoomKeySpaces(data), capabilities)
        val push = FcmPushRegistrar(this, session, capabilities, HttpDevicesApi(cloudHttp))
        val attachments = LocalAttachmentRepository(this, data)
        val blobScheduler = WorkBlobScheduler(this)
        val blobs = CloudBlobRepository(session, HttpBlobApi(UrlConnectionByteTransport()), RoomBlobStore(data), attachments, capabilities, blobScheduler)
        val models = FileLocalModelRepository(File(noBackupFilesDir, "ai-models"))
        val aiVaults = CloudAi.entries.associateWith { KeystoreAiKeyVault(this, it) }
        // a model answering a long note takes longer than Pallino Cloud
        val aiTransport = UrlConnectionTransport(timeoutMs = 90_000)
        val aiApis = mapOf(CloudAi.Google to GeminiApi(aiTransport), CloudAi.Mistral to MistralApi(aiTransport))
        val photoJpeg = PhotoJpeg(this)
        // photos on the phone go to ML Kit (Play builds), not to the language model
        val ai = RoutingAiProvider(
            onDevice = LiteRtAiProvider(models),
            cloud = aiApis.mapValues { (service, api) -> CloudAiProvider(service, aiVaults.getValue(service), api) { uri -> photoJpeg(uri) } },
            photosOnDevice = MlKitAiProvider(this),
        )
        AppContainer(data, account, models, ai, CheckedAiKeyRepository(aiVaults, aiApis), contentSync = contentSync, sharing = sharing, noteVersions = versions, scheduler = syncScheduler, push = push, network = NetworkMonitor(this).changes(), drafts = FileCaptureDraftRepository(File(noBackupFilesDir, "add-draft.json")),
            noteCursors = FileNoteCursorRepository(File(noBackupFilesDir, "note-cursors.json")),
            noteModes = FileNoteModeRepository(File(noBackupFilesDir, "note-modes.json")),
            foldedSpaces = FileFoldedSpacesRepository(File(noBackupFilesDir, "menu-folded-spaces.json")),
            attachments = attachments, blobs = blobs, blobScheduler = blobScheduler, keys = keys,
            pomodoro = FilePomodoroRepository(File(noBackupFilesDir, "pomodoro.json")),
            diagrams = WebViewDiagramRenderer(this), calendars = PhoneCalendarRepository(this)).also { c ->
            // before any work is queued again: what was queued under the old package's names
            OldWorkers.forget(this)
            c.appScope.launch(Dispatchers.IO) { open() }
            watchReminders(c)
            watchPomodoro(c)
            c.keepInSync?.start()
            c.keepPictures?.start()
            // notes saved before version 8: what their text gives, worked out once, in the background
            c.appScope.launch { data.deriveOldNotes() }
            // pictures nothing shows any more, once a day
            AttachmentCleanupWorker.schedule(this)
        }
    }
    private val data: RoomStore by lazy { RoomStore(database, opened = opened) }

    /**
     * Opens the database, off the main thread: the first start on Room moves the old database in (or fails, leaving it
     * as it was, rather than start empty), Room runs its migrations, and [RoomStore.prepare] brings it to the rules'
     * state. A failure stops the app, as it did when this ran on the main thread.
     */
    private fun open() {
        try {
            LegacyImporter(this, database).importIfNeeded()
            data.prepare()
            opened.complete(Unit)
        } catch (e: Throwable) {
            opened.completeExceptionally(e)
            throw e
        }
    }

    /** Waits until the database is open (the container is made if it isn't yet): for tests that use [database]. */
    suspend fun awaitOpen() {
        container
        opened.await()
    }

    /** Whenever the alarms the tasks and preferences make change, the next one is set again. */
    private fun watchReminders(c: AppContainer) {
        c.appScope.launch {
            combine(c.tasks.observeTasks(), c.settings.observeSettings(), c.today.observeToday()) { tasks, s, today ->
                alarms(tasks, today, s.reminderLead, s.summaryAt, s.eveningAt)
            }.distinctUntilChanged().collect { ReminderAlarms.reschedule(this@PallinoApp) }
        }
    }

    /**
     * Whenever the pomodoro changes, its alarm is set again for the end of its focus or break; a change after the
     * first one read (the user's: an alarm only reads it) also takes away what was announced of the one before.
     */
    private fun watchPomodoro(c: AppContainer) {
        val pomodoro = c.pomodoro ?: return
        c.appScope.launch {
            var first = true
            pomodoro.observeTimer().distinctUntilChanged().collect { timer ->
                if (!first) PomodoroAlarms.changed(this@PallinoApp)
                first = false
                PomodoroAlarms.schedule(this@PallinoApp, timer)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
