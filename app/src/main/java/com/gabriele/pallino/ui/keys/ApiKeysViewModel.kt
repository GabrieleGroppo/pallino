package com.gabriele.pallino.ui.keys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.keys.ApiKey
import com.gabriele.pallino.data.keys.ApiKeyId
import com.gabriele.pallino.data.keys.ApiKeyRepository
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyGrant
import com.gabriele.pallino.data.keys.KeyKind
import com.gabriele.pallino.data.keys.KeyOffer
import com.gabriele.pallino.data.keys.KeyRefusal
import com.gabriele.pallino.data.keys.KeyResult
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.logic.keys.toggled
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** How long a new key lasts. */
enum class KeyExpiry(val days: Long?) { Never(null), Month(30), Quarter(90), Year(365) }

/** What a key may do, space by space: a kind or a space left out is out of its reach. */
typealias KeyAccess = Map<SpaceId, Map<KeyKind, Set<KeyAction>>>

/** A key being made ([original] null) or changed: what is typed and chosen, before it is saved. */
data class KeyEditor(
    val original: ApiKey? = null,
    val name: String = original?.name.orEmpty(),
    val expiry: KeyExpiry = KeyExpiry.Never,
    val access: KeyAccess = original?.access().orEmpty(),
    val password: String = "",
    val working: Boolean = false,
    /** What went wrong with the last save; null when nothing did. */
    val problem: String? = null,
) {
    val isNew: Boolean get() = original == null
    val nameChanged: Boolean get() = original != null && name.trim() != original.name
    val accessChanged: Boolean get() = original != null && access != original.access()
    /** Making a key, and changing what it may do, ask for the account's password again. */
    val needsPassword: Boolean get() = isNew || accessChanged
    val canSave: Boolean
        get() = !working && name.isNotBlank() && (isNew || nameChanged || accessChanged) && (!needsPassword || password.isNotEmpty())
}

/** What a key may do on the spaces here. */
fun ApiKey.access(): KeyAccess = grants.associate { it.space to it.actions.filterValues { a -> a.isNotEmpty() } }.filterValues { it.isNotEmpty() }

data class ApiKeysUiState(
    /** The keys haven't been asked for yet. */
    val isLoading: Boolean = true,
    /** The account's keys, newest first. */
    val keys: List<ApiKey> = emptyList(),
    /** Why the keys couldn't be listed; null when they were. */
    val problem: String? = null,
    /** What the server lets a key be granted; null when it has no keys. */
    val offer: KeyOffer? = null,
    /** The spaces here that a key can be granted, in the order of the spaces. */
    val spaces: List<Space> = emptyList(),
    val editor: KeyEditor? = null,
    /** The secret of the key just made, shown until the user is done with it: never again afterwards. */
    val secret: String? = null,
    /** Today and the zone of the phone, to say when a key was used and until when it works. */
    val today: LocalDate = LocalDate.MIN,
    val zone: ZoneId = ZoneOffset.UTC,
)

sealed interface ApiKeysAction {
    data object Reload : ApiKeysAction
    data object NewKey : ApiKeysAction
    data class Open(val id: ApiKeyId) : ApiKeysAction
    data object EditorClosed : ApiKeysAction
    data class NameChanged(val name: String) : ApiKeysAction
    data class ExpiryChanged(val expiry: KeyExpiry) : ApiKeysAction
    data class ActionToggled(val space: SpaceId, val kind: KeyKind, val action: KeyAction) : ApiKeysAction
    data class PasswordChanged(val password: String) : ApiKeysAction
    data object Save : ApiKeysAction
    data class Revoke(val id: ApiKeyId) : ApiKeysAction
    data object SecretShown : ApiKeysAction
}

/**
 * The API keys of the Pallino Cloud account: listed when the page opens, made with what they may do space by space,
 * renamed, changed and revoked. A secret just made stays in the state only until the user is done with it.
 */
