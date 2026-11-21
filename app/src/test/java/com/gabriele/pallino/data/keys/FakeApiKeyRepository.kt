package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

/** [ApiKeyRepository] in memory, for ViewModel tests: an account whose password is [password]. */
class FakeApiKeyRepository(offer: KeyOffer? = OFFER) : ApiKeyRepository {
    val offer = MutableStateFlow(offer)
    val grantable = MutableStateFlow<Set<SpaceId>>(emptySet())
    /** The account's keys, newest first. */
    val keys = MutableStateFlow<List<ApiKey>>(emptyList())
    var password = "a passphrase long enough"
    /** What the next operation fails with; null: the account answers. */
    var failure: CloudError? = null
    val calls = mutableListOf<String>()
    private var made = 0

    private fun <T> answer(call: String, value: () -> KeyResult<T>): KeyResult<T> {
        calls += call
        return failure?.let { KeyResult.Failed(it) } ?: value()
    }

    override fun observeOffer(): Flow<KeyOffer?> = offer
    override fun observeGrantable(): Flow<Set<SpaceId>> = grantable

    override suspend fun keys() = answer("keys") { KeyResult.Done(keys.value) }

    override suspend fun create(name: String, expiresAt: Instant?, grants: List<KeyGrant>, password: String) =
        answer("create $name until $expiresAt with $grants") {
            if (password != this.password) return@answer KeyResult.Refused(KeyRefusal.WrongPassword)
            made++
            val key = ApiKey(ApiKeyId("k$made"), name, Instant.parse("2026-11-18T10:00:00Z"), expiresAt, null, false,
                grants.filter { g -> g.actions.values.any { it.isNotEmpty() } })
            keys.value = listOf(key) + keys.value
            KeyResult.Done(NewApiKey(key, "pallino_secret$made"))
        }

    override suspend fun edit(id: ApiKeyId, name: String?, grants: List<KeyGrant>?, password: String) =
        answer("edit ${id.value} name $name grants $grants") {
            if (grants != null && password != this.password) return@answer KeyResult.Refused(KeyRefusal.WrongPassword)
            val key = keys.value.firstOrNull { it.id == id } ?: return@answer KeyResult.Refused(KeyRefusal.NotFound)
            val changed = key.copy(name = name ?: key.name, grants = grants ?: key.grants)
            keys.value = keys.value.map { if (it.id == id) changed else it }
            KeyResult.Done(changed)
        }

    override suspend fun revoke(id: ApiKeyId) = answer("revoke ${id.value}") {
        if (keys.value.none { it.id == id }) return@answer KeyResult.Refused(KeyRefusal.NotFound)
        keys.value = keys.value.filter { it.id != id }
        KeyResult.Done(Unit)
    }

    companion object {
        val OFFER = KeyOffer(
            20,
            mapOf(
                KeyKind.Task to listOf("read", "create", "edit", "complete", "reschedule", "delete").map(::KeyAction),
                KeyKind.Note to listOf("read", "create", "edit", "organize", "delete").map(::KeyAction),
                KeyKind.Project to listOf("read", "create", "rename", "delete").map(::KeyAction),
            ),
        )
    }
}
