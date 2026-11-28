package com.gabriele.pallino.ui.profile

import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.SaveAiKeyResult
import com.gabriele.pallino.data.ai.SavedAiKey
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.ModelState
import kotlinx.coroutines.Job
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.Trashed
import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.MAX_SPACES
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.notesZip
import com.gabriele.pallino.logic.transfer.ImportPickedFile
import com.gabriele.pallino.logic.transfer.PickedFile
import com.gabriele.pallino.logic.transfer.addedMessage
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.RefusedProject
import com.gabriele.pallino.data.sharing.SharingRepository
import com.gabriele.pallino.data.keys.ApiKeyRepository
import kotlinx.coroutines.flow.map
import com.gabriele.pallino.logic.account.DeleteCloudAccount
import com.gabriele.pallino.logic.account.SyncProfile
import com.gabriele.pallino.logic.transfer.EraseThisPhone
import com.gabriele.pallino.ui.common.Messages
import com.gabriele.pallino.ui.common.text
import com.gabriele.pallino.ui.ai.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import com.gabriele.pallino.logic.notes.imageFiles
import com.gabriele.pallino.data.attachments.AttachmentRepository
import com.gabriele.pallino.data.blobs.BlobRepository
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.calendar.CalendarRepository
import com.gabriele.pallino.data.calendar.PhoneCalendar

/** A backup picked, waiting to be confirmed: added to what is here, or (an automatic one, [restoring]) replacing it. */
data class PendingBackup(val contents: Backup.Contents, val restoring: Boolean)

/** What a space holds, for its row in Profile. */
data class SpaceCounts(val openTasks: Int = 0, val notes: Int = 0, val projects: Int = 0)

data class ProfileUiState(
    val isLoading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val spaces: List<Space> = emptyList(),
    /** Under [MAX_SPACES]: New space can make one. */
    val canAddSpace: Boolean = true,
    val counts: Map<com.gabriele.pallino.data.SpaceId, SpaceCounts> = emptyMap(),
    val openTasks: Int = 0,
    val doneTasks: Int = 0,
    val notes: Int = 0,
    val places: List<Place> = emptyList(),
    val trash: List<Trashed> = emptyList(),
    val pendingBackup: PendingBackup? = null,
    val cloud: CloudAccount = CloudAccount.SignedOut,
    /** The projects the account refused as they are: they stay here, and go when they change. */
    val refused: List<RefusedProject> = emptyList(),
    /** Signed in to a server that shares spaces: a shared space can be joined. */
    val sharingAvailable: Boolean = false,
    /** Signed in to a server that keeps the pictures of notes: they can come in advance. */
    val picturesAvailable: Boolean = false,
    /** The pictures of notes come in advance, on Wi-Fi, instead of when a note shows them. */
    val picturesInAdvance: Boolean = false,
    /** Signed in to a server with API keys: they can be made and revoked. */
    val keysAvailable: Boolean = false,
    /** The server offered for signing in (the development one in debug builds). */
    val defaultServer: String = "",
    val models: Map<LocalModel, ModelState> = emptyMap(),
    /** The Google AI Studio key saved, or null; null too when this build can't use one. */
    val aiKey: SavedAiKey? = null,
    /** This build reads the phone's calendars, for Timeline. */
    val calendarsAvailable: Boolean = false,
    /** The user lets Pallino read them. */
    val calendarAccess: Boolean = false,
    /** The phone's calendars, to choose those Timeline shows. */
    val phoneCalendars: List<PhoneCalendar> = emptyList(),
)

