package com.gabriele.pallino.data.legacy

import com.gabriele.pallino.data.HabitProgress
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.Reminder
import java.time.LocalDate
import java.time.LocalDateTime

/*
 * Data as Pallino kept it up to 0.14, in its database and in backups up to version 4: tasks known by a number,
 * spaces by their position. [LegacyMapper] turns it into today's models, with ids.
 */

data class LegacyTask(
    val id: Int,
    val space: Int,
    val title: String,
    val desc: String = "",
    val day: LocalDate? = null,
    val time: String = "",
    val deadline: LocalDate? = null,
    val deadlineTime: String = "",
    val prio: Int = 4,
    val tags: List<String> = emptyList(),
    val who: String = "",
    val location: String = "",
    val done: Boolean = false,
    val noteId: String? = null,
    val parentId: Int? = null,
    val projectId: String? = null,
    val reminders: List<Reminder> = emptyList(),
    val recurrence: Recurrence? = null,
    val habit: HabitProgress = HabitProgress(),
)

data class LegacyNote(
    val id: String,
    val space: Int,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val projectId: String? = null,
    val type: NoteType = NoteType.Note,
    val archived: Boolean = false,
)

data class LegacySpace(val name: String, val palette: Int = 0, val prompt: String = "", val people: List<Person> = emptyList())

data class LegacyProject(val id: String, val space: Int, val name: String)

/** A link a deletion changed on something that stayed; [before] and [after] are a task number, a note or project id. */
data class LegacyRelink(val field: String, val before: String, val after: String?, val taskId: Int?, val noteId: String?)

/** A trash entry of the old app: spaces by position, with [spaceNames] the spaces then. */
data class LegacyTrashed(
    val id: Long,
    val at: LocalDateTime,
    val label: String,
    val spaceNames: List<String>,
    val tasks: List<LegacyTask>,
    val taskIndex: Int,
    val notes: List<LegacyNote>,
    val noteIndex: Int,
    val projects: List<LegacyProject>,
    val projectIndex: Int,
    val space: LegacySpace?,
    val relinks: List<LegacyRelink>,
)

/**
 * Everything of the old app's data. [tasks], [notes] and [spaces] are null when they were never saved (a backup
 * from before spaces could be made has no spaces: the three fixed ones of then). [trash] is the trash entries
 * as the database kept them (JSON); [settings] is null for a file without preferences (the demo).
 */
data class LegacyContents(
    val tasks: List<LegacyTask>?,
    val notes: List<LegacyNote>?,
    val spaces: List<LegacySpace>?,
    val projects: List<LegacyProject> = emptyList(),
    val places: List<Place> = emptyList(),
    val settings: Map<String, String>? = null,
    val trash: List<String> = emptyList(),
    val exportedAt: String = "",
)
