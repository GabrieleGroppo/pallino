package com.gabriele.taskapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.gabriele.taskapp.logic.TaskParse
import com.gabriele.taskapp.logic.linkedTaskIds
import com.gabriele.taskapp.logic.noteTags
import com.gabriele.taskapp.logic.plainText
import com.gabriele.taskapp.logic.setLinkedTodo
import com.gabriele.taskapp.logic.splitLink
import com.gabriele.taskapp.logic.stripTags
import com.gabriele.taskapp.logic.todoLines
import com.gabriele.taskapp.logic.toggleTodoLine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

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
)

/**
 * A note: a title, a Markdown body, its tags (kept apart from the text) and the tasks its to-dos became.
 * In the body each linked to-do ends with "^" + the task id; [taskIds] keeps the link even if that line is removed.
 */
data class Note(
    val id: Int,
    val space: Int,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val taskIds: List<Int> = emptyList(),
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
}

fun demoTasks() = listOf(
    Task(1, 0, "Submit Machine Learning assignment", "Report + notebook, PDF only", 0, "9:00 PM", deadline = 2, prio = 1, tags = listOf("ml")),
    Task(2, 2, "Finalize charity dinner menu", "Confirm vegetarian options with the caterer", 0, "6:00 PM", prio = 1, tags = listOf("dinner"), who = "L"),
    Task(3, 1, "Call the dentist", day = 0, time = "5:30 PM", prio = 3),
    Task(4, 0, "Study for Algorithms midterm", "Chapters 4–7 and past papers", 1, "10:00 AM", deadline = 3, prio = 2, tags = listOf("exam")),
    Task(5, 2, "Send sponsor reminder emails", day = 1, prio = 2, tags = listOf("sponsors"), who = "G"),
    Task(6, 1, "Renew passport", "Book a slot online, bring two photos", 4, prio = 2, tags = listOf("admin")),
    Task(7, 0, "Email Prof. Rossi about thesis topic", day = 4, prio = 3, tags = listOf("thesis")),
    Task(8, 1, "Buy a birthday gift for Marta", day = 5),
    Task(9, 2, "Book venue for club meeting", day = 7, tags = listOf("meetings"), who = "M"),
    // these three come from to-dos in the demo notes
    Task(10, 0, "Ask Prof. Rossi about datasets", day = 2, prio = 3),
    Task(11, 2, "Choose the vegetarian main", day = 1, prio = 2),
    Task(12, 2, "Taste the starters with the caterer", day = 0, done = true),
)

fun demoNotes() = listOf(
    Note(1, 0, "Thesis ideas", "- Federated learning on edge devices\n- Privacy budget ==trade-offs==\n- [ ] Ask Prof. Rossi about datasets ^10",
        pinned = true, tags = listOf("thesis", "research"), taskIds = listOf(10)),
    Note(2, 2, "Charity dinner – menu", "- [x] Taste the starters with the caterer ^12\n- [ ] Choose the vegetarian main ^11\n\nDessert: **tiramisù** or fruit",
        pinned = true, tags = listOf("dinner"), taskIds = listOf(12, 11)),
    Note(3, 1, "Passport renewal", "Book the slot online. Bring ==two photos== and the old passport."),
    Note(4, 0, "Algorithms – midterm topics", "1. Greedy and dynamic programming\n2. Shortest paths\n3. Max flow", tags = listOf("exam")),
    Note(5, 2, "Sponsors to contact", "- Bakery near the station\n- Bookshop on the main square\n- University bar", tags = listOf("sponsors", "dinner")),
    Note(6, 1, "Gift ideas for Marta", "- Film camera\n- Cooking class"),
)

/**
 * The app's state. Lists live in memory for Compose; every change is written through [persistence]
 * (SQLite on the phone), so tasks and notes survive closing the app. No backend.
 */
class AppStore(private val persistence: Persistence? = null) {
    val tasks = mutableStateListOf<Task>()
    val notes = mutableStateListOf<Note>()

    private var spaceState by mutableIntStateOf(0)
    private var toolbarTopState by mutableStateOf(false)
    private var profileNameState by mutableStateOf("Gabriele")
    private var showTaskTilesState by mutableStateOf(true)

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

    var profileName: String
        get() = profileNameState
        set(v) {
            profileNameState = v
            persistence?.setSetting("profileName", v)
        }

    private var nextId = 100

