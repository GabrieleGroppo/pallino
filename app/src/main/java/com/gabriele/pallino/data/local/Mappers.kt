package com.gabriele.pallino.data.local

import com.gabriele.pallino.data.HabitCodec
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.RecurrenceCodec
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.withPlainLineEnds
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.logic.notes.NOTE_DERIVED_VERSION
import com.gabriele.pallino.logic.notes.NoteDerived
import com.gabriele.pallino.logic.notes.noteDerived
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import com.gabriele.pallino.logic.notes.imageHash
import com.gabriele.pallino.logic.notes.imageFiles

/*
 * The only place where rows and models meet. A task, note or space is one row and its child rows (tags,
 * reminders, people), in their order.
 */

/** A task as its rows. */
data class TaskRows(val task: TaskEntity, val tags: List<TaskTagEntity>, val reminders: List<ReminderEntity>) {
    /** The rows as the task's data makes them, without when it last changed: what says that it changed. */
    fun withoutStamp() = if (task.updatedAt == null) this else copy(task = task.copy(updatedAt = null))

    fun movedTo(position: Long) = copy(task = task.copy(position = position))

    /** With [updatedAt] as when it last changed. */
    fun stamped(updatedAt: String?) = copy(task = task.copy(updatedAt = updatedAt))

    /** What of it goes to Pallino Cloud: everything but its place in the list and when it changed. */
    fun content() = TaskRows(task.copy(position = 0, updatedAt = null), tags, reminders)
}

fun Task.toRows(position: Long) = TaskRows(
    TaskEntity(
        id = id.value, spaceId = space.value, position = position, title = title, description = desc,
        dueDay = day?.toEpochDay(), time = time, deadlineDay = deadline?.toEpochDay(), deadlineTime = deadlineTime,
        priority = prio, durationMinutes = duration?.toMinutes()?.toInt(), who = who, location = location, done = done, started = started, noteId = noteId?.value, parentId = parentId?.value,
        projectId = projectId?.value, recurrence = recurrence?.let(RecurrenceCodec::encode), habit = HabitCodec.encode(habit),
        source = source,
    ),
    tags.mapIndexed { i, tag -> TaskTagEntity(id.value, i, tag) },
    reminders.mapIndexed { i, r ->
        when (r) {
            is Reminder.At -> ReminderEntity(id.value, i, r.time.toString(), null)
            is Reminder.Before -> ReminderEntity(id.value, i, null, r.minutes)
        }
    },
)

fun TaskRows.toModel() = Task(
    id = TaskId(task.id), space = SpaceId(task.spaceId), title = task.title, desc = task.description,
    day = task.dueDay?.let(LocalDate::ofEpochDay), time = task.time, deadline = task.deadlineDay?.let(LocalDate::ofEpochDay),
    deadlineTime = task.deadlineTime, prio = task.priority,
    duration = task.durationMinutes?.let { Duration.ofMinutes(it.toLong()) }, tags = tags.map { it.tag }, who = task.who, location = task.location,
    done = task.done, started = task.started, noteId = task.noteId?.let(::NoteId), parentId = task.parentId?.let(::TaskId),
    projectId = task.projectId?.let(::ProjectId),
    reminders = reminders.mapNotNull { r ->
        r.at?.let { Reminder.At(LocalDateTime.parse(it)) } ?: r.minutesBefore?.let { Reminder.Before(it) }
    },
    recurrence = task.recurrence?.let(RecurrenceCodec::decode), habit = HabitCodec.decode(task.habit),
    source = task.source,
)

/** The pictures note [noteId]'s [body] shows, as rows of note_attachments. */
fun attachmentsOf(noteId: String, body: String): List<NoteAttachmentEntity> =
    imageFiles(body).map { NoteAttachmentEntity(noteId, imageHash(it)) }.distinctBy { it.hash }

/**
 * A note as its rows. [filterTags] are there when what its text gives was just worked out ([withDerived]), to be
 * written; null when they weren't read.
 */
data class NoteRows(
    val note: NoteEntity,
    /** Its text, in [NoteBodyEntity]. */
    val body: String,
    val tags: List<NoteTagEntity>,
    val filterTags: List<NoteFilterTagEntity>? = null,
) {
    /** The rows as the note's data makes them, without what is worked out from it: what says that it changed. */
    fun withoutDerived() = NoteRows(
        note.copy(preview = "", previewVersion = 0, todoTotal = 0, todoDone = 0, titleLine = null, updatedAt = null), body, tags,
    )

    fun movedTo(position: Long) = copy(note = note.copy(position = position))

    /** With what [model]'s text gives, worked out now, and [updatedAt]. */
    fun withDerived(model: Note, updatedAt: String?): NoteRows {
        val d = noteDerived(model)
        return NoteRows(
            note.copy(
                preview = d.preview, previewVersion = NOTE_DERIVED_VERSION, todoTotal = d.todoTotal, todoDone = d.todoDone,
                titleLine = d.titleLine, updatedAt = updatedAt,
            ),
            body, tags, d.filterTags.mapIndexed { i, t -> NoteFilterTagEntity(note.id, i, t) },
        )
    }
}

fun Note.toRows(position: Long) = NoteRows(
    NoteEntity(id.value, space.value, position, title, pinned, projectId?.value, type.key, archived, createdAt?.toString()),
    body,
    tags.mapIndexed { i, tag -> NoteTagEntity(id.value, i, tag) },
)

fun NoteRows.toModel() = Note(
    NoteId(note.id), SpaceId(note.spaceId), note.title, body.withPlainLineEnds(), note.pinned, tags.map { it.tag },
    note.projectId?.let(::ProjectId), NoteType.of(note.type), note.archived, note.createdAt?.let(Instant::parse),
)

/** A space as its rows. */
data class SpaceRows(val space: SpaceEntity, val people: List<PersonEntity>)

fun Space.toRows(position: Int) = SpaceRows(
    SpaceEntity(id.value, position, name, palette, prompt),
    people.mapIndexed { i, p -> PersonEntity(id.value, i, p.name, p.role) },
)

fun SpaceRows.toModel() = Space(space.name, space.palette, space.prompt, people.map { Person(it.name, it.role) }, SpaceId(space.id))

fun Project.toEntity(position: Int) = ProjectEntity(id.value, space.value, position, name, icon)

fun ProjectEntity.toModel() = Project(ProjectId(id), SpaceId(spaceId), name, icon)

fun Place.toEntity(position: Int) = PlaceEntity(id.value, position, name)

fun PlaceEntity.toModel() = Place(PlaceId(id), name)

/**
 * A note's row without its text, as a [NoteHeader], with its [tags] and [filterTags] rows; [derived] when what its text
 * gives had to be worked out now (a note from before version 8), in place of the row's.
 */
fun NoteHeaderRow.toHeader(tags: List<NoteTagEntity>, filterTags: List<NoteFilterTagEntity>, derived: NoteDerived? = null) = NoteHeader(
    id = NoteId(id), space = SpaceId(spaceId), title = title, pinned = pinned, tags = tags.map { it.tag },
    projectId = projectId?.let(::ProjectId), type = NoteType.of(type), archived = archived, createdAt = createdAt?.let(Instant::parse),
    preview = derived?.preview ?: preview.withPlainLineEnds(),
    filterTags = derived?.filterTags ?: filterTags.map { it.tag },
    todoTotal = derived?.todoTotal ?: todoTotal, todoDone = derived?.todoDone ?: todoDone,
    titleLine = if (derived != null) derived.titleLine else titleLine,
    updatedAt = updatedAt?.let(Instant::parse),
)
