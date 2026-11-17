package com.gabriele.pallino.data.sharing.remote

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.sharing.Invitation
import com.gabriele.pallino.data.sharing.InvitationPreview
import com.gabriele.pallino.data.sharing.SharingRefusal
import com.gabriele.pallino.data.sharing.SharingRepository
import com.gabriele.pallino.data.sharing.SharingResult
import com.gabriele.pallino.data.sharing.SharingStore
import com.gabriele.pallino.data.sharing.SpaceSharing
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import com.gabriele.pallino.data.sync.ContentSyncRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi

/**
 * [SharingRepository] on Pallino Cloud: [api] as whoever [session] says is signed in, for a server whose
 * [capabilities] say it shares; how each space is shared is in [store], as the last sync left it, and [sync] brings
 * in what an operation changed.
 */
internal class CloudSharingRepository(
    private val session: CloudSession,
    private val api: SharingApi,
    private val store: SharingStore,
    private val capabilities: CapabilitiesRepository,
    private val sync: ContentSyncRepository,
) : SharingRepository {
    override fun observeAvailable(): Flow<Boolean> =
        combine(session.account, capabilities.observeCapabilities()) { a, c -> a is CloudAccount.SignedIn && c?.sharing == true }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeSharing(space: SpaceId): Flow<SpaceSharing?> =
        session.account.map { it is CloudAccount.SignedIn }.flatMapLatest { signedIn -> if (signedIn) store.observeSharing(space) else flowOf(null) }

    override suspend fun invite(space: SpaceId): SharingResult<Invitation> = available {
        val (remote, sharing) = store.sharing(space) ?: return@available SharingResult.Refused(SharingRefusal.NotOnAccount)
        if (!sharing.isOwner) return@available SharingResult.Refused(SharingRefusal.NotOwner)
        // the owner is in the space by its username until named: the others see the name of the profile instead
        val own = sharing.members.firstOrNull { it.id == sharing.membershipId }
        val name = (session.account.value as? CloudAccount.SignedIn)?.profile?.let { "${it.firstName} ${it.lastName}".trim() }.orEmpty()
        if (own != null && own.name == sharing.owner && name.isNotEmpty()) {
            asked { server, token -> api.renameMember(server, token, remote, own.id, name.take(100)) }
        }
        asked { server, token -> api.invite(server, token, remote) }
    }

    override suspend fun preview(link: String): SharingResult<InvitationPreview> = available {
        val secret = secretOf(link) ?: return@available SharingResult.Refused(SharingRefusal.NotALink)
        asked { server, token -> api.preview(server, token, secret) }
    }

    override suspend fun accept(link: String, name: String): SharingResult<Unit> = available {
        val secret = secretOf(link) ?: return@available SharingResult.Refused(SharingRefusal.NotALink)
        asked { server, token -> api.accept(server, token, secret, name) }.also { if (it is SharingResult.Done) sync.sync() }
    }

    override suspend fun leave(space: SpaceId): SharingResult<Unit> = available {
        val (remote, sharing) = store.sharing(space) ?: return@available SharingResult.Refused(SharingRefusal.NotOnAccount)
        val own = sharing.membershipId
        // the owner doesn't leave: it deletes the space
        if (sharing.isOwner || own == null) return@available SharingResult.Refused(SharingRefusal.NotOwner)
        asked { server, token -> api.removeMember(server, token, remote, own) }.also { if (it is SharingResult.Done) sync.sync() }
    }

    override suspend fun remove(space: SpaceId, member: String): SharingResult<Unit> = available {
        val (remote, sharing) = store.sharing(space) ?: return@available SharingResult.Refused(SharingRefusal.NotOnAccount)
        if (!sharing.isOwner) return@available SharingResult.Refused(SharingRefusal.NotOwner)
        asked { server, token -> api.removeMember(server, token, remote, member) }.also { if (it is SharingResult.Done) sync.sync() }
    }

    /** [operation], for a server that shares spaces. */
    private suspend fun <T> available(operation: suspend () -> SharingResult<T>): SharingResult<T> = when (val c = capabilities.capabilities()) {
        is CloudResult.Failed -> SharingResult.Failed(c.error)
        is CloudResult.Ok -> if (c.value.sharing) operation() else SharingResult.Refused(SharingRefusal.NotAvailable)
    }

    private suspend fun <T> asked(call: suspend (server: String, token: String) -> CloudResult<SharingResult<T>>): SharingResult<T> =
        when (val r = session.authorized(call)) {
            is CloudResult.Ok -> r.value
            is CloudResult.Failed -> SharingResult.Failed(r.error)
        }

    private companion object {
        /** The secret of an invitation: what follows `#` in its link (`…/invite#<43 base64url characters>`), or the secret alone. */
        fun secretOf(link: String): String? = link.trim().substringAfterLast('#').takeIf { SECRET.matches(it) }

        val SECRET = Regex("^[A-Za-z0-9_-]{43}$")
    }
}