    init {
        val savedTasks = persistence?.loadTasks()
        val savedNotes = persistence?.loadNotes()
        tasks.addAll(savedTasks ?: demoTasks())
        notes.addAll(savedNotes ?: demoNotes())
        if (savedTasks == null) saveTasks()
        if (savedNotes == null) saveNotes()
        persistence?.getSetting("space")?.toIntOrNull()?.let { if (it in Spaces.indices) spaceState = it }
        persistence?.getSetting("toolbarTop")?.let { toolbarTopState = it == "true" }
        persistence?.getSetting("profileName")?.let { profileNameState = it }
        persistence?.getSetting("taskTiles")?.let { showTaskTilesState = it == "true" }
        nextId = maxOf(100, (tasks.map { it.id } + notes.map { it.id }).maxOrNull()?.plus(1) ?: 0)
    }

    private fun saveTasks() = persistence?.saveTasks(tasks.toList())
    private fun saveNotes() = persistence?.saveNotes(notes.toList())

    /** Puts the demo data back, for showing the prototype to someone new. */
    fun resetDemo() {
        tasks.clear()
        tasks.addAll(demoTasks())
        notes.clear()
        notes.addAll(demoNotes())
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

    /** Adds a note; its #tags move under it and its to-dos become linked tasks. */
    fun addNote(note: Note): Note {
        val n = note.copy(id = nextId++)
        notes.add(0, n)
        commitNote(n.id)
        return notes.first { it.id == n.id }
    }

    /**
     * Settles a note after it has been written or edited:
     * - #tags in the title or text move to [Note.tags];
     * - every to-do without a link becomes a task in the note's space (with the task language: "tomorrow p1")
     *   and gets "^id" at the end of its line; linked to-dos keep their task's title and tick in step;
     *   a to-do whose task was deleted stays a plain to-do.
     */
    fun commitNote(id: Int) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = notes[i]
        val tags = (n.tags + noteTags(n.title + " " + n.body)).distinctBy { it.lowercase() }
        val title = stripTags(n.title).ifBlank { n.title.trim() }
        val lines = stripTags(n.body).split('\n').toMutableList()
        val ids = n.taskIds.toMutableList()
        var tasksChanged = false
        todoLines(lines.joinToString("\n")).forEach { todo ->
            val plain = plainText(todo.text)
            if (plain.isEmpty()) return@forEach
            val linked = todo.taskId?.let { tid -> tasks.indexOfFirst { it.id == tid } }?.takeIf { it >= 0 }
            if (todo.taskId != null && linked == null) return@forEach // its task was deleted: leave the to-do as it is
            if (linked != null) {
                val t = tasks[linked]
                val newTitle = TaskParse(plain).toTask(t.space).title
                if (t.title != newTitle || t.done != todo.done) {
                    tasks[linked] = t.copy(title = newTitle, done = todo.done)
                    tasksChanged = true
                }
                if (t.id !in ids) ids += t.id
            } else {
                val t = TaskParse(plain).toTask(n.space).copy(id = nextId++, done = todo.done)
                tasks.add(0, t)
                tasksChanged = true
                lines[todo.line] = lines[todo.line].trimEnd() + " ^${t.id}"
                ids += t.id
            }
        }
        notes[i] = n.copy(title = title, body = lines.joinToString("\n"), tags = tags, taskIds = ids.distinct())
        if (tasksChanged) saveTasks()
        saveNotes()
    }

    /** The note a task came from, if any. */
    fun noteForTask(taskId: Int): Note? = notes.firstOrNull { taskId in it.taskIds || taskId in linkedTaskIds(it.body) }

    /** Ticks a to-do in a note; a linked one ticks its task too. */
    fun toggleTodo(noteId: Int, line: Int) {
        val n = notes.firstOrNull { it.id == noteId } ?: return
        val taskId = n.body.split('\n').getOrNull(line)?.let { splitLink(it).second }
        if (taskId != null && tasks.any { it.id == taskId }) toggleTask(taskId) else updateNote(n.copy(body = toggleTodoLine(n.body, line)))
    }

    /** Keeps the to-do lines linked to a task ticked like the task. */
    private fun syncTodos(taskId: Int, done: Boolean) {
        var changed = false
        notes.forEachIndexed { i, n ->
            val nb = setLinkedTodo(n.body, taskId, done)
            if (nb != n.body) {
                notes[i] = n.copy(body = nb)
                changed = true
            }
        }
        if (changed) saveNotes()
    }

    fun updateNote(note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        if (i >= 0) notes[i] = note
        saveNotes()
    }

    fun deleteNote(id: Int) {
        notes.removeAll { it.id == id }
        saveNotes()
    }

    fun updateTask(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        val wasDone = if (i >= 0) tasks[i].done else task.done
        if (i >= 0) tasks[i] = task
        saveTasks()
        if (wasDone != task.done) syncTodos(task.id, task.done)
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
        syncTodos(id, tasks[i].done)
    }
}
