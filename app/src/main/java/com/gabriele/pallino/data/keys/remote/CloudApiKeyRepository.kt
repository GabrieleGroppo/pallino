package com.gabriele.pallino.data.keys.remote

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.keys.ApiKey
import com.gabriele.pallino.data.keys.ApiKeyId
import com.gabriele.pallino.data.keys.ApiKeyRepository
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyGrant
import com.gabriele.pallino.data.keys.KeyKind
import com.gabriele.pallino.data.keys.KeyOffer
import com.gabriele.pallino.data.keys.KeyRefusal
import com.gabriele.pallino.data.keys.KeyResult
import com.gabriele.pallino.data.keys.KeySpaces
import com.gabriele.pallino.data.keys.NewApiKey
import com.gabriele.pallino.data.sync.AgentCapabilities
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * [ApiKeyRepository] on Pallino Cloud: [api] as whoever [session] says is signed in, for a server whose
 * [capabilities] say it has keys. A key's grants name spaces by their id on the account; [spaces] says which space
 * here each one is.
 */
internal class CloudApiKeyRepository(
    private val session: CloudSession,
    private val api: ApiKeysApi,
    private val spaces: KeySpaces,
    private val capabilities: CapabilitiesRepository,
) : ApiKeyRepository {
    override fun observeOffer(): Flow<KeyOffer?> = combine(session.account, capabilities.observeCapabilities()) { a, c ->
        if (a is CloudAccount.SignedIn) c?.agent?.let(::offerOf) else null
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeGrantable(): Flow<Set<SpaceId>> = session.account.map { it is CloudAccount.SignedIn }.distinctUntilChanged()
        .flatMapLatest { signedIn -> if (signedIn) spaces.observeOnAccount().map { it.keys } else flowOf(emptySet()) }

    override suspend fun keys(): KeyResult<List<ApiKey>> = available {
        val here = spaces.observeOnAccount().first()
        asked { server, token -> api.list(server, token) }.map { list -> list.map { it.toModel(here) } }
    }

    override suspend fun create(name: String, expiresAt: Instant?, grants: List<KeyGrant>, password: String): KeyResult<NewApiKey> = available {
        val here = spaces.observeOnAccount().first()
        val remote = remoteGrants(grants, here) ?: return@available KeyResult.Refused(KeyRefusal.NotOnAccount)
        val request = CreateKeyDto(name.trim(), password, expiresAt?.truncatedTo(ChronoUnit.SECONDS)?.toString(), remote)
        asked { server, token -> api.create(server, token, request) }.map { NewApiKey(it.toModel(here), it.secret.orEmpty()) }
    }

    override suspend fun edit(id: ApiKeyId, name: String?, grants: List<KeyGrant>?, password: String): KeyResult<ApiKey> = available {
        val here = spaces.observeOnAccount().first()
        val remote = if (grants == null) null else {
            val mine = remoteGrants(grants, here) ?: return@available KeyResult.Refused(KeyRefusal.NotOnAccount)
            // the grants on spaces not on this phone stay: read from the key as the account has it now
            val now = when (val r = asked { server, token -> api.list(server, token) }) {
                is KeyResult.Done -> r.value.firstOrNull { it.id.equals(id.value, ignoreCase = true) } ?: return@available KeyResult.Refused(KeyRefusal.NotFound)
                is KeyResult.Refused -> return@available r
                is KeyResult.Failed -> return@available r
            }
            val local = here.values.map { it.lowercase() }.toSet()
            mine + now.grants.filter { it.spaceId.lowercase() !in local }
        }
        val request = EditKeyDto(name?.trim(), if (remote != null) password else null, remote)
        asked { server, token -> api.edit(server, token, id.value, request) }.map { it.toModel(here) }
    }

    override suspend fun revoke(id: ApiKeyId): KeyResult<Unit> = available { asked { server, token -> api.revoke(server, token, id.value) } }

    /** [operation], for a server that has keys. */
    private suspend fun <T> available(operation: suspend () -> KeyResult<T>): KeyResult<T> = when (val c = capabilities.capabilities()) {
        is CloudResult.Failed -> KeyResult.Failed(c.error)
        is CloudResult.Ok -> if (c.value.agent != null) operation() else KeyResult.Refused(KeyRefusal.NotAvailable)
    }

    private suspend fun <T> asked(call: suspend (server: String, token: String) -> CloudResult<KeyResult<T>>): KeyResult<T> =
        when (val r = session.authorized(call)) {
            is CloudResult.Ok -> r.value
            is CloudResult.Failed -> KeyResult.Failed(r.error)
        }

    private companion object {
        val KINDS = mapOf("project" to KeyKind.Project, "note" to KeyKind.Note, "task" to KeyKind.Task)
        val WIRE = KINDS.entries.associate { (wire, kind) -> kind to wire }

        fun offerOf(agent: AgentCapabilities) = KeyOffer(
            agent.keys,
            // in the order of KeyKind: the server's map has none of its own
            KeyKind.entries.mapNotNull { kind -> agent.actions[WIRE.getValue(kind)]?.let { kind to it.map(::KeyAction) } }.toMap(),
        )

        /**
         * [grants] as the account names them, one per space and only those with an action; null when a space isn't on
         * the account (in [here]).
         */
        fun remoteGrants(grants: List<KeyGrant>, here: Map<SpaceId, String>): List<KeyGrantDto>? = grants
            .groupBy { it.space }
            .mapValues { (_, same) -> same.flatMap { it.actions.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, sets) -> sets.flatten().toSet() } }
            .mapValues { (_, actions) -> actions.filterValues { it.isNotEmpty() } }
            .filterValues { it.isNotEmpty() }
            .map { (space, actions) ->
                val remote = here[space] ?: return null
                KeyGrantDto(remote, actions.entries.associate { (kind, set) -> WIRE.getValue(kind) to set.map { it.name } })
            }

        fun KeyDto.toModel(here: Map<SpaceId, String>): ApiKey {
            val local = here.entries.associate { (space, remote) -> remote.lowercase() to space }
            val (mine, others) = grants.partition { it.spaceId.lowercase() in local }
            return ApiKey(
                ApiKeyId(id), name, Instant.parse(createdAt), expiresAt?.let(Instant::parse), lastUsedAt?.let(Instant::parse), expired,
                mine.map { g ->
                    KeyGrant(local.getValue(g.spaceId.lowercase()),
                        g.actions.mapNotNull { (kind, actions) -> KINDS[kind]?.let { it to actions.map(::KeyAction).toSet() } }.toMap())
                },
                others.size,
            )
        }

        fun <T, R> KeyResult<T>.map(f: (T) -> R): KeyResult<R> = when (this) {
            is KeyResult.Done -> KeyResult.Done(f(value))
            is KeyResult.Refused -> this
            is KeyResult.Failed -> this
        }
    }
}
