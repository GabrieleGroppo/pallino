package com.gabriele.pallino.data.sharing

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** [SharingRepository] in memory, for ViewModel tests: an account that answers what [answer] says. */
class FakeSharingRepository(available: Boolean = true) : SharingRepository {
    val available = MutableStateFlow(available)
    val spaces = MutableStateFlow<Map<SpaceId, SpaceSharing>>(emptyMap())
    /** What the next operation is refused with; null: done. */
    var refusal: SharingRefusal? = null
    val calls = mutableListOf<String>()
    var preview = InvitationPreview("Casa", "Ada", 2, Instant.parse("2026-11-24T10:00:00Z"), "https://cloud.example.org")

    private fun <T> answer(call: String, value: T): SharingResult<T> {
        calls += call
        return refusal?.let { SharingResult.Refused(it) } ?: SharingResult.Done(value)
    }

    override fun observeAvailable(): Flow<Boolean> = available
    override fun observeSharing(space: SpaceId): Flow<SpaceSharing?> = spaces.map { it[space] }
    override suspend fun invite(space: SpaceId) = answer("invite $space", Invitation("https://cloud.example.org/invite#" + "s".repeat(43), Instant.parse("2026-11-24T10:00:00Z")))
    override suspend fun preview(link: String) = answer("preview $link", preview)
    override suspend fun accept(link: String, name: String) = answer("accept $link as $name", Unit)
    override suspend fun leave(space: SpaceId) = answer("leave $space", Unit).also { if (it is SharingResult.Done) spaces.value -= space }
    override suspend fun remove(space: SpaceId, member: String) = answer("remove $member from $space", Unit)
}