sealed interface ProfileAction {
    /** Any preference: [change] gets them as they are and gives them back as they should be. */
    class Settings(val change: (AppSettings) -> AppSettings) : ProfileAction
    data class SpaceMoved(val from: Int, val to: Int) : ProfileAction
    data class PlaceAdded(val name: String) : ProfileAction
    data class PlaceRenamed(val id: PlaceId, val name: String) : ProfileAction
    data class PlaceDeleted(val id: PlaceId) : ProfileAction
    /** A file picked with Import: notes go to Add's space at once, a backup waits to be confirmed. */
    class FileImported(val name: String, val bytes: ByteArray) : ProfileAction
    data class AutoBackupPicked(val contents: Backup.Contents) : ProfileAction
    data object BackupConfirmed : ProfileAction
    data object BackupDismissed : ProfileAction
    data class TrashRestored(val id: Long) : ProfileAction
    data object TrashEmptied : ProfileAction
    data object EraseAll : ProfileAction
    /** Pallino Cloud turned off: signed out here and on the server; the profile stays on the phone. */
    data class DownloadModel(val model: LocalModel) : ProfileAction
    data class CancelModel(val model: LocalModel) : ProfileAction
    data class RemoveModel(val model: LocalModel) : ProfileAction
    data object AiKeyRemoved : ProfileAction
    data class PicturesInAdvance(val on: Boolean) : ProfileAction
    data object CloudTurnedOff : ProfileAction
    /** Timeline shows the events of [calendar], or stops. */
    data class CalendarShown(val calendar: CalendarId, val shown: Boolean) : ProfileAction
    /** Access to the calendars may have changed: Android answered, or Profile is seen again. */
    data object CalendarAccessChecked : ProfileAction
}

