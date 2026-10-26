package com.gabriele.taskapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.gabriele.taskapp.logic.noteTags
import com.gabriele.taskapp.logic.stripTags
import com.gabriele.taskapp.logic.toggleTodoLine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class Space(
    val name: String,
    val main: Color,
    val container: Color,
    val bg: Color,
    val dark: Color,
)

val Spaces = listOf(
    Space("University", Color(0xFF2F5FD0), Color(0xFFDCE6FB), Color(0xFFF4F7FE), Color(0xFF14307A)),
    Space("Personal", Color(0xFFB25400), Color(0xFFFDE5CF), Color(0xFFFFF8F2), Color(0xFF5E2C00)),
    Space("Rotaract", Color(0xFFB3135F), Color(0xFFFADCEA), Color(0xFFFEF6FA), Color(0xFF670A37)),
)

object Ink {
    val Text = Color(0xFF1B1B21)
    val Muted = Color(0xFF4A4A55)
    val Faint = Color(0xFF6B6B76)
    val Line = Color(0xFFECECF1)
    val Chip = Color(0xFFF1F1F5)
    val Neutral = Color(0xFF2A2A33)
    val NeutralContainer = Color(0xFFE6E6EC)
    val SearchBg = Color(0xFFF6F6F9)
    val Toast = Color(0xFF141418)
    val Danger = Color(0xFFB3261E)
}

data class Task(
    val id: Int,
    val space: Int,
    val title: String,
    val desc: String = "",
    /** Days from today. */
    val day: Int,
    val time: String = "",
    /** Days from today, or null when there is no deadline. */
    val deadline: Int? = null,
    /** 1 (urgent) to 4 (none). */
    val prio: Int = 4,
    val tags: List<String> = emptyList(),
    /** Initial of the assignee; "G" is the user. */
    val who: String = "",
    val location: String = "",
    val done: Boolean = false,
    /** The note this task belongs to. The link goes one way: the note's text knows nothing about it. */
    val noteId: String? = null,
    /** The task this is a subtask of; subtasks can have subtasks. A missing parent just makes it top-level. */
    val parentId: Int? = null,
)

/** A note: a title, a Markdown body and its tags (kept apart from the text). [id] is a UUID. */
data class Note(
    val id: String,
    val space: Int,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
)

/** A note read back from an exported Markdown file. */
data class ImportedNote(val title: String, val tags: List<String>, val tasks: List<String>, val body: String)

/** A recorded meeting waiting for the remote AI to pull out its tasks and minutes. */
data class MeetingJob(
    val id: String,
    val space: Int,
    /** How many lines of the (sample) transcript were recorded. */
    val heard: Int,
    val pullTasks: Boolean,
    val writeMinutes: Boolean,
    val ready: Boolean = false,
)

val People = mapOf("G" to "you", "L" to "Luca", "M" to "Marta")

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun dateLabel(offset: Int): String = LocalDate.now().plusDays(offset.toLong()).format(dayFormat)

fun dayLabel(offset: Int): String = when {
    offset < 0 -> "Overdue"
    offset == 0 -> "Today"
    offset == 1 -> "Tomorrow"
    else -> dateLabel(offset)
}

/** Where the store keeps its data between launches (SQLite on the phone, nothing in previews). */
interface Persistence {
    /** null until something has been saved, so first launch knows to seed the demo data. */
    fun loadTasks(): List<Task>?
    fun loadNotes(): List<Note>?
    fun saveTasks(tasks: List<Task>)
    fun saveNotes(notes: List<Note>)
    fun getSetting(key: String): String?
    fun setSetting(key: String, value: String)
    /** Every saved preference, for backups. */
    fun allSettings(): Map<String, String>
    /** Forgets every preference (and the user), for "Erase data". */
    fun clearSettings()
}

// Fixed ids for the demo notes, so demo tasks can point at them.
const val NOTE_THESIS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a01"
const val NOTE_DINNER = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a02"
const val NOTE_PASSPORT = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a03"
const val NOTE_ALGO = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a04"
const val NOTE_SPONSORS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a05"
const val NOTE_GIFTS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a06"
const val NOTE_DINNER_IDEAS = "6f1c2b9e-3a4d-4e1f-9b7a-1d2c3e4f5a07"

