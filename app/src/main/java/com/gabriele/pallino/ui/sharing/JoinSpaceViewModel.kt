package com.gabriele.pallino.ui.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.sharing.InvitationPreview
import com.gabriele.pallino.data.sharing.SharingRepository
import com.gabriele.pallino.data.sharing.SharingResult
import com.gabriele.pallino.logic.sharing.InvitationLink
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Joining a shared space with an invitation: its [link] (opened from it or its QR code, or pasted), then where it leads
 * ([preview]), then the [name] to have there. [problem] says what went wrong; [joined] once in.
 */
data class JoinSpaceUiState(
    val link: String = "",
    val preview: InvitationPreview? = null,
    val name: String = "",
    val busy: Boolean = false,
    val problem: String? = null,
    val joined: Boolean = false,
)

sealed interface JoinSpaceAction {
    data class LinkChanged(val link: String) : JoinSpaceAction
    data class NameChanged(val name: String) : JoinSpaceAction
    /** Asks where the link leads. */
    data object Look : JoinSpaceAction
    data object Join : JoinSpaceAction
}

class JoinSpaceViewModel(
    private val sharing: SharingRepository,
    private val account: AccountRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    link: String,
) : ViewModel() {
    private val state = MutableStateFlow(JoinSpaceUiState(link = link))
    val uiState: StateFlow<JoinSpaceUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val signedIn = account.observeAccount().first() as? CloudAccount.SignedIn
            // the name in the space: the first name of the account, unless one was typed
            val first = signedIn?.profile?.firstName.orEmpty()
            state.update { if (it.name.isEmpty()) it.copy(name = first) else it }
            // from a QR code (pallino://invite#…): the link is the one on this account's server
            if (signedIn != null && InvitationLink.isForApp(link)) {
                state.update { if (it.link == link) it.copy(link = InvitationLink.onServer(link, signedIn.server)) else it }
            }
            if (link.isNotBlank()) look()
        }
    }

    fun onAction(action: JoinSpaceAction) {
        when (action) {
            is JoinSpaceAction.LinkChanged -> state.update { it.copy(link = action.link, preview = null, problem = null) }
            is JoinSpaceAction.NameChanged -> state.update { it.copy(name = action.name.take(100)) }
            JoinSpaceAction.Look -> viewModelScope.launch { look() }
            // joining finishes even if the dialog is closed meanwhile
            JoinSpaceAction.Join -> appScope.launch { join() }
        }
    }

    private suspend fun look() {
        state.update { it.copy(busy = true, problem = null) }
        val r = sharing.preview(state.value.link)
        state.update { it.copy(busy = false, preview = (r as? SharingResult.Done)?.value, problem = r.problem()) }
    }

    private suspend fun join() = appScope.async {
        val s = state.value
        state.update { it.copy(busy = true, problem = null) }
        val r = sharing.accept(s.link, s.name)
        r.problem()?.let { problem -> state.update { it.copy(busy = false, problem = problem) } } ?: run {
            messages.show("You are in ${s.preview?.spaceName ?: "the space"}")
            state.update { it.copy(busy = false, joined = true) }
        }
    }.await()

    companion object {
        fun factory(container: AppContainer, link: String) = viewModelFactory {
            initializer {
                JoinSpaceViewModel(checkNotNull(container.sharing), container.account, container.messages, container.appScope, link)
            }
        }
    }
}
