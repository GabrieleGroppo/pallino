package com.gabriele.taskapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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

/** A note is a title plus a Markdown body. */
data class Note(
    val id: Int,
    val space: Int,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
)

val People = mapOf("G" to "Gabriele (you)", "L" to "Luca", "M" to "Marta")

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun dateLabel(offset: Int): String = LocalDate.now().plusDays(offset.toLong()).format(dayFormat)

fun dayLabel(offset: Int): String = when (offset) {
    0 -> "Today"
    1 -> "Tomorrow"
    else -> dateLabel(offset)
}

/** In-memory store: the prototype has no backend, everything resets when the app is killed. */
class AppStore {
    val tasks = mutableStateListOf(
        Task(1, 0, "Submit Machine Learning assignment", "Report + notebook, PDF only", 0, "9:00 PM", deadline = 2, prio = 1, tags = listOf("ml")),
        Task(2, 2, "Finalize charity dinner menu", "Confirm vegetarian options with the caterer", 0, "6:00 PM", prio = 1, tags = listOf("dinner"), who = "L"),
        Task(3, 1, "Call the dentist", day = 0, time = "5:30 PM", prio = 3),
        Task(4, 0, "Study for Algorithms midterm", "Chapters 4–7 and past papers", 1, "10:00 AM", deadline = 3, prio = 2, tags = listOf("exam")),
        Task(5, 2, "Send sponsor reminder emails", day = 1, prio = 2, tags = listOf("sponsors"), who = "G"),
        Task(6, 1, "Renew passport", "Book a slot online, bring two photos", 4, prio = 2, tags = listOf("admin")),
        Task(7, 0, "Email Prof. Rossi about thesis topic", day = 4, prio = 3, tags = listOf("thesis")),
        Task(8, 1, "Buy a birthday gift for Marta", day = 5),
        Task(9, 2, "Book venue for club meeting", day = 7, tags = listOf("meetings"), who = "M"),
    )

    val notes = mutableStateListOf(
        Note(1, 0, "Thesis ideas", "- Federated learning on edge devices\n- Privacy budget ==trade-offs==\n- [ ] Ask Prof. Rossi about datasets", pinned = true),
        Note(2, 2, "Charity dinner – menu", "- [x] Starter: **bruschetta**\n- [ ] Vegetarian main\n- [ ] Dessert", pinned = true),
        Note(3, 1, "Passport renewal", "Book the slot online. Bring ==two photos== and the old passport."),
        Note(4, 0, "Algorithms – midterm topics", "1. Greedy and dynamic programming\n2. Shortest paths\n3. Max flow"),
        Note(5, 2, "Sponsors to contact", "- Bakery near the station\n- Bookshop on the main square\n- University bar"),
        Note(6, 1, "Gift ideas for Marta", "- Film camera\n- Cooking class"),
    )

    /** Space currently shown on Capture; shared so Tasks opens on the same colour. */
    var space by mutableIntStateOf(0)

    /** Keyboard toolbar variant for tasks: A = one scrollable row, B = tiles on top. */
    var toolbarTop by mutableStateOf(false)

    private var nextId = 100

    fun addTask(task: Task) {
        tasks.add(0, task.copy(id = nextId++))
    }

    fun addNote(note: Note) {
        notes.add(0, note.copy(id = nextId++))
    }

    fun updateNote(note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        if (i >= 0) notes[i] = note
    }

    fun deleteNote(id: Int) {
        notes.removeAll { it.id == id }
    }

    fun updateTask(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) tasks[i] = task
    }

    /** Removes a task and returns where it was, so it can be put back. */
    fun removeTask(id: Int): Int {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks.removeAt(i)
        return i
    }

    fun restoreTask(task: Task, index: Int) {
        tasks.add(index.coerceIn(0, tasks.size), task)
    }

    fun toggleTask(id: Int) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = tasks[i].copy(done = !tasks[i].done)
    }
}
