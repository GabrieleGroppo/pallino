package com.gabriele.pallino.data

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.capture.CaptureDraftRepository
import kotlinx.coroutines.CompletableDeferred
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.transfer.ImportResult
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.AddSpaceResult
import com.gabriele.pallino.data.spaces.MAX_SPACES
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/* Repositories in memory, for ViewModel tests: each keeps its data in a flow the test can set. */

class FakeCaptureDraftRepository(var draft: CaptureDraft? = null) : CaptureDraftRepository {
    /** Until it completes, a reading waits: the app is still looking for its draft. */
    var ready: CompletableDeferred<Unit>? = null
    var writes = 0

    override suspend fun read(): CaptureDraft? {
        ready?.await()
        return draft
    }

    override suspend fun write(draft: CaptureDraft) {
        writes++
        this.draft = draft
    }

    override suspend fun clear() {
        draft = null
    }
}

class FakeNoteCursorRepository : com.gabriele.pallino.data.notes.NoteCursorRepository {
    val kept = mutableMapOf<NoteId, com.gabriele.pallino.data.notes.NoteCursor>()

    override suspend fun read(note: NoteId) = kept[note]

    override suspend fun write(note: NoteId, cursor: com.gabriele.pallino.data.notes.NoteCursor) {
        kept[note] = cursor
    }
}

class FakeNoteModeRepository : com.gabriele.pallino.data.notes.NoteModeRepository {
    val kept = mutableMapOf<NoteId, com.gabriele.pallino.data.notes.NoteMode>()

    override suspend fun read(note: NoteId) = kept[note]

    override suspend fun write(note: NoteId, mode: com.gabriele.pallino.data.notes.NoteMode) {
        kept[note] = mode
    }
}

class FakeTaskRepository(tasks: List<Task> = emptyList()) : TaskRepository {
    val tasks = MutableStateFlow(tasks)
    override fun observeTasks() = tasks
    override suspend fun getTasks() = tasks.value
    override suspend fun getTask(id: TaskId) = tasks.value.firstOrNull { it.id == id }
    override suspend fun addProposed(proposed: List<com.gabriele.pallino.logic.Proposed>, picked: List<Int>, projectId: ProjectId?, source: Note?) =
        picked.mapNotNull(proposed::getOrNull).map { p ->
            // a change keeps its task; the rest are new
            if (p.replaces != null) p.task.also { t -> change(t.id) { t } }
            else p.task.copy(id = TaskId.new(), projectId = projectId).also { tasks.value = listOf(it) + tasks.value }
        }
    // plain changes in memory: the rules (habits, projects following, trash) are DataEditor's, tested there
    private fun change(id: TaskId, f: (Task) -> Task) { tasks.value = tasks.value.map { if (it.id == id) f(it) else it } }
    override suspend fun add(task: Task) = task.copy(id = TaskId.new()).also { tasks.value = listOf(it) + tasks.value }
    override suspend fun update(task: Task) = change(task.id) { task }
    override suspend fun toggle(id: TaskId) = change(id) { it.copy(done = !it.done) }
    override suspend fun complete(id: TaskId) = change(id) { it.copy(done = true) }
    override suspend fun completeTree(id: TaskId) { tasks.value = tasks.value.map { if (it.id == id || it.parentId == id) it.copy(done = true) else it } }
    override suspend fun restore(before: List<Task>) { before.forEach { b -> change(b.id) { b } } }
    override suspend fun setStarted(id: TaskId, started: Boolean) = change(id) { if (it.done) it else it.copy(started = started) }
    override suspend fun moveToTomorrow(id: TaskId) = change(id) { it.copy(day = LocalDate.now().plusDays(1), started = false) }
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
    override suspend fun getNotes() = notes.value
    override fun observeNoteHeaders() = notes.map { all -> all.map { com.gabriele.pallino.logic.notes.noteHeader(it) } }
    override fun observeNote(id: NoteId) = notes.map { all -> all.firstOrNull { it.id == id } }.distinctUntilChanged()
    override suspend fun getNote(id: NoteId) = notes.value.firstOrNull { it.id == id }
    override fun observeTemplates() = notes.map { all -> all.filter { it.isTemplate } }.distinctUntilChanged()
    private fun change(id: NoteId, f: (Note) -> Note) { notes.value = notes.value.map { if (it.id == id) f(it) else it } }
    override suspend fun add(note: Note) = note.copy(id = NoteId.new()).also { notes.value = listOf(it) + notes.value }
    override suspend fun update(note: Note) = change(note.id) { com.gabriele.pallino.logic.notes.titleFollowingText(it, note) }
    override suspend fun commit(id: NoteId) = Unit
    override suspend fun archive(id: NoteId, archived: Boolean) = change(id) { it.copy(archived = archived && !it.isTemplate) }
    override suspend fun archive(ids: List<NoteId>, archived: Boolean) = ids.forEach { archive(it, archived) }
    override suspend fun pin(ids: List<NoteId>, pinned: Boolean) = ids.forEach { id -> change(id) { it.copy(pinned = pinned && !it.isTemplate) } }
    override suspend fun delete(id: NoteId): Long? = notes.value.firstOrNull { it.id == id }?.let { notes.value -= it; 1L }
    override suspend fun delete(ids: List<NoteId>): List<Long> = ids.mapNotNull { delete(it) }
    override suspend fun merge(keepId: NoteId, otherId: NoteId): com.gabriele.pallino.data.notes.MergeResult? = null
    override suspend fun saveAsTemplate(id: NoteId) = notes.value.firstOrNull { it.id == id && !it.isTemplate }?.let { add(it.copy(type = NoteType.Template)) }
    override suspend fun useTemplate(id: NoteId) = notes.value.firstOrNull { it.id == id && it.isTemplate }?.let { add(it.copy(type = NoteType.Note)) }
    override suspend fun toggleTodo(id: NoteId, line: Int) = change(id) { it.copy(body = com.gabriele.pallino.logic.notes.tickedTodo(it.body, line)) }
    override suspend fun addTaskBlock(id: NoteId, at: Int, task: TaskId) =
        change(id) { it.copy(body = com.gabriele.pallino.logic.notes.withTaskBlockAt(it.body, at, task, "Task").first) }
}

