package com.gabriele.pallino

import com.gabriele.pallino.data.capture.CaptureDraftRepository
import com.gabriele.pallino.data.focus.PomodoroRepository
import java.time.Clock
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.logic.notes.ReadPhotoText
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.logic.account.DeleteCloudAccount
import com.gabriele.pallino.logic.account.SyncProfile
import com.gabriele.pallino.logic.transfer.EraseThisPhone
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.bookmarks.BookmarkPreviewRepository
import com.gabriele.pallino.data.bookmarks.remote.WebBookmarkPreviewRepository
import com.gabriele.pallino.data.notes.local.RoomNoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.places.local.RoomPlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.projects.local.RoomProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.local.RoomSettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sharing.SharingRepository
import com.gabriele.pallino.data.notes.NoteVersionRepository
import com.gabriele.pallino.data.sync.SyncScheduler
import com.gabriele.pallino.data.push.PushRegistrar
import com.gabriele.pallino.logic.sync.KeepInSync
import com.gabriele.pallino.data.spaces.SpaceConflictRepository
import com.gabriele.pallino.data.spaces.local.RoomSpaceConflictRepository
import com.gabriele.pallino.data.spaces.local.RoomSpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.tasks.local.RoomTaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.time.ClockTodayRepository
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.transfer.local.RoomTransferRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.data.trash.local.RoomTrashRepository
import com.gabriele.pallino.logic.search.ObserveSearchData
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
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
    val noteCursors: com.gabriele.pallino.data.notes.NoteCursorRepository? = null,
    /** How each note's page shows it (locked, Live or Markdown), on this phone; none in tests that don't need it. */
    val noteModes: com.gabriele.pallino.data.notes.NoteModeRepository? = null,
    /** The spaces folded away in the side menu, on this phone; none in tests that don't need them (none stays folded). */
    val foldedSpaces: com.gabriele.pallino.data.spaces.FoldedSpacesRepository? = null,
    /** The pictures of the notes, in the app's files; none in tests that don't need them. */
    val attachments: com.gabriele.pallino.data.attachments.AttachmentRepository? = null,
    /** The pictures of the notes on Pallino Cloud; none in tests that don't need them. */
    val blobs: com.gabriele.pallino.data.blobs.BlobRepository? = null,
    blobScheduler: com.gabriele.pallino.data.blobs.BlobScheduler? = null,
    /** The API keys of the Pallino Cloud account; none in tests that don't need them. */
    val keys: com.gabriele.pallino.data.keys.ApiKeyRepository? = null,
    /** The pomodoro going on this phone (Focus → the tomato); none in tests that don't need it. */
    val pomodoro: PomodoroRepository? = null,
    /** Draws the notes' Mermaid diagrams; none in tests that don't need it (diagrams show as their code). */
    val diagrams: com.gabriele.pallino.data.diagrams.DiagramRenderer? = null,
    /** The phone's calendars, whose events Timeline shows; none in tests that don't need them. */
    val calendars: com.gabriele.pallino.data.calendar.CalendarRepository? = null,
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

    /** Tidies the tasks written on Add with AI (Prettify), on the phone or in the cloud as the user chose. */
    val prettifyTask = com.gabriele.pallino.logic.tasks.PrettifyTask(settings, ai, clock, localModels, aiKey, spaces, projects)

    val observeSearchData = ObserveSearchData(tasks, notes, spaces, settings, today)

    /** Which tasks of others Focus and Timeline leave out. */
    val observeOthersTasks = com.gabriele.pallino.logic.tasks.ObserveOthersTasks(spaces, sharing, settings)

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
    val keepPictures: com.gabriele.pallino.logic.sync.KeepPicturesInStep? =
        if (blobs != null && blobScheduler != null) com.gabriele.pallino.logic.sync.KeepPicturesInStep(account, blobs, blobScheduler, appScope) else null
}
