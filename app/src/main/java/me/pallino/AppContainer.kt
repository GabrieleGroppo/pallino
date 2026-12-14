package me.pallino

import me.pallino.data.capture.CaptureDraftRepository
import me.pallino.data.focus.PomodoroRepository
import java.time.Clock
import me.pallino.logic.notes.ExtractNoteTasks
import me.pallino.logic.notes.ReadPhotoText
import me.pallino.data.ai.LocalModelRepository
import me.pallino.data.ai.AiKeyRepository
import me.pallino.data.ai.AiProvider
import me.pallino.data.account.AccountRepository
import me.pallino.data.local.RoomStore
import me.pallino.logic.account.DeleteCloudAccount
import me.pallino.logic.account.SyncProfile
import me.pallino.logic.transfer.EraseThisPhone
import me.pallino.data.notes.NoteRepository
import me.pallino.data.bookmarks.BookmarkPreviewRepository
import me.pallino.data.bookmarks.remote.WebBookmarkPreviewRepository
import me.pallino.data.notes.local.RoomNoteRepository
import me.pallino.data.places.PlaceRepository
import me.pallino.data.places.local.RoomPlaceRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.projects.local.RoomProjectRepository
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.local.RoomSettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.sync.ContentSyncRepository
import me.pallino.data.sharing.SharingRepository
import me.pallino.data.notes.NoteVersionRepository
import me.pallino.data.sync.SyncScheduler
import me.pallino.data.push.PushRegistrar
import me.pallino.logic.sync.KeepInSync
import me.pallino.data.spaces.SpaceConflictRepository
import me.pallino.data.spaces.local.RoomSpaceConflictRepository
import me.pallino.data.spaces.local.RoomSpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.tasks.local.RoomTaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.data.time.ClockTodayRepository
import me.pallino.data.transfer.TransferRepository
import me.pallino.data.transfer.local.RoomTransferRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.data.trash.local.RoomTrashRepository
import me.pallino.logic.search.ObserveSearchData
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * One instance of each repository for the whole process, and the use cases built on them: what ViewModels and
 * receivers get. Each repository is an interface; the implementations work on the Room
 * database through [RoomStore].
 */
