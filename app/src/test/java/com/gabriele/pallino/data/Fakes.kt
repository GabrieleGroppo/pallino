package com.gabriele.pallino.data

import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.transfer.ImportResult
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.trash.TrashRepository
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
    // plain changes in memory: the rules (habits, projects following, trash) are DataEditor's, tested there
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
    override suspend fun dropPastReminders(now: java.time.LocalDateTime) {
        tasks.value = tasks.value.map { t -> t.copy(reminders = t.reminders.filterNot { it is Reminder.At && !it.time.isAfter(now) }) }
    }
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
    private fun change(id: SpaceId, f: (Space) -> Space) { spaces.value = spaces.value.map { if (it.id == id) f(it) else it } }
    private fun taken(name: String, except: SpaceId?) = spaces.value.any { it.id != except && sameSpaceName(it.name, name) }
    override suspend fun add(name: String, palette: Int) = Space(name.trim(), palette).also { spaces.value += it }.id
    override suspend fun update(space: Space): Boolean {
        val ok = space.name.isNotBlank() && !taken(space.name, space.id)
        change(space.id) { old -> space.copy(name = if (ok) space.name.trim() else old.name) }
        return ok
    }
    override suspend fun move(from: Int, to: Int) {
        if (to !in spaces.value.indices) return
        spaces.value = spaces.value.toMutableList().apply { add(to, removeAt(from)) }
    }
    override suspend fun delete(id: SpaceId, moveTo: SpaceId?): Long? {
        if (spaces.value.size <= 1) return null
        spaces.value = spaces.value.filterNot { it.id == id }
        return 1L
    }
    override suspend fun addPerson(space: SpaceId, name: String, role: String): Boolean {
        val s = spaces.value.first { it.id == space }
        if (name.isBlank() || s.people.any { it.name.equals(name.trim(), true) }) return false
        change(space) { it.copy(people = it.people + Person(name.trim(), role)) }
        return true
    }
    override suspend fun editPerson(space: SpaceId, old: String, name: String, role: String): Boolean {
        val s = spaces.value.first { it.id == space }
        if (s.people.any { it.name != old && it.name.equals(name.trim(), true) }) return false
        change(space) { sp -> sp.copy(people = sp.people.map { if (it.name == old) Person(name.trim(), role) else it }) }
        return true
    }
    override suspend fun removePerson(space: SpaceId, name: String): RemovedPerson? {
        val s = spaces.value.first { it.id == space }
        val at = s.people.indexOfFirst { it.name == name }.takeIf { it >= 0 } ?: return null
        change(space) { it.copy(people = it.people.filterNot { p -> p.name == name }) }
        return RemovedPerson(space, s.people[at], at, emptyList())
    }
    override suspend fun restorePerson(removed: RemovedPerson) =
        change(removed.space) { it.copy(people = it.people.toMutableList().apply { add(removed.at.coerceAtMost(size), removed.person) }) }
}

class FakeProjectRepository(projects: List<Project> = emptyList()) : ProjectRepository {
    val projects = MutableStateFlow(projects)
    override fun observeProjects() = projects
    override suspend fun resolve(space: SpaceId, token: String) = add(space, com.gabriele.pallino.logic.projectNameFrom(token))
    override suspend fun add(space: SpaceId, name: String) =
        projects.value.firstOrNull { it.space == space && sameProjectName(it.name, name) }
            ?: Project(ProjectId.new(), space, name.trim()).also { projects.value += it }
    override suspend fun rename(id: ProjectId, name: String): Boolean {
        projects.value = projects.value.map { if (it.id == id) it.copy(name = name.trim()) else it }
        return true
    }
    override suspend fun delete(id: ProjectId): Long? { projects.value = projects.value.filterNot { it.id == id }; return 1L }
}

class FakePlaceRepository(places: List<Place> = emptyList()) : PlaceRepository {
    val places = MutableStateFlow(places)
    override fun observePlaces() = places
    override suspend fun add(name: String): Boolean {
        if (name.isBlank() || places.value.any { it.name.equals(name.trim(), true) }) return false
        places.value += Place(PlaceId.new(), name.trim())
        return true
    }
    override suspend fun rename(id: PlaceId, name: String) { places.value = places.value.map { if (it.id == id) it.copy(name = name) else it } }
    override suspend fun delete(id: PlaceId) { places.value = places.value.filterNot { it.id == id } }
}

class FakeTrashRepository : TrashRepository {
    val trash = MutableStateFlow(emptyList<Trashed>())
    val restored = mutableListOf<Long>()
    override fun observeTrash() = trash
    override suspend fun restore(id: Long): Boolean { restored += id; return true }
    override suspend fun forget(id: Long) = Unit
    override suspend fun empty() { trash.value = emptyList() }
}

/** Records what was imported, restored or erased. */
class FakeTransferRepository : TransferRepository {
    val imported = mutableListOf<Backup.Contents>()
    val restored = mutableListOf<Backup.Contents>()
    val notes = mutableListOf<Pair<SpaceId, List<ImportedNote>>>()
    var erased = false
    override suspend fun exportBackup() = "{}"
    override suspend fun importBackup(contents: Backup.Contents): ImportResult {
        imported += contents
        return ImportResult(contents.tasks.size, contents.notes.size)
    }
    override suspend fun restoreBackup(contents: Backup.Contents) { restored += contents }
    override suspend fun importNotes(notes: List<ImportedNote>, space: SpaceId): Int { this.notes += space to notes; return notes.size }
    override suspend fun eraseAll() { erased = true }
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
    val settings = MutableStateFlow(com.gabriele.pallino.data.settings.AppSettings())
    override fun observeSettings() = settings
    /** The space [applyOpeningSpace] picks, as the schedules would. */
    var openingSpace: SpaceId? = null
    override suspend fun applyOpeningSpace(task: TaskId?): SpaceId? = openingSpace
    override suspend fun alignOverviewsOnAdd() = Unit
    override suspend fun updateSettings(change: (com.gabriele.pallino.data.settings.AppSettings) -> com.gabriele.pallino.data.settings.AppSettings) {
        settings.value = change(settings.value)
    }
    override suspend fun recordSearch(query: String) {
        val text = query.trim().takeIf { it.isNotEmpty() } ?: return
        val before = search.value
        search.value = before.copy(recentSearches = (listOf(text) + before.recentSearches.filterNot { it.equals(text, true) }).take(3))
    }
}

class FakeTodayRepository(day: LocalDate = LocalDate.now()) : TodayRepository {
    val today = MutableStateFlow(day)
    override fun observeToday() = today
    override suspend fun refresh(day: LocalDate?) { today.value = day ?: LocalDate.now() }
}
