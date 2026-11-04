package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.spaces.SpaceConflictRepository
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** [SpaceConflictRepository] on the [RoomStore]. A merge is a deletion that moves the content: the sync sends it as one. */
class RoomSpaceConflictRepository(private val data: RoomStore) : SpaceConflictRepository {
    override fun observeConflicts(): Flow<List<SpaceNameConflict>> =
        combine(data.observeMeta(SPACE_CONFLICTS), data.observe { spaces.toList() }) { raw, spaces ->
            val names = spaces.associate { it.id to it.name }
            readConflicts(raw).filter { names[it.kept] == it.keptName && names[it.renamed] == it.renamedName }
        }.distinctUntilChanged()

    override suspend fun keepBoth(conflict: SpaceNameConflict) = data.editWithSync { _, dao ->
        saveConflicts(dao, readConflicts(dao.meta(SPACE_CONFLICTS)) - conflict)
    }

    override suspend fun merge(conflict: SpaceNameConflict): Boolean = data.editWithSync { editor, dao ->
        val merged = editor.deleteSpace(conflict.renamed, conflict.kept)
        saveConflicts(dao, readConflicts(dao.meta(SPACE_CONFLICTS)) - conflict)
        merged
    }
}
