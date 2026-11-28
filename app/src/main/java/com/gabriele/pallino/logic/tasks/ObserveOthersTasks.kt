package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.sharing.SharingRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [OthersTasks] as it is now, for Focus and Timeline: the spaces another account shares with this one (where it is a
 * member, not the owner), and the user's choice for those they own. Without [sharing] every space is the user's.
 */
class ObserveOthersTasks(
    private val spaces: SpaceRepository,
    private val sharing: SharingRepository?,
    private val settings: SettingsRepository,
) {
    operator fun invoke(): Flow<OthersTasks> =
        combine(memberOf(), settings.observeSettings().map { it.othersTasks }.distinctUntilChanged(), ::OthersTasks)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun memberOf(): Flow<Set<SpaceId>> {
        val sharing = sharing ?: return flowOf(emptySet())
        return spaces.observeSpaces().map { list -> list.map { it.id } }.distinctUntilChanged().flatMapLatest { ids ->
            if (ids.isEmpty()) flowOf(emptySet())
            else combine(ids.map { id -> sharing.observeSharing(id).map { s -> id.takeIf { s != null && !s.isOwner } } }) { member ->
                member.filterNotNull().toSet()
            }
        }.distinctUntilChanged()
    }
}
