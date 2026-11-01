package com.gabriele.pallino.data.meetings.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.MeetingJob
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.meetings.MeetingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [MeetingRepository] on the [AppStore], which keeps the meetings in memory. */
class StoreMeetingRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : MeetingRepository {
    override fun observeJobs(): Flow<List<MeetingJob>> = snapshotFlow { store.meetingJobs.toList() }
    override suspend fun submit(space: SpaceId, heard: Int, pullTasks: Boolean, writeMinutes: Boolean) =
        withContext(main) { store.submitMeeting(space, heard, pullTasks, writeMinutes) }
    override suspend fun markReady(id: String) = withContext(main) { store.markMeetingReady(id) }
    override suspend fun dismiss(id: String) = withContext(main) { store.dismissMeeting(id) }
}
