package me.pallino.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.account.AccountRepository
import me.pallino.data.account.CloudResult
import me.pallino.data.notes.NoteRepository
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.transfer.TransferRepository
import me.pallino.logic.account.SyncProfile
import me.pallino.logic.transfer.ImportPickedFile
import me.pallino.logic.transfer.PickedFile
import me.pallino.logic.transfer.addedMessage
import me.pallino.ui.common.Messages
import me.pallino.ui.common.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.pallino.data.attachments.AttachmentRepository

data class WelcomeUiState(
    val isLoading: Boolean = true,
    /** A name typed before 0.9, to start the field with. */
    val legacyName: String = "",
    val defaultServer: String = "",
    /** Tasks and notes already here (an old install, a backup or the demo just restored): they stay. */
    val tasks: Int = 0,
    val notes: Int = 0,
) {
    val hasOwnData: Boolean get() = tasks > 0 || notes > 0
}

sealed interface WelcomeAction {
    /** Start: who the user is; the app opens. */
    data class Started(val firstName: String, val lastName: String) : WelcomeAction
    /** A backup (or the demo) picked here is added at once; notes go to the first space. */
    class FileImported(val name: String, val bytes: ByteArray) : WelcomeAction
}

/** The first launch: connect to Pallino Cloud or start with a profile on this phone. */
class WelcomeViewModel(
    tasks: TaskRepository,
    notes: NoteRepository,
    private val spaces: SpaceRepository,
    private val settings: SettingsRepository,
    private val transfer: TransferRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    private val account: AccountRepository,
    private val syncProfile: SyncProfile,
    private val defaultServer: String,
    /** The pictures of the notes a restored backup brings; none in tests that don't need them. */
    attachments: AttachmentRepository? = null,
) : ViewModel() {
    private val importPicked = ImportPickedFile(transfer, attachments)

    val uiState: StateFlow<WelcomeUiState> = combine(tasks.observeTasks(), notes.observeNotes(), settings.observeSettings()) { t, n, s ->
        WelcomeUiState(isLoading = false, legacyName = s.legacyName.orEmpty(), defaultServer = defaultServer, tasks = t.size, notes = n.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WelcomeUiState())

    fun onAction(action: WelcomeAction) {
        appScope.launch {
            when (action) {
                is WelcomeAction.Started -> {
                    val first = action.firstName.trim()
                    if (first.isNotEmpty()) settings.updateSettings { it.copy(firstName = first, lastName = action.lastName.trim()) }
                }
                is WelcomeAction.FileImported -> {
                    val all = spaces.getSpaces()
                    val current = settings.getSettings().currentSpace
                    val space = all.firstOrNull { it.id == current } ?: all.firstOrNull() ?: return@launch
                    when (val picked = importPicked(action.name, action.bytes, space)) {
                        is PickedFile.BackupFound -> messages.show(addedMessage(transfer.importBackup(picked.contents)))
                        is PickedFile.Message -> messages.show(picked.text)
                    }
                }
            }
        }
    }

    /** Finish the profile import even when saving the name removes this welcome screen. */
    suspend fun signIn(server: String, email: String, password: String): String? = appScope.async {
        when (val result = account.signIn(server, email, password)) {
            is CloudResult.Ok -> { syncProfile.takeFromServer(result.value); null }
            is CloudResult.Failed -> result.error.text()
        }
    }.await()

    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): String? = appScope.async {
        when (val result = account.register(server, email, firstName, lastName, password)) {
            is CloudResult.Ok -> { syncProfile.takeFromServer(result.value); null }
            is CloudResult.Failed -> result.error.text()
        }
    }.await()

    /** Asks for a link to a new password for [email]. Returns what went wrong, or null once it was asked. */
    suspend fun forgotPassword(server: String, email: String): String? =
        (account.forgotPassword(server, email) as? CloudResult.Failed)?.error?.text()

    companion object {
        fun factory(container: AppContainer, defaultServer: String) = viewModelFactory {
            initializer {
                WelcomeViewModel(
                    container.tasks, container.notes, container.spaces, container.settings, container.transfer, container.messages,
                    container.appScope, container.account, container.syncProfile, defaultServer, container.attachments,
                )
            }
        }
    }
}
