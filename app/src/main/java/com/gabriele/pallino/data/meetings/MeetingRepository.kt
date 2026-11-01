package com.gabriele.pallino.data.meetings

import com.gabriele.pallino.data.MeetingJob
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** Meetings sent to the remote AI (simulated, in memory) and what comes back. */
interface MeetingRepository {
    fun observeJobs(): Flow<List<MeetingJob>>

    /** Hands a recorded meeting over ([heard] lines of it); it comes back later, ready. */
    suspend fun submit(space: SpaceId, heard: Int, pullTasks: Boolean, writeMinutes: Boolean): MeetingJob

    suspend fun markReady(id: String)

    /** Forgets a meeting: saved, or discarded. */
    suspend fun dismiss(id: String)
}