fun demoTasks() = listOf(
    Task(1, 0, "Submit Machine Learning assignment", "Report + notebook, PDF only", 0, "9:00 PM", deadline = 2, prio = 1, tags = listOf("ml")),
    Task(2, 2, "Finalize charity dinner menu", "Confirm vegetarian options with the caterer", 0, "6:00 PM", prio = 1, tags = listOf("dinner"), who = "L", noteId = NOTE_DINNER),
    Task(3, 1, "Call the dentist", day = 0, time = "5:30 PM", prio = 3),
    Task(4, 0, "Study for Algorithms midterm", "Chapters 4–7 and past papers", 1, "10:00 AM", deadline = 3, prio = 2, tags = listOf("exam"), noteId = NOTE_ALGO),
    Task(5, 2, "Send sponsor reminder emails", day = 1, prio = 2, tags = listOf("sponsors"), who = "G", noteId = NOTE_SPONSORS),
    Task(6, 1, "Renew passport", "Book a slot online, bring two photos", 4, prio = 2, tags = listOf("admin"), noteId = NOTE_PASSPORT),
    Task(7, 0, "Email Prof. Rossi about thesis topic", day = 4, prio = 3, tags = listOf("thesis"), noteId = NOTE_THESIS),
    Task(8, 1, "Buy a birthday gift for Marta", day = 5, noteId = NOTE_GIFTS),
    Task(9, 2, "Book venue for club meeting", day = 7, tags = listOf("meetings"), who = "M"),
    Task(10, 0, "Ask Prof. Rossi about datasets", day = 2, prio = 3, noteId = NOTE_THESIS),
    // subtasks: they take the parent's tags; one goes a level deeper
    Task(11, 0, "Chapters 4–5", day = 0, tags = listOf("exam"), done = true, parentId = 4),
    Task(12, 0, "Chapters 6–7", day = 0, tags = listOf("exam"), parentId = 4),
    Task(13, 0, "Past papers 2022–2024", day = 1, prio = 2, tags = listOf("exam"), parentId = 4),
    Task(14, 2, "Choose the vegetarian main", day = 0, tags = listOf("dinner"), parentId = 2),
    Task(15, 2, "Confirm the dessert", day = 0, tags = listOf("dinner"), parentId = 2),
    Task(16, 2, "Ask Luca for the tiramisù recipe", day = 0, tags = listOf("dinner"), who = "L", parentId = 15),
)

fun demoNotes() = listOf(
    Note(NOTE_THESIS, 0, "Thesis ideas", "- Federated learning on edge devices\n- Privacy budget ==trade-offs==\n- [ ] Ask Prof. Rossi about datasets",
        pinned = true, tags = listOf("thesis", "research")),
    Note(NOTE_DINNER, 2, "Charity dinner – menu", "- [x] Taste the starters with the caterer\n- [ ] Choose the vegetarian main\n\nDessert: **tiramisù** or fruit",
        pinned = true, tags = listOf("dinner")),
    Note(NOTE_PASSPORT, 1, "Passport renewal", "Book the slot online. Bring ==two photos== and the old passport."),
    Note(NOTE_ALGO, 0, "Algorithms – midterm topics", "1. Greedy and dynamic programming\n2. Shortest paths\n3. Max flow", tags = listOf("exam")),
    Note(NOTE_SPONSORS, 2, "Sponsors to contact", "- Bakery near the station\n- Bookshop on the main square\n- University bar", tags = listOf("sponsors", "dinner")),
    Note(NOTE_GIFTS, 1, "Gift ideas for Marta", "- Film camera\n- Cooking class"),
    // close to "Charity dinner – menu", to show merging similar notes
    Note(NOTE_DINNER_IDEAS, 2, "Dinner menu ideas", "- Vegetarian main: mushroom risotto\n- [ ] Choose the vegetarian main\n- Dessert: tiramisù\n- Ask the caterer for a tasting", tags = listOf("dinner")),
)

fun newNoteId(): String = UUID.randomUUID().toString()

/**
 * The app's state. Lists live in memory for Compose; every change is written through [persistence]
 * (SQLite on the phone), so tasks and notes survive closing the app.
 */
class AppStore(private val persistence: Persistence? = null) {
    val tasks = mutableStateListOf<Task>()
    val notes = mutableStateListOf<Note>()

    /** Meetings sent to the remote AI (simulated in the prototype); kept in memory only. */
    val meetingJobs = mutableStateListOf<MeetingJob>()

    private var spaceState by mutableIntStateOf(0)
    private var toolbarTopState by mutableStateOf(false)
    private var firstNameState by mutableStateOf("")
    private var lastNameState by mutableStateOf("")
    private var showTaskTilesState by mutableStateOf(true)
    private var cloudState by mutableStateOf(true)
    private var meetingTasksState by mutableStateOf(true)
    private var meetingMinutesState by mutableStateOf(true)