class ApiKeysViewModel(
    private val keys: ApiKeyRepository,
    spaces: SpaceRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    private val clock: Clock,
) : ViewModel() {
    private data class Local(
        val isLoading: Boolean = true, val keys: List<ApiKey> = emptyList(), val problem: String? = null,
        val editor: KeyEditor? = null, val secret: String? = null,
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<ApiKeysUiState> =
        combine(local, keys.observeOffer(), keys.observeGrantable(), spaces.observeSpaces()) { l, offer, grantable, all ->
            ApiKeysUiState(
                isLoading = l.isLoading, keys = l.keys, problem = l.problem, offer = offer, spaces = all.filter { it.id in grantable },
                editor = l.editor, secret = l.secret, today = LocalDate.now(clock), zone = clock.zone,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApiKeysUiState())

    init { reload() }

    fun onAction(action: ApiKeysAction) {
        when (action) {
            ApiKeysAction.Reload -> reload()
            ApiKeysAction.NewKey -> local.update { it.copy(editor = KeyEditor()) }
            is ApiKeysAction.Open -> local.update { l -> l.copy(editor = l.keys.firstOrNull { it.id == action.id }?.let { KeyEditor(it) }) }
            ApiKeysAction.EditorClosed -> local.update { if (it.editor?.working == true) it else it.copy(editor = null) }
            is ApiKeysAction.NameChanged -> editor { it.copy(name = action.name.replace("\n", " ").take(MAX_NAME), problem = null) }
            is ApiKeysAction.ExpiryChanged -> editor { it.copy(expiry = action.expiry) }
            is ApiKeysAction.ActionToggled -> editor { it.copy(access = it.access.toggled(action.space, action.kind, action.action)) }
            is ApiKeysAction.PasswordChanged -> editor { it.copy(password = action.password, problem = null) }
            ApiKeysAction.Save -> save()
            is ApiKeysAction.Revoke -> revoke(action.id)
            ApiKeysAction.SecretShown -> local.update { it.copy(secret = null) }
        }
    }

    private fun editor(change: (KeyEditor) -> KeyEditor) = local.update { l -> l.editor?.let { l.copy(editor = change(it)) } ?: l }

    private fun reload() = viewModelScope.launch {
        local.update { it.copy(isLoading = true, problem = null) }
        when (val r = keys.keys()) {
            is KeyResult.Done -> local.update { it.copy(isLoading = false, keys = r.value) }
            else -> local.update { it.copy(isLoading = false, problem = r.problem()) }
        }
    }

    private fun save() {
        val e = local.value.editor?.takeIf { it.canSave } ?: return
        editor { it.copy(working = true, problem = null) }
        viewModelScope.launch {
            val original = e.original
            if (original == null) {
                val until = e.expiry.days?.let { clock.instant().plus(Duration.ofDays(it)) }
                when (val r = keys.create(e.name.trim(), until, e.access.grants(), e.password)) {
                    is KeyResult.Done -> local.update { it.copy(keys = listOf(r.value.key) + it.keys, editor = null, secret = r.value.secret) }
                    else -> failed(r)
                }
            } else {
                val name = e.name.trim().takeIf { e.nameChanged }
                val grants = e.access.grants().takeIf { e.accessChanged }
                when (val r = keys.edit(original.id, name, grants, if (grants != null) e.password else "")) {
                    is KeyResult.Done -> {
                        local.update { l -> l.copy(keys = l.keys.map { if (it.id == original.id) r.value else it }, editor = null) }
                        messages.show("“${r.value.name}” saved")
                    }
                    else -> failed(r)
                }
            }
        }
    }

    /** What went wrong stays in the editor; a key no longer there goes from the list. */
    private fun failed(r: KeyResult<*>) {
        local.update { l ->
            val e = l.editor ?: return@update l
            val gone = r is KeyResult.Refused && r.reason == KeyRefusal.NotFound && e.original != null
            l.copy(
                keys = if (gone) l.keys.filter { it.id != e.original?.id } else l.keys,
                editor = e.copy(working = false, problem = r.problem(), password = if (r.isWrongPassword()) "" else e.password),
            )
        }
    }

    private fun revoke(id: ApiKeyId) {
        val key = local.value.keys.firstOrNull { it.id == id } ?: return
        editor { it.copy(working = true) }
        // revoking finishes even if the page is left
        appScope.launch {
            val r = keys.revoke(id)
            val revoked = r is KeyResult.Done || (r is KeyResult.Refused && r.reason == KeyRefusal.NotFound)
            local.update { l ->
                if (revoked) l.copy(keys = l.keys.filter { it.id != id }, editor = l.editor?.takeIf { it.original?.id != id })
                else l.copy(editor = l.editor?.copy(working = false))
            }
            messages.show(if (revoked) "“${key.name}” revoked" else r.problem() ?: "")
        }
    }

    private fun KeyAccess.grants() = map { (space, actions) -> KeyGrant(space, actions) }

    private fun KeyResult<*>.isWrongPassword() = this is KeyResult.Refused && reason == KeyRefusal.WrongPassword

    companion object {
        /** The server takes a name of 1 to 100 characters on one line. */
        const val MAX_NAME = 100

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                // the page opens only where the server offers keys, so with Pallino Cloud
                ApiKeysViewModel(requireNotNull(container.keys), container.spaces, container.messages, container.appScope, container.clock)
            }
        }
    }
}
