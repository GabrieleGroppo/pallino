package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.RemovedPerson
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/**
 * The most spaces that can be made, so the dots that pick one stay short. An import, a restore or the trash can bring
 * more back: they keep all their spaces, and nothing is lost; a new one can be made again under the limit.
 */
const val MAX_SPACES = 5

/** The most people the user can add to a space, for now. An import or an Undo can bring more back: nothing is lost. */
const val MAX_PEOPLE = 30

/** The spaces and their people. */
interface SpaceRepository {
    /** The spaces in their order; emits again after every change. */
    fun observeSpaces(): Flow<List<Space>>

    /** The spaces as they are now, once. */
    suspend fun getSpaces(): List<Space>

    /** Adds a space at the end, unless there are already [MAX_SPACES]; a name already in use gets a number ("New space 2"). */
    suspend fun add(name: String, palette: Int): AddSpaceResult

    /** Saves a change to a space; a name that is empty or another space's isn't taken (false, the old one stays). */
    suspend fun update(space: Space): Boolean

    /** Moves the space at position [from] to [to]. */
    suspend fun move(from: Int, to: Int)

    /**
     * Removes space [id] into the trash: what is in it moves to [moveTo], or goes with it when null. The last space
     * can't go, nor one another account shares here (it is left: SharingRepository.leave). Returns the trash entry, or
     * null when it didn't go.
     */
    suspend fun delete(id: SpaceId, moveTo: SpaceId?): Long?

    /** Adds a person to a space; false if the name is empty, someone there has it or there are already [MAX_PEOPLE]. */
    suspend fun addPerson(space: SpaceId, name: String, role: String = ""): Boolean

    /** Renames a person (their tasks follow) and changes their role; false if another person has the name. */
    suspend fun editPerson(space: SpaceId, old: String, name: String, role: String): Boolean

    /** Takes a person out of a space; their tasks stay, assigned to nobody. Returns what [restorePerson] needs. */
    suspend fun removePerson(space: SpaceId, name: String): RemovedPerson?

    suspend fun restorePerson(removed: RemovedPerson)
}
