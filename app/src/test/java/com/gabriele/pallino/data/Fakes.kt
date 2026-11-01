package com.gabriele.pallino.data

import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/* Repositories in memory, for ViewModel tests: each keeps its data in a flow the test can set. */

class FakeTaskRepository(tasks: List<Task> = emptyList()) : TaskRepository {
    val tasks = MutableStateFlow(tasks)
    override fun observeTasks() = tasks
    override suspend fun addProposed(proposed: List<com.gabriele.pallino.logic.Proposed>, picked: List<Int>, projectId: ProjectId?) =
        picked.mapNotNull { proposed.getOrNull(it)?.task?.copy(id = TaskId.new(), projectId = projectId) }.also { tasks.value = it + tasks.value }
    // plain changes in memory: the rules (habits, projects following, trash) are AppStore's, tested there
    private fun change(id: TaskId, f: (Task) -> Task) { tasks.value = tasks.value.map { if (it.id == id) f(it) else it } }
    override suspend fun add(task: Task) = task.copy(id = TaskId.new()).also { tasks.value = listOf(it) + tasks.value }
    override suspend fun update(task: Task) = change(task.id) { task }
    override suspend fun toggle(id: TaskId) = change(id) { it.copy(done = !it.done) }
    override suspend fun complete(id: TaskId) = change(id) { it.copy(done = true) }
    override suspend fun completeTree(id: TaskId) { tasks.value = tasks.value.map { if (it.id == id || it.parentId == id) it.copy(done = true) else it } }
    override suspend fun restore(before: List<Task>) { before.forEach { b -> change(b.id) { b } } }
    override suspend fun moveToTomorrow(id: TaskId) = change(id) { it.copy(day = LocalDate.now().plusDays(1)) }
    override suspend fun remindAgain(id: TaskId, at: java.time.LocalDateTime) = change(id) { it.copy(reminders = it.reminders + Reminder.At(at)) }
    override suspend fun setParent(child: TaskId, parent: TaskId?): Boolean { change(child) { it.copy(parentId = parent) }; return true }
    override suspend fun attachToNote(task: TaskId, note: NoteId?) = change(task) { it.copy(noteId = note) }
    override suspend fun delete(id: TaskId): Long? { tasks.value = tasks.value.filterNot { it.id == id }; return 1L }
    override suspend fun deleteTree(id: TaskId): Long? { tasks.value = tasks.value.filterNot { it.id == id || it.parentId == id }; return 1L }
    override suspend fun deleteKeepingSubtasks(id: TaskId): Long? = delete(id)
}

class FakeNoteRepository(notes: List<Note> = emptyList()) : NoteRepository {
    val notes = MutableStateFlow(notes)
    override fun observeNotes() = notes
    private fun change(id: NoteId, f: (Note) -> Note) { notes.value = notes.value.map { if (it.id == id) f(it) else it } }
    override suspend fun add(note: Note) = note.copy(id = NoteId.new()).also { notes.value = listOf(it) + notes.value }
    override suspend fun update(note: Note) = change(note.id) { note }
    override suspend fun commit(id: NoteId) = Unit
    override suspend fun archive(id: NoteId, archived: Boolean) = change(id) { it.copy(archived = archived && !it.isTemplate) }
    override suspend fun delete(id: NoteId): Long? = notes.value.firstOrNull { it.id == id }?.let { notes.value -= it; 1L }
    override suspend fun merge(keepId: NoteId, otherId: NoteId): com.gabriele.pallino.data.notes.MergeResult? = null
    override suspend fun saveAsTemplate(id: NoteId) = notes.value.firstOrNull { it.id == id && !it.isTemplate }?.let { add(it.copy(type = NoteType.Template)) }
    override suspend fun useTemplate(id: NoteId) = notes.value.firstOrNull { it.id == id && it.isTemplate }?.let { add(it.copy(type = NoteType.Note)) }
    override suspend fun toggleTodo(id: NoteId, line: Int) = change(id) { it.copy(body = com.gabriele.pallino.logic.toggleTodoLine(it.body, line)) }
}

class FakeSpaceRepository(spaces: List<Space> = emptyList()) : SpaceRepository {
    val spaces = MutableStateFlow(spaces)
    override fun observeSpaces() = spaces
}

class FakeSettingsRepository(search: SearchPreferences = SearchPreferences()) : SettingsRepository {
    val search = MutableStateFlow(search)
    override fun observeSearchPreferences() = search
    val capturePreferences = MutableStateFlow(com.gabriele.pallino.data.settings.CapturePreferences())
    override fun observeCapturePreferences() = capturePreferences
    override suspend fun setCurrentSpace(space: SpaceId) { capturePreferences.value = capturePreferences.value.copy(currentSpace = space) }
    override suspend fun setMeetingTasks(on: Boolean) { capturePreferences.value = capturePreferences.value.copy(meetingTasks = on) }
    override suspend fun setMeetingMinutes(on: Boolean) { capturePreferences.value = capturePreferences.value.copy(meetingMinutes = on) }
    val tasksPreferences = MutableStateFlow(com.gabriele.pallino.data.settings.TasksPreferences())
    override fun observeTasksPreferences() = tasksPreferences
    override suspend fun showTasksOf(space: SpaceId?) { tasksPreferences.value = tasksPreferences.value.copy(space = space) }
    override suspend fun setTaskFilters(filters: com.gabriele.pallino.logic.TaskFilters) { tasksPreferences.value = tasksPreferences.value.copy(filters = filters) }
    val notesPreferences = MutableStateFlow(com.gabriele.pallino.data.settings.NotesPreferences())
    override fun observeNotesPreferences() = notesPreferences
    override suspend fun showNotesOf(space: SpaceId?) { notesPreferences.value = notesPreferences.value.copy(space = space) }
    override suspend fun setNoteFilters(filters: com.gabriele.pallino.logic.NoteFilters) { notesPreferences.value = notesPreferences.value.copy(filters = filters) }
    override suspend fun recordSearch(query: String) {
        val text = query.trim().takeIf { it.isNotEmpty() } ?: return
        val before = search.value
        search.value = before.copy(recentSearches = (listOf(text) + before.recentSearches.filterNot { it.equals(text, true) }).take(3))
    }
}

class FakeTodayRepository(day: LocalDate = LocalDate.now()) : TodayRepository {
    val today = MutableStateFlow(day)
    override fun observeToday() = today
}