    /** Space currently shown on Capture; shared so Tasks opens on the same colour. */
    var space: Int
        get() = spaceState
        set(v) {
            spaceState = v
            persistence?.setSetting("space", v.toString())
        }

    /** Keyboard toolbar variant for tasks: A = one scrollable row, B = tiles on top. */
    var toolbarTop: Boolean
        get() = toolbarTopState
        set(v) {
            toolbarTopState = v
            persistence?.setSetting("toolbarTop", v.toString())
        }

    /** The Date / Priority / Deadline… tiles under the task field on Add. */
    var showTaskTiles: Boolean
        get() = showTaskTilesState
        set(v) {
            showTaskTilesState = v
            persistence?.setSetting("taskTiles", v.toString())
        }

    var firstName: String
        get() = firstNameState
        set(v) {
            firstNameState = v
            persistence?.setSetting("user_first", v)
        }

    var lastName: String
        get() = lastNameState
        set(v) {
            lastNameState = v
            persistence?.setSetting("user_last", v)
        }

    /** The user is set up once they have a name; until then the app shows the welcome screen. */
    val hasUser: Boolean get() = firstNameState.isNotBlank()

    /** "G" for Gabriele: the avatar on Capture and in Profile. */
    val initials: String get() = (firstNameState.take(1) + lastNameState.take(1)).uppercase().ifEmpty { "?" }

    /** A name typed before 0.9 (one field), offered on the welcome screen. */
    val legacyName: String? get() = persistence?.getSetting("profileName")

    /** Meeting mode options: pull out tasks, write the minutes. */
    var meetingTasks: Boolean
        get() = meetingTasksState
        set(v) {
            meetingTasksState = v
            persistence?.setSetting("meetingTasks", v.toString())
        }

    var meetingMinutes: Boolean
        get() = meetingMinutesState
        set(v) {
            meetingMinutesState = v
            persistence?.setSetting("meetingMinutes", v.toString())
        }

    /**
     * Whether a Pallino Cloud account is connected. The remote AI (meetings) needs it; without it the app
     * stays fully offline and Meeting mode is hidden. Simulated in the prototype.
     */
    var cloudConnected: Boolean
        get() = cloudState
        set(v) {
            cloudState = v
            persistence?.setSetting("cloud", v.toString())
        }

    private var nextId = 100

    /**
     * Tasks or notes the user made before having a name (an install older than 0.9): the welcome screen keeps
     * them instead of offering the sample data.
     */
    val hasOwnData: Boolean get() = !startedFromDemo && (tasks.isNotEmpty() || notes.isNotEmpty())
    private var startedFromDemo = false

    init {
        val savedTasks = persistence?.loadTasks()
        val savedNotes = persistence?.loadNotes()
        startedFromDemo = savedTasks == null && savedNotes == null
        tasks.addAll(savedTasks ?: demoTasks())
        notes.addAll(savedNotes ?: demoNotes())
        if (savedTasks == null) saveTasks()
        if (savedNotes == null) saveNotes()
        loadSettings()
        nextId = maxOf(100, (tasks.maxOfOrNull { it.id } ?: 0) + 1)
    }

    /** Reads every preference from the database (defaults where none is saved). */
    private fun loadSettings(get: (String) -> String? = { persistence?.getSetting(it) }) {
        spaceState = get("space")?.toIntOrNull()?.takeIf { it in Spaces.indices } ?: 0
        toolbarTopState = get("toolbarTop") == "true"
        firstNameState = get("user_first").orEmpty()
        lastNameState = get("user_last").orEmpty()
        showTaskTilesState = get("taskTiles") != "false"
        cloudState = get("cloud") != "false"
        meetingTasksState = get("meetingTasks") != "false"
        meetingMinutesState = get("meetingMinutes") != "false"
    }

    /**
     * First launch (or after Erase data): who the user is, and what to start with — the sample data, nothing,
     * or (null) whatever is already there.
     */
    fun completeOnboarding(first: String, last: String, withDemo: Boolean?) {
        when (withDemo) {
            true -> resetDemo()
            false -> {
                tasks.clear()
                notes.clear()
                meetingJobs.clear()
                saveTasks()
                saveNotes()
                nextId = 100
            }
            null -> Unit
        }
        startedFromDemo = false
        firstName = first.trim()
        lastName = last.trim()
    }

    /** Deletes every task, note and preference on this phone; the welcome screen comes back. */
    fun eraseAll() {
        tasks.clear()
        notes.clear()
        meetingJobs.clear()
        saveTasks()
        saveNotes()
        persistence?.clearSettings()
        loadSettings { null }
        startedFromDemo = false
        nextId = 100
    }