class FakeSpaceRepository(spaces: List<Space> = emptyList()) : SpaceRepository {
    val spaces = MutableStateFlow(spaces)
    override fun observeSpaces() = spaces
    override suspend fun getSpaces() = spaces.value
    private fun change(id: SpaceId, f: (Space) -> Space) { spaces.value = spaces.value.map { if (it.id == id) f(it) else it } }
    private fun taken(name: String, except: SpaceId?) = spaces.value.any { it.id != except && sameSpaceName(it.name, name) }
    override suspend fun add(name: String, palette: Int) =
        if (spaces.value.size >= MAX_SPACES) AddSpaceResult.Full
        else AddSpaceResult.Added(Space(name.trim(), palette).also { spaces.value += it }.id)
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
        if (name.isBlank() || s.people.any { it.name.equals(name.trim(), true) } || s.people.size >= com.gabriele.pallino.data.spaces.MAX_PEOPLE) return false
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
    override suspend fun getProjects() = projects.value
    override suspend fun resolve(space: SpaceId, token: String) = add(space, com.gabriele.pallino.logic.projectNameFrom(token))
    override suspend fun add(space: SpaceId, name: String): com.gabriele.pallino.data.projects.AddProjectResult {
        val same = projects.value.firstOrNull { it.space == space && sameProjectName(it.name, name) }
        if (same != null) return com.gabriele.pallino.data.projects.AddProjectResult.Added(same)
        if (projects.value.count { it.space == space } >= com.gabriele.pallino.data.projects.MAX_PROJECTS) return com.gabriele.pallino.data.projects.AddProjectResult.Full
        return com.gabriele.pallino.data.projects.AddProjectResult.Added(Project(ProjectId.new(), space, name.trim()).also { projects.value += it })
    }
    override suspend fun rename(id: ProjectId, name: String): Boolean {
        projects.value = projects.value.map { if (it.id == id) it.copy(name = name.trim()) else it }
        return true
    }
    override suspend fun setIcon(id: ProjectId, icon: String): Boolean {
        projects.value = projects.value.map { if (it.id == id) it.copy(icon = icon) else it }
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
    override suspend fun restore(ids: List<Long>): Int { restored += ids; return ids.size }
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
    val tasksPreferences = MutableStateFlow(com.gabriele.pallino.data.settings.TasksPreferences())
    override fun observeTasksPreferences() = tasksPreferences
    override suspend fun setTaskFilters(filters: com.gabriele.pallino.logic.TaskFilters) { tasksPreferences.value = tasksPreferences.value.copy(filters = filters) }
    override suspend fun setTimelineShowAll(enabled: Boolean) {
        tasksPreferences.value = tasksPreferences.value.copy(timelineShowAll = enabled)
    }
    override suspend fun showInOverviews(space: SpaceId?, project: String?, fromTimeline: Boolean) {
        val chosen = project.takeIf { space != null }
        tasksPreferences.value = tasksPreferences.value.let {
            it.copy(space = space, filters = it.filters.copy(project = chosen), timelineShowAll = it.timelineShowAll && !fromTimeline)
        }
        notesPreferences.value = notesPreferences.value.let { it.copy(space = space, filters = it.filters.copy(project = chosen)) }
    }
    val notesPreferences = MutableStateFlow(com.gabriele.pallino.data.settings.NotesPreferences())
    override fun observeNotesPreferences() = notesPreferences
    override suspend fun showSpace(space: SpaceId?, fromTimeline: Boolean) {
        tasksPreferences.value = tasksPreferences.value.let { it.copy(space = space, timelineShowAll = it.timelineShowAll && !fromTimeline) }
        notesPreferences.value = notesPreferences.value.copy(space = space)
    }
    override suspend fun setNoteFilters(filters: com.gabriele.pallino.logic.NoteFilters) { notesPreferences.value = notesPreferences.value.copy(filters = filters) }
    /** The filters of the tab of Notes not shown, as [showNotesTab] keeps them. */
    var otherNotesTab: com.gabriele.pallino.logic.NoteFilters? = null
    override suspend fun showNotesTab(tab: com.gabriele.pallino.logic.NoteKind) {
        val now = notesPreferences.value.filters
        val to = com.gabriele.pallino.logic.notesTab(tab)
        if (com.gabriele.pallino.logic.notesTab(now.kind) == to) return setNoteFilters(now.copy(kind = to))
        val left = otherNotesTab
        otherNotesTab = now.leaving
        setNoteFilters(now.inTab(tab, left))
    }
    override suspend fun setNotesLayout(layout: com.gabriele.pallino.data.settings.NotesLayout) { notesPreferences.value = notesPreferences.value.copy(layout = layout) }
    override suspend fun updateSavedNoteFilters(
        change: (com.gabriele.pallino.data.settings.SavedNoteFilters) -> com.gabriele.pallino.data.settings.SavedNoteFilters,
    ) { notesPreferences.value = notesPreferences.value.let { it.copy(savedFilters = change(it.savedFilters)) } }
    val settings = MutableStateFlow(com.gabriele.pallino.data.settings.AppSettings())
    override fun observeSettings() = settings
    override suspend fun getSettings() = settings.value
    /** The space [openSpaceOf] opens, as a notification's task would. */
    var openingSpace: SpaceId? = null
    override suspend fun openSpaceOf(task: TaskId): SpaceId? = openingSpace
    override suspend fun updateSettings(change: (com.gabriele.pallino.data.settings.AppSettings) -> com.gabriele.pallino.data.settings.AppSettings) {
        settings.value = change(settings.value)
    }
    override suspend fun recordSearch(query: String) {
        val text = query.trim().takeIf { it.isNotEmpty() } ?: return
        val before = search.value
        search.value = before.copy(recentSearches = (listOf(text) + before.recentSearches.filterNot { it.equals(text, true) }).take(3))
    }
}

/**
 * The phone's [calendars] and their [events], once [access] is given; [asked] counts the times access was read again.
 * The events are filtered by calendar and by day as the phone's would be.
 */
class FakeCalendarRepository(
    calendars: List<com.gabriele.pallino.data.calendar.PhoneCalendar> = emptyList(),
    events: List<com.gabriele.pallino.data.calendar.CalendarEvent> = emptyList(),
    access: Boolean = true,
) : com.gabriele.pallino.data.calendar.CalendarRepository {
    val access = MutableStateFlow(access)
    val calendars = MutableStateFlow(calendars)
    val events = MutableStateFlow(events)
    var asked = 0
    /** The days of the last events asked for. */
    var askedDays: Pair<LocalDate, LocalDate>? = null
    override fun observeAccess() = access
    override fun observeCalendars() = kotlinx.coroutines.flow.combine(access, calendars) { a, c -> if (a) c else emptyList() }
    override fun observeEvents(calendars: Set<com.gabriele.pallino.data.calendar.CalendarId>, from: LocalDate, to: LocalDate) =
        kotlinx.coroutines.flow.combine(access, events) { a, e ->
            askedDays = from to to
            if (!a) emptyList() else e.filter { it.calendar in calendars && it.end.isAfter(from.atStartOfDay()) && it.start.isBefore(to.plusDays(1).atStartOfDay()) }
        }
    override fun refresh() { asked++ }
}

/** Today and the time it is, set by the test; [now] starts at noon on [day]. */
class FakeTodayRepository(day: LocalDate = LocalDate.now(), now: java.time.LocalDateTime = day.atTime(12, 0)) : TodayRepository {
    val today = MutableStateFlow(day)
    val now = MutableStateFlow(now)
    override fun observeToday() = today
    override fun observeNow() = now
    override suspend fun refresh(day: LocalDate?) { today.value = day ?: LocalDate.now() }
}

/** A Pallino Cloud with one account at most, [onServer]; [failNext] makes the next call fail. */
class FakeAccountRepository(var onServer: CloudProfile? = null, var password: String = "a passphrase long enough") : AccountRepository {
    val account = MutableStateFlow<CloudAccount>(CloudAccount.SignedOut)
    var failNext: CloudError? = null
    private var server = ""
    override fun observeAccount() = account
    private fun failure(): CloudResult.Failed? = failNext?.let { failNext = null; CloudResult.Failed(it) }
    override suspend fun signIn(server: String, email: String, password: String): CloudResult<CloudProfile> {
        failure()?.let { return it }
        val p = onServer?.takeIf { it.email == email.trim() && password == this.password } ?: return CloudResult.Failed(CloudError.WrongCredentials)
        this.server = server
        account.value = CloudAccount.SignedIn(server, p)
        return CloudResult.Ok(p)
    }
    override suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<CloudProfile> {
        failure()?.let { return it }
        if (onServer?.email == email.trim()) return CloudResult.Failed(CloudError.EmailTaken)
        onServer = CloudProfile(email.trim(), firstName.trim(), lastName.trim())
        this.password = password
        return signIn(server, email, password)
    }
    override suspend fun signOut() { account.value = CloudAccount.SignedOut }
    override suspend fun deleteAccount(password: String): CloudResult<Unit> {
        signedIn()?.let { return it }
        if (password != this.password) return CloudResult.Failed(CloudError.WrongCredentials)
        onServer = null
        account.value = CloudAccount.SignedOut
        return CloudResult.Ok(Unit)
    }
    private fun signedIn(): CloudResult.Failed? =
        failure() ?: if (account.value is CloudAccount.SignedIn) null else CloudResult.Failed(CloudError.SessionEnded)
    override suspend fun fetchProfile(): CloudResult<CloudProfile> {
        signedIn()?.let { return it }
        account.value = CloudAccount.SignedIn(server, onServer!!)
        return CloudResult.Ok(onServer!!)
    }
    override suspend fun updateProfile(firstName: String, lastName: String): CloudResult<CloudProfile> {
        signedIn()?.let { return it }
        onServer = onServer!!.copy(firstName = firstName.trim(), lastName = lastName.trim())
        return fetchProfile()
    }
}

class FakeSpaceConflictRepository(conflicts: List<com.gabriele.pallino.data.spaces.SpaceNameConflict> = emptyList()) :
    com.gabriele.pallino.data.spaces.SpaceConflictRepository {
    val conflicts = MutableStateFlow(conflicts)
    val merged = mutableListOf<com.gabriele.pallino.data.spaces.SpaceNameConflict>()
    var canMerge = true
    override fun observeConflicts() = conflicts
    override suspend fun keepBoth(conflict: com.gabriele.pallino.data.spaces.SpaceNameConflict) { conflicts.value -= conflict }
    override suspend fun merge(conflict: com.gabriele.pallino.data.spaces.SpaceNameConflict): Boolean {
        conflicts.value -= conflict
        if (canMerge) merged += conflict
        return canMerge
    }
}
