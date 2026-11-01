package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.RemovedPerson
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** The spaces and their people. */
interface SpaceRepository {
    /** The spaces in their order; emits again after every change. */
    fun observeSpaces(): Flow<List<Space>>

    /** Adds a space at the end; a name already in use gets a number ("New space 2"). Returns its id. */
    suspend fun add(name: String, palette: Int): SpaceId

    /** Saves a change to a space; a name that is empty or another space's isn't taken (false, the old one stays). */
    suspend fun update(space: Space): Boolean

    /** Moves the space at position [from] to [to]. */
    suspend fun move(from: Int, to: Int)

    /**
     * Removes space [id] into the trash: what is in it moves to [moveTo], or goes with it when null. The last space
     * can't go. Returns the trash entry, or null when it didn't go.
     */
    suspend fun delete(id: SpaceId, moveTo: SpaceId?): Long?

    /** Adds a person to a space; false if the name is empty or someone there has it. */
    suspend fun addPerson(space: SpaceId, name: String, role: String = ""): Boolean

    /** Renames a person (their tasks follow) and changes their role; false if another person has the name. */
    suspend fun editPerson(space: SpaceId, old: String, name: String, role: String): Boolean

    /** Takes a person out of a space; their tasks stay, assigned to nobody. Returns what [restorePerson] needs. */
    suspend fun removePerson(space: SpaceId, name: String): RemovedPerson?

    suspend fun restorePerson(removed: RemovedPerson)
}