/** Profile: who the user is, the numbers, the spaces, the preferences and the data on this phone. */
class ProfileViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val spaces: SpaceRepository,
    private val projects: ProjectRepository,
    private val places: PlaceRepository,
    private val trash: TrashRepository,
    private val settings: SettingsRepository,
    private val transfer: TransferRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    private val account: AccountRepository,
    private val syncProfile: SyncProfile,
    private val defaultServer: String,
    private val models: LocalModelRepository? = null,
    private val aiKey: AiKeyRepository? = null,
    private val deleteCloudAccount: DeleteCloudAccount = DeleteCloudAccount(account, null),
    private val eraseThisPhone: EraseThisPhone = EraseThisPhone(account, transfer),
    /** The pictures of the notes, for exports and imports; none in tests that don't need them. */
    private val attachments: AttachmentRepository? = null,
    /** The sync with Pallino Cloud, for what it couldn't send; none in tests that don't need it. */
    private val sync: ContentSyncRepository? = null,
    /** Sharing spaces between accounts; none in tests that don't need it. */
    private val sharing: SharingRepository? = null,
    /** The pictures of the notes on Pallino Cloud; none in tests that don't need them. */
    private val blobs: BlobRepository? = null,
    /** The API keys of the account; none in tests that don't need them. */
    private val keys: ApiKeyRepository? = null,
    /** The phone's calendars, for Timeline; none in tests that don't need them. */
    private val calendars: CalendarRepository? = null,
) : ViewModel() {
    private val modelJobs = mutableMapOf<LocalModel, Job>()
    private val modelStates = models?.states ?: MutableStateFlow(emptyMap<LocalModel, ModelState>())
    init { viewModelScope.launch { models?.refresh() } }
    private val pending = MutableStateFlow<PendingBackup?>(null)
    private var latest = Lists()

    private data class Lists(
        val tasks: List<Task> = emptyList(), val notes: List<Note> = emptyList(), val spaces: List<Space> = emptyList(),
        val projects: List<Project> = emptyList(), val places: List<Place> = emptyList(),
    )

    private val lists = combine(tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), projects.observeProjects(), places.observePlaces(), ::Lists)

    /** What isn't the user's data: the account and the AI, combined to keep the outer combine within five flows. */
    private data class Services(val cloud: CloudAccount, val models: Map<LocalModel, ModelState>, val aiKey: SavedAiKey?,
        val refused: List<RefusedProject>, val offers: Offers)

    /** What the server offers: sharing, the pictures and whether they come in advance, API keys. */
    private data class Offers(val sharing: Boolean = false, val pictures: Boolean = false, val picturesInAdvance: Boolean = false,
        val keys: Boolean = false)

    private val offers = combine(sharing?.observeAvailable() ?: flowOf(false), blobs?.observeAvailable() ?: flowOf(false),
        blobs?.observePrefetch() ?: flowOf(false), keys?.observeOffer()?.map { it != null } ?: flowOf(false), ::Offers)

    private val services = combine(account.observeAccount(), modelStates, aiKey?.observeKey() ?: flowOf(null),
        sync?.observeRefused() ?: flowOf(emptyList()), offers, ::Services)

    /** What is on this phone besides the data: the Trash, a backup waiting, the calendars. */
    private data class Local(val trash: List<Trashed>, val pending: PendingBackup?, val calendarAccess: Boolean, val calendars: List<PhoneCalendar>)

    private val local = combine(trash.observeTrash(), pending, calendars?.observeAccess() ?: flowOf(false),
        calendars?.observeCalendars() ?: flowOf(emptyList()), ::Local)

    val uiState: StateFlow<ProfileUiState> = combine(lists, settings.observeSettings(), local, services) { l, s, here, services ->
        val (cloud, modelStates, savedKey, refused, offered) = services
        val t = here.trash
        val p = here.pending
        latest = l
        ProfileUiState(
            isLoading = false, settings = s, spaces = l.spaces, canAddSpace = l.spaces.size < MAX_SPACES,
            counts = l.spaces.associate { sp ->
                sp.id to SpaceCounts(l.tasks.count { it.space == sp.id && !it.done }, l.notes.count { it.space == sp.id }, l.projects.count { it.space == sp.id })
            },
            openTasks = l.tasks.count { !it.done }, doneTasks = l.tasks.count { it.done }, notes = l.notes.size, places = l.places,
            trash = t, pendingBackup = p, cloud = cloud, refused = if (cloud is CloudAccount.SignedIn) refused else emptyList(),
            sharingAvailable = offered.sharing, picturesAvailable = offered.pictures, picturesInAdvance = offered.picturesInAdvance,
            keysAvailable = offered.keys,
            defaultServer = defaultServer, models = modelStates, aiKey = savedKey,
            calendarsAvailable = calendars != null, calendarAccess = here.calendarAccess, phoneCalendars = here.calendars,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState(defaultServer = defaultServer))

    fun onAction(action: ProfileAction) {
        val s = uiState.value
        // what moves data in or out finishes even if Profile is left meanwhile
        val scope = when (action) {
            is ProfileAction.FileImported, ProfileAction.BackupConfirmed, ProfileAction.EraseAll, ProfileAction.CloudTurnedOff -> appScope
            else -> viewModelScope
        }
        scope.launch {
            when (action) {
                is ProfileAction.DownloadModel -> {
                    if (modelJobs[action.model]?.isActive != true) {
                        modelJobs[action.model] = viewModelScope.launch { models?.download(action.model) }
                    }
                }
                is ProfileAction.CancelModel -> modelJobs[action.model]?.cancel()
                is ProfileAction.RemoveModel -> models?.remove(action.model)
                ProfileAction.AiKeyRemoved -> {
                    aiKey?.remove()
                    messages.show("Google AI Studio key removed")
                }
                is ProfileAction.Settings -> settings.updateSettings(action.change)
                is ProfileAction.PicturesInAdvance -> blobs?.setPrefetch(action.on)
                is ProfileAction.SpaceMoved -> spaces.move(action.from, action.to)
                is ProfileAction.PlaceAdded -> {
                    val name = action.name.trim()
                    if (name.isNotEmpty() && !places.add(name)) messages.show("“$name” is already there")
                }
                is ProfileAction.PlaceRenamed -> places.rename(action.id, action.name)
                is ProfileAction.PlaceDeleted -> places.delete(action.id)
                is ProfileAction.FileImported -> imported(action.name, action.bytes, s)
                is ProfileAction.AutoBackupPicked -> pending.value = PendingBackup(action.contents, restoring = true)
                ProfileAction.BackupConfirmed -> pending.value?.let { p ->
                    pending.value = null
                    if (p.restoring) {
                        transfer.restoreBackup(p.contents)
                        messages.show("Backup restored")
                    } else {
                        messages.show(addedMessage(transfer.importBackup(p.contents)))
                    }
                }
                ProfileAction.BackupDismissed -> pending.value = null
                is ProfileAction.TrashRestored -> if (trash.restore(action.id)) messages.show("Put back")
                ProfileAction.TrashEmptied -> trash.empty()
                ProfileAction.EraseAll -> eraseThisPhone()
                ProfileAction.CloudTurnedOff -> {
                    account.signOut()
                    messages.show("Signed out of Pallino Cloud")
                }
                is ProfileAction.CalendarShown -> settings.updateSettings { st ->
                    st.copy(timelineCalendars = if (action.shown) st.timelineCalendars + action.calendar else st.timelineCalendars - action.calendar)
                }
                ProfileAction.CalendarAccessChecked -> calendars?.refresh()
            }
        }
    }

    private val importPicked = ImportPickedFile(transfer, attachments)

    private suspend fun imported(name: String, bytes: ByteArray, s: ProfileUiState) {
        val space = s.spaces.firstOrNull { it.id == s.settings.currentSpace } ?: s.spaces.firstOrNull() ?: return
        when (val picked = importPicked(name, bytes, space)) {
            is PickedFile.BackupFound -> pending.value = PendingBackup(picked.contents, restoring = false)
            is PickedFile.Message -> messages.show(picked.text)
        }
    }

    /** Signs in to Pallino Cloud; the profile on the phone takes the account's. Returns what went wrong, or null. */
    suspend fun signIn(server: String, email: String, password: String): String? = appScope.async {
        when (val r = account.signIn(server, email, password)) {
            is CloudResult.Ok -> {
                syncProfile.takeFromServer(r.value)
                messages.show("Signed in to Pallino Cloud: your profile is in step")
                null
            }
            is CloudResult.Failed -> r.error.text()
        }
    }.await()

    /** Makes an account with the name given (which the profile takes) and signs in. Returns what went wrong, or null. */
    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): String? = appScope.async {
        when (val r = account.register(server, email, firstName, lastName, password)) {
            is CloudResult.Ok -> {
                syncProfile.takeFromServer(r.value)
                messages.show("Account made: your profile is in Pallino Cloud")
                null
            }
            is CloudResult.Failed -> r.error.text()
        }
    }.await()

    /**
     * Deletes the Pallino Cloud account after its [password]; this phone keeps everything. Returns what went wrong, or
     * null.
     */
    suspend fun deleteCloudAccount(password: String): String? = appScope.async {
        when (val r = deleteCloudAccount.invoke(password)) {
            is CloudResult.Ok -> {
                messages.show("Pallino Cloud account deleted. Everything stays on this phone")
                null
            }
            is CloudResult.Failed -> if (r.error == CloudError.WrongCredentials) "Wrong password" else r.error.text()
        }
    }.await()

    /** Checks the Google AI Studio key typed with Google and saves it. Returns what went wrong, or null. */
    suspend fun saveAiKey(key: String): String? = appScope.async {
        when (val r = aiKey?.save(key) ?: SaveAiKeyResult.Failed(0)) {
            SaveAiKeyResult.Saved -> {
                messages.show("Google AI Studio key saved")
                null
            }
            else -> r.text()
        }
    }.await()

    /** A full backup, to save as a file. */
    suspend fun backup(): String = transfer.exportBackup()

    /** A full backup as the file to save: the .json, or a zip with the pictures of its notes when they show any. */
    suspend fun backupFile(): BackupFile {
        val json = transfer.exportBackup()
        val pictures = pictureBytes(imageFiles(json))
        return Backup.file(json) { pictures[it] }?.let { BackupFile(it, zip = true) } ?: BackupFile(json.toByteArray(Charsets.UTF_8), zip = false)
    }

    /** Every note as a file in one zip, with the pictures they show. */
    suspend fun notesZip(format: NoteFormat): ByteArray = latest.let { l ->
        val pictures = pictureBytes(l.notes.flatMap { imageFiles(it.body) }.distinct())
        notesZip(l.notes, l.tasks, format, { id -> l.projects.firstOrNull { it.id == id }?.name }) { pictures[it] }
    }

    private suspend fun pictureBytes(files: List<String>): Map<String, ByteArray> =
        files.mapNotNull { f -> attachments?.bytes(f)?.let { f to it } }.toMap()

    companion object {
        fun factory(container: AppContainer, defaultServer: String) = viewModelFactory {
            initializer {
                ProfileViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.places, container.trash,
                    container.settings, container.transfer, container.messages, container.appScope, container.account,
                    container.syncProfile, defaultServer, container.localModels, container.aiKey, container.deleteCloudAccount,
                    container.eraseThisPhone, container.attachments, container.sync, container.sharing, container.blobs, container.keys,
                    container.calendars,
                )
            }
        }
    }
}

/** A backup as it is saved: a zip when it carries pictures, the .json otherwise. */
class BackupFile(val bytes: ByteArray, val zip: Boolean)
