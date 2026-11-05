package com.gabriele.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * The tables of the Room database. Ids are UUIDs (text); `position` is a row's place in its list, not its identity.
 * Days are epoch days, moments ISO-8601 text. Values handled as a whole (a recurrence, a habit's statistics) are
 * JSON in one column; tags, people and reminders have rows of their own, so that they can be searched.
 */

@Entity(tableName = "spaces")
data class SpaceEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val name: String,
    val palette: Int,
    val prompt: String,
)

/**
 * What this phone knows of one of its spaces on its Pallino Cloud account: the view of a single user's spaces, not
 * the server's tables (no owners, memberships or versions). [remoteId] is the space's id on the account, null until it
 * has one; [updatedAt] is when its name, colour or prompt last changed, here or as received; [deletedAt] is when it was
 * deleted here, kept so that the account hears of it and a space restored from the trash keeps its id there.
 * [pending]: a change the account hasn't got yet. Order and people stay on the phone.
 */
@Entity(tableName = "space_sync", indices = [Index(value = ["remote_id"], unique = true)])
data class SpaceSyncEntity(
    @PrimaryKey @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "remote_id") val remoteId: String?,
    /** ISO-8601 instant. */
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
    val pending: Boolean,
)

/** A person of a space; tasks name them ([TaskEntity.who]). Names are unique in a space. */
@Entity(tableName = "people", primaryKeys = ["space_id", "position"], indices = [Index("space_id")])
data class PersonEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Int,
    val name: String,
    val role: String,
)

@Entity(tableName = "projects", indices = [Index("space_id")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Int,
    val name: String,
)

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val name: String,
)

@Entity(tableName = "notes", indices = [Index("space_id"), Index("project_id")])
data class NoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Int,
    val title: String,
    val body: String,
    val pinned: Boolean,
    @ColumnInfo(name = "project_id") val projectId: String?,
    /** "note", "list" or "template". */
    val type: String,
    val archived: Boolean,
    /** When the note was made, ISO-8601; null for notes from before version 7. */
    @ColumnInfo(name = "created_at") val createdAt: String?,
)

@Entity(tableName = "note_tags", primaryKeys = ["note_id", "position"], indices = [Index("tag")])
data class NoteTagEntity(
    @ColumnInfo(name = "note_id") val noteId: String,
    val position: Int,
    val tag: String,
)

@Entity(tableName = "tasks", indices = [Index("space_id"), Index("note_id"), Index("parent_id"), Index("project_id"), Index("due_day")])
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Int,
    val title: String,
    val description: String,
    @ColumnInfo(name = "due_day") val dueDay: Long?,
    /** "5:00 PM", or empty. */
    val time: String,
    @ColumnInfo(name = "deadline_day") val deadlineDay: Long?,
    @ColumnInfo(name = "deadline_time") val deadlineTime: String,
    /** 1 (urgent) to 4 (none). */
    val priority: Int,
    /** How long it takes, in minutes, or null. Since version 4. */
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int? = null,
    /** "me", a person's name, or empty. */
    val who: String,
    val location: String,
    val done: Boolean,
    /** Started by hand ([com.gabriele.pallino.data.Task.started]). Since version 3. */
    @ColumnInfo(defaultValue = "0") val started: Boolean = false,
    @ColumnInfo(name = "note_id") val noteId: String?,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    @ColumnInfo(name = "project_id") val projectId: String?,
    /** JSON (RecurrenceCodec), or null. */
    val recurrence: String?,
    /** JSON (HabitCodec). */
    val habit: String,
    /** The note's words it was extracted from, or empty. Since version 2. */
    @ColumnInfo(defaultValue = "") val source: String = "",
)

@Entity(tableName = "task_tags", primaryKeys = ["task_id", "position"], indices = [Index("tag")])
data class TaskTagEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    val position: Int,
    val tag: String,
)

/** A reminder: at a moment ([at]), or some minutes before the task ([minutesBefore]). */
@Entity(tableName = "task_reminders", primaryKeys = ["task_id", "position"])
data class ReminderEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    val position: Int,
    val at: String?,
    @ColumnInfo(name = "minutes_before") val minutesBefore: Int?,
)

/** A trash entry ([com.gabriele.pallino.data.TrashCodec]); [id] is when it was deleted, so newest is highest. */
@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey val id: Long,
    val at: String,
    val label: String,
    val data: String,
)

/** A preference, as the backups carry them. */
@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/** Bookkeeping that isn't a preference: what has been saved once, the import of the old database. */
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
