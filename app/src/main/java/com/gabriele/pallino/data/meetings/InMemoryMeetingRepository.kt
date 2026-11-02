package com.gabriele.pallino.data.meetings

import com.gabriele.pallino.data.MeetingJob
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** The meetings sent to the (simulated) remote AI: in memory only, as in the offline beta. */
class InMemoryMeetingRepository : MeetingRepository {
    private val jobs = MutableStateFlow(emptyList<MeetingJob>())

    override fun observeJobs(): Flow<List<MeetingJob>> = jobs

    override suspend fun submit(space: SpaceId, heard: Int, pullTasks: Boolean, writeMinutes: Boolean): MeetingJob =
        MeetingJob(UUID.randomUUID().toString(), space, heard, pullTasks, writeMinutes).also { job -> jobs.update { it + job } }

    override suspend fun markReady(id: String) = jobs.update { list -> list.map { if (it.id == id) it.copy(ready = true) else it } }

    override suspend fun dismiss(id: String) = jobs.update { list -> list.filterNot { it.id == id } }
}