class AppContainer(
    data: RoomStore,
    val account: AccountRepository,
    val localModels: LocalModelRepository? = null,
    /** Every AI step, on the phone or in the cloud as the user chose (see RoutingAiProvider). */
    val ai: AiProvider? = null,
    /** The user's own Google AI Studio key, for the steps they delegate to the cloud. */
    val aiKey: AiKeyRepository? = null,
    val clock: Clock = Clock.systemDefaultZone(),
    /** The spaces and contents kept in step with the Pallino Cloud account; none in tests that don't need it. */
    contentSync: ContentSyncRepository? = null,
    /** Spaces shared between accounts of the same server; none in tests that don't need it. */
    val sharing: SharingRepository? = null,
    /** The versions of the notes' texts the server keeps; none in tests that don't need them. */
    val noteVersions: NoteVersionRepository? = null,
    scheduler: SyncScheduler? = null,
    push: PushRegistrar? = null,
    network: kotlinx.coroutines.flow.Flow<Unit>? = null,
    /** What Add has written and not saved; none in tests that don't need it. */
    val drafts: CaptureDraftRepository? = null,
    /** Where the cursor was left in each note, on this phone; none in tests that don't need it. */
    val noteCursors: me.pallino.data.notes.NoteCursorRepository? = null,
    /** How each note's page shows it (locked, Live or Markdown), on this phone; none in tests that don't need it. */
    val noteModes: me.pallino.data.notes.NoteModeRepository? = null,
    /** The spaces folded away in the side menu, on this phone; none in tests that don't need them (none stays folded). */
    val foldedSpaces: me.pallino.data.spaces.FoldedSpacesRepository? = null,
    /** The pictures of the notes, in the app's files; none in tests that don't need them. */
    val attachments: me.pallino.data.attachments.AttachmentRepository? = null,
    /** The pictures of the notes on Pallino Cloud; none in tests that don't need them. */
    val blobs: me.pallino.data.blobs.BlobRepository? = null,
    blobScheduler: me.pallino.data.blobs.BlobScheduler? = null,
    /** The API keys of the Pallino Cloud account; none in tests that don't need them. */
    val keys: me.pallino.data.keys.ApiKeyRepository? = null,
    /** The pomodoro going on this phone (Focus → the tomato); none in tests that don't need it. */
    val pomodoro: PomodoroRepository? = null,
    /** Draws the notes' Mermaid diagrams; none in tests that don't need it (diagrams show as their code). */
    val diagrams: me.pallino.data.diagrams.DiagramRenderer? = null,
    /** The phone's calendars, whose events Timeline shows; none in tests that don't need them. */
    val calendars: me.pallino.data.calendar.CalendarRepository? = null,
) {
    /** For work that must finish even when the screen that started it is gone (a deletion, then Back). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val tasks: TaskRepository = RoomTaskRepository(data)
    val notes: NoteRepository = RoomNoteRepository(data)
    val bookmarkPreviews: BookmarkPreviewRepository = WebBookmarkPreviewRepository()
    val spaces: SpaceRepository = RoomSpaceRepository(data)
    val spaceConflicts: SpaceConflictRepository = RoomSpaceConflictRepository(data)
    val projects: ProjectRepository = RoomProjectRepository(data)
    val places: PlaceRepository = RoomPlaceRepository(data)
    val trash: TrashRepository = RoomTrashRepository(data)
    val settings: SettingsRepository = RoomSettingsRepository(data)
    val transfer: TransferRepository = RoomTransferRepository(data)
    val today: TodayRepository = ClockTodayRepository()

    /** The toasts ViewModels post; the root of the UI shows them. */
    val messages = Messages(appScope)

    /** The confetti and rockets of the tasks the user ticks; the root of the UI plays them. */
    val celebrations = Celebrations(clock)

    val extractNoteTasks = ExtractNoteTasks(settings, tasks, ai, clock, spaces)
    val readPhotoText = ReadPhotoText(settings, ai)

    /** Tidies the tasks written on Add with AI (Tidy), on the phone or in the cloud as the user chose. */
    val tidyTask = me.pallino.logic.tasks.TidyTask(settings, ai, clock, localModels, aiKey, spaces, projects)

    val observeSearchData = ObserveSearchData(tasks, notes, spaces, settings, today)

    /** Which tasks of others Focus and Timeline leave out. */
    val observeOthersTasks = me.pallino.logic.tasks.ObserveOthersTasks(spaces, sharing, settings)

    /** Keeps the name in Profile and in the Pallino Cloud account the same. */
    val syncProfile = SyncProfile(account, settings)

    /** Deleting the Pallino Cloud account: the phone keeps everything and forgets the account's spaces. */
    val deleteCloudAccount = DeleteCloudAccount(account, contentSync)

    /** Erase all data: this phone only, signed out of Pallino Cloud; the account stays. */
    val eraseThisPhone = EraseThisPhone(account, transfer)

    /** The spaces and contents kept in step with the account, for what the screens show of it; none without it. */
    val sync: ContentSyncRepository? = contentSync

    /**
     * An invitation link the app was opened with (`…/invite#…`), until the user joins or lets it go: the root of the
     * UI shows it. Set by MainActivity.
     */
    val openedInvite = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** When this phone and the Pallino Cloud account are brought in step. */
    val keepInSync: KeepInSync? = contentSync?.let { KeepInSync(account, it, appScope, scheduler, push, network) }

    /** When the pictures of the notes go to the account and come from it. */
    val keepPictures: me.pallino.logic.sync.KeepPicturesInStep? =
        if (blobs != null && blobScheduler != null) me.pallino.logic.sync.KeepPicturesInStep(account, blobs, blobScheduler, appScope) else null
}
