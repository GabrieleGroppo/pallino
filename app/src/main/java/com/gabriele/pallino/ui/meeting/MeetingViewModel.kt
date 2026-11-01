package com.gabriele.pallino.ui.meeting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.MeetingJob
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.meetings.MeetingRepository
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.minutesMarkdown
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class MeetingUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    val meetings: List<MeetingJob> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

sealed interface MeetingAction {
    /** A recorded meeting handed to the remote AI ([heard] lines of it). */
    data class Submitted(val space: SpaceId, val heard: Int, val pullTasks: Boolean, val writeMinutes: Boolean) : MeetingAction
    data class Discarded(val id: String) : MeetingAction
    /** What came back, saved: the minutes as a note (if asked), the [tasks] kept, attached to it. */
    data class Saved(val id: String, val tasks: List<Task>) : MeetingAction
}

/** Meeting mode: recording a meeting, and saving or discarding what the remote AI sends back. */
class MeetingViewModel(
    private val meetings: MeetingRepository,
    private val notes: NoteRepository,
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    today: TodayRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
) : ViewModel() {
    val uiState: StateFlow<MeetingUiState> = combine(spaces.observeSpaces(), meetings.observeJobs(), today.observeToday()) { s, jobs, day ->
        MeetingUiState(false, s, jobs, day)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MeetingUiState())

    /** Each ends the screen it comes from, so it runs in the app's scope. */
    fun onAction(action: MeetingAction) {
        val s = uiState.value
        appScope.launch {
            when (action) {
                is MeetingAction.Submitted -> {
                    meetings.submit(action.space, action.heard, action.pullTasks, action.writeMinutes)
                    messages.show("Sent. Tasks and minutes will show up in Focus")
                }
                is MeetingAction.Discarded -> {
                    meetings.dismiss(action.id)
                    messages.show("Meeting discarded")
                }
                is MeetingAction.Saved -> {
                    val job = s.meetings.firstOrNull { it.id == action.id } ?: return@launch
                    val script = meetingScriptFor(job.space, s.spaces)
                    val heard = script.lines.take(job.heard)
                    // the minutes become a note, and the tasks are attached to it
                    val note = if (job.writeMinutes) {
                        notes.add(Note(NoteId.new(), job.space, "${script.title} – ${dateLabel(s.today)}", minutesMarkdown(script, heard)))
                    } else null
                    action.tasks.forEach { tasks.add(it.copy(noteId = note?.id)) }
                    meetings.dismiss(job.id)
                    messages.show("Saved " + action.tasks.size + (if (action.tasks.size == 1) " task" else " tasks") + if (job.writeMinutes) " + minutes" else "")
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                MeetingViewModel(container.meetings, container.notes, container.tasks, container.spaces, container.today, container.messages, container.appScope)
            }
        }
    }
}
