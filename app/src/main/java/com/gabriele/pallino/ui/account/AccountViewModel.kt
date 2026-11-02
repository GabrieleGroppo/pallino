package com.gabriele.pallino.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.logic.account.SyncProfile
import com.gabriele.pallino.ui.common.Messages
import com.gabriele.pallino.ui.common.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountUiState(
    val isLoading: Boolean = true,
    /** The name as saved. */
    val firstName: String = "",
    val lastName: String = "",
    val cloud: CloudAccount = CloudAccount.SignedOut,
)

sealed interface AccountAction {
    data class NameSaved(val firstName: String, val lastName: String) : AccountAction
}

/** The profile page: who the user is; with Pallino Cloud on, a saved name goes to the account too. */
class AccountViewModel(
    private val settings: SettingsRepository,
    private val account: AccountRepository,
    private val syncProfile: SyncProfile,
    private val messages: Messages,
    private val appScope: CoroutineScope,
) : ViewModel() {
    val uiState: StateFlow<AccountUiState> = combine(settings.observeSettings(), account.observeAccount()) { s, cloud ->
        AccountUiState(isLoading = false, firstName = s.firstName, lastName = s.lastName, cloud = cloud)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountUiState())

    fun onAction(action: AccountAction) {
        // saving and signing out finish even if the page is left
        appScope.launch {
            when (action) {
                is AccountAction.NameSaved -> {
                    val first = action.firstName.trim()
                    if (first.isEmpty()) return@launch
                    settings.updateSettings { it.copy(firstName = first, lastName = action.lastName.trim()) }
                    val signedIn = account.observeAccount().first() is CloudAccount.SignedIn
                    val error = if (signedIn) syncProfile() else null
                    messages.show(
                        when {
                            !signedIn -> "Profile saved"
                            error == null -> "Profile saved, in Pallino Cloud too"
                            else -> "Saved on this phone. Pallino Cloud: ${error.text()}"
                        },
                    )
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                AccountViewModel(container.settings, container.account, container.syncProfile, container.messages, container.appScope)
            }
        }
    }
}