    /** Every preference, for a backup. */
    fun settingsSnapshot(): Map<String, String> = persistence?.allSettings() ?: buildMap {
        put("space", spaceState.toString())
        put("toolbarTop", toolbarTopState.toString())
        put("user_first", firstNameState)
        put("user_last", lastNameState)
        put("taskTiles", showTaskTilesState.toString())
        put("cloud", cloudState.toString())
        put("meetingTasks", meetingTasksState.toString())
        put("meetingMinutes", meetingMinutesState.toString())
    }

    /** Replaces everything with a backup. */
    fun replaceAll(newTasks: List<Task>, newNotes: List<Note>, settings: Map<String, String>) {
        tasks.clear()
        tasks.addAll(newTasks)
        notes.clear()
        notes.addAll(newNotes)
        meetingJobs.clear()
        saveTasks()
        saveNotes()
        persistence?.clearSettings()
        settings.forEach { (k, v) -> persistence?.setSetting(k, v) }
        loadSettings { settings[it] }
        startedFromDemo = false
        nextId = maxOf(100, (tasks.maxOfOrNull { it.id } ?: 0) + 1)
    }

    /**
     * Adds notes read from Markdown files to [space] (the files don't say which space they're from). The tasks
     * listed in their front matter are linked when a task with that title exists in the space, otherwise created.
     */
    fun importNotes(imported: List<ImportedNote>, space: Int): Int {
        imported.forEach { m ->
            val n = addNote(Note("", space, m.title, m.body, tags = m.tags))
            m.tasks.forEach { title ->
                val i = tasks.indexOfFirst { it.space == space && it.title.equals(title, true) && it.noteId == null }
                if (i >= 0) tasks[i] = tasks[i].copy(noteId = n.id) else tasks.add(0, Task(nextId++, space, title, day = 0, noteId = n.id))
            }
        }
        saveTasks()
        return imported.size
    }

    private fun saveTasks() = persistence?.saveTasks(tasks.toList())
    private fun saveNotes() = persistence?.saveNotes(notes.toList())

    /** Puts the demo data back, for showing the prototype to someone new. */
    fun resetDemo() {
        tasks.clear()
        tasks.addAll(demoTasks())
        notes.clear()
        notes.addAll(demoNotes())
        meetingJobs.clear()
        saveTasks()
        saveNotes()
        nextId = 100
    }

    /** Adds a task and returns it with its new id. */
    fun addTask(task: Task): Task {
        val t = task.copy(id = nextId++)
        tasks.add(0, t)
        saveTasks()
        return t
    }

    /** Adds a note (with a fresh UUID) and moves its #tags under it. */
    fun addNote(note: Note): Note {
        val n = note.copy(id = newNoteId())
        notes.add(0, n)
        commitNote(n.id)
        return notes.first { it.id == n.id }
    }

    /**
     * Folds note [otherId] into [keepId] (see [mergeNotes]); the other note's tasks move to the kept one and the
     * other note is removed. Returns the kept note.
     */
    fun mergeNotes(keepId: String, otherId: String): Note? {
        val keep = note(keepId) ?: return null
        val other = note(otherId) ?: return null
        updateNote(com.gabriele.taskapp.logic.mergeNotes(keep, other))
        tasks.forEachIndexed { i, t -> if (t.noteId == otherId) tasks[i] = t.copy(noteId = keepId) }
        saveTasks()
        notes.removeAll { it.id == otherId }
        saveNotes()
        return note(keepId)
    }

    /** Settles a note after it has been written or edited: #tags in the title or text move to [Note.tags]. */
    fun commitNote(id: String) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = notes[i]
        val tags = (n.tags + noteTags(n.title + " " + n.body)).distinctBy { it.lowercase() }
        val title = stripTags(n.title).ifBlank { n.title.trim() }
        notes[i] = n.copy(title = title, body = stripTags(n.body), tags = tags)
        saveNotes()
    }

    fun note(id: String?): Note? = id?.let { nid -> notes.firstOrNull { it.id == nid } }

    /** The note a task belongs to, if it still exists. */
    fun noteForTask(taskId: Int): Note? = note(tasks.firstOrNull { it.id == taskId }?.noteId)

    fun tasksForNote(noteId: String): List<Task> = tasks.filter { it.noteId == noteId }

    /** Attaches a task to a note, or detaches it with null. */
    fun attachTask(taskId: Int, noteId: String?) {
        val i = tasks.indexOfFirst { it.id == taskId }
        if (i < 0) return
        tasks[i] = tasks[i].copy(noteId = noteId)
        saveTasks()
    }

    /** Ticks a to-do in a note's text; to-dos and tasks are independent. */
    fun toggleTodo(noteId: String, line: Int) {
        val n = note(noteId) ?: return
        updateNote(n.copy(body = toggleTodoLine(n.body, line)))
    }

    fun updateNote(note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        if (i >= 0) notes[i] = note
        saveNotes()
    }

    /** Deletes a note; its tasks stay, without the link. */
    fun deleteNote(id: String) {
        notes.removeAll { it.id == id }
        var changed = false
        tasks.forEachIndexed { i, t ->
            if (t.noteId == id) {
                tasks[i] = t.copy(noteId = null)
                changed = true
            }
        }
        saveNotes()
        if (changed) saveTasks()
    }

    fun updateTask(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) tasks[i] = task
        saveTasks()
    }

    /** Removes a task and returns where it was, so it can be put back. */
    fun removeTask(id: Int): Int {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks.removeAt(i)
        saveTasks()
        return i
    }

    fun restoreTask(task: Task, index: Int) {
        tasks.add(index.coerceIn(0, tasks.size), task)
        saveTasks()
    }

    fun toggleTask(id: Int) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        tasks[i] = tasks[i].copy(done = !tasks[i].done)
        saveTasks()
    }

    // ---------------------------------------------------------------- subtasks

    fun task(id: Int?): Task? = id?.let { tid -> tasks.firstOrNull { it.id == tid } }

    /** Direct subtasks, in list order. */
    fun children(id: Int): List<Task> = tasks.filter { it.parentId == id }

    /** Every task below [id], at any depth (safe against loops in the data). */
    fun descendants(id: Int): List<Task> {
        val out = mutableListOf<Task>()
        val seen = mutableSetOf(id)
        var level = children(id)
        while (level.isNotEmpty()) {
            val fresh = level.filter { seen.add(it.id) }
            out += fresh
            level = fresh.flatMap { children(it.id) }
        }
        return out
    }

    /** (done, total) over all the subtasks below [id]. */
    fun progress(id: Int): Pair<Int, Int> = descendants(id).let { d -> d.count { it.done } to d.size }

    /** The parents of [id], top-level first. */
    fun ancestors(id: Int): List<Task> {
        val out = mutableListOf<Task>()
        val seen = mutableSetOf(id)
        var p = task(task(id)?.parentId)
        while (p != null && seen.add(p.id)) {
            out.add(0, p)
            p = task(p.parentId)
        }
        return out
    }

    /**
     * Adds [sub] under [parentId]. The only thing it inherits is the parent's tags (on top of its own);
     * its space starts as the parent's because a task has to live somewhere.
     */
    fun addSubtask(parentId: Int, sub: Task): Task? {
        val parent = task(parentId) ?: return null
        return addTask(sub.copy(parentId = parentId, space = parent.space, tags = (parent.tags + sub.tags).distinctBy { it.lowercase() }))
    }

    /** Ticks a task and everything below it. */
    fun completeTree(id: Int) {
        val ids = (descendants(id).map { it.id } + id).toSet()
        tasks.forEachIndexed { i, t -> if (t.id in ids && !t.done) tasks[i] = t.copy(done = true) }
        saveTasks()
    }

    /** Deletes a task with all its subtasks. */
    fun deleteTree(id: Int) {
        val ids = (descendants(id).map { it.id } + id).toSet()
        tasks.removeAll { it.id in ids }
        saveTasks()
    }

    /** Deletes a task but keeps its subtasks, moving them up one level. */
    fun deleteKeepingSubtasks(id: Int) {
        val t = task(id) ?: return
        tasks.forEachIndexed { i, c -> if (c.parentId == id) tasks[i] = c.copy(parentId = t.parentId) }
        tasks.removeAll { it.id == id }
        saveTasks()
    }

    /** Hands a recorded meeting to the remote AI; it comes back later as a [MeetingJob] that is [MeetingJob.ready]. */
    fun submitMeeting(space: Int, heard: Int, pullTasks: Boolean, writeMinutes: Boolean): MeetingJob {
        val job = MeetingJob(UUID.randomUUID().toString(), space, heard, pullTasks, writeMinutes)
        meetingJobs.add(job)
        return job
    }

    fun markMeetingReady(id: String) {
        val i = meetingJobs.indexOfFirst { it.id == id }
        if (i >= 0) meetingJobs[i] = meetingJobs[i].copy(ready = true)
    }

    fun dismissMeeting(id: String) {
        meetingJobs.removeAll { it.id == id }
    }
}
