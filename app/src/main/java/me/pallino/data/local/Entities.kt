package me.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * The tables of the Room database. Ids are UUIDs (text); `position` is a row's place in its list, not its identity:
 * for notes and tasks a sparse order key ([orderKeys], since version 9), for the others its index.
 * Days are epoch days, moments ISO-8601 text. Values handled as a whole (a recurrence, a habit's statistics) are
 * JSON in one column; tags, people and reminders have rows of their own, so that they can be searched.
 *
 * Since version 10 the rows that belong to a note or a task go with it (foreign keys, ON DELETE CASCADE: its text, tags,
 * reminders), and a task's links to a note or a parent task are emptied when that goes (SET NULL). They are checked
 * when a transaction ends (DEFERRABLE INITIALLY DEFERRED), so the rows of one change can be written in any order.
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
 * What this phone knows of one of its spaces on its Pallino Cloud account. [remoteId] is the space's id on the account,
 * null until it has one; [updatedAt] is when its name, colour or prompt last changed, here or as received; [deletedAt]
 * is when it was deleted here, kept so that the account hears of it and a space restored from the trash keeps its id
 * there. [pending]: a change the account hasn't got yet. Order and people stay on the phone.
 *
 * Version 12, for spaces shared between accounts: [role] is this account's in the space (`owner` or `member`; a space
 * is its owner's to rename or delete), [membershipId] its membership there, [owner] the owner's username, [members]
 * everyone in the space as the account last said (JSON, `SpaceMembersCodec`), for showing them.
 */
@Entity(tableName = "space_sync", indices = [Index(value = ["remote_id"], unique = true)])
data class SpaceSyncEntity(
    @PrimaryKey @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "remote_id") val remoteId: String?,
    /** ISO-8601 instant. */
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
    val pending: Boolean,
    @ColumnInfo(defaultValue = "'owner'") val role: String = "owner",
    @ColumnInfo(name = "membership_id", defaultValue = "NULL") val membershipId: String? = null,
    @ColumnInfo(defaultValue = "NULL") val owner: String? = null,
    @ColumnInfo(defaultValue = "'[]'") val members: String = "[]",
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
    /** The key of the project's icon, empty for none (version 16). */
    @ColumnInfo(defaultValue = "") val icon: String = "",
)

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val name: String,
)

/** A note without its text ([NoteBodyEntity]): a list of notes reads these rows, which stay short. Since version 10. */
@Entity(tableName = "notes", indices = [Index("space_id"), Index("project_id")])
data class NoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Long,
    val title: String,
    val pinned: Boolean,
    @ColumnInfo(name = "project_id") val projectId: String?,
    /** "note" or "template" (the "list" and "bookmark" of earlier versions became "note" with version 17). */
    val type: String,
    val archived: Boolean,
    /** When the note was made, ISO-8601; null for notes from before version 7. */
    @ColumnInfo(name = "created_at") val createdAt: String?,
    // Since version 8, what the text gives, worked out when the row is written (RoomPersistence), so that a list of
    // notes doesn't read their texts. Not the user's data: no backup, file or trash entry carries them.
    /** The start of the text a card is made from ([me.pallino.logic.notes.previewSource]). */
    @ColumnInfo(defaultValue = "") val preview: String = "",
    /** The rule [preview] and the rest were worked out with; 0: not yet, an older one: again ([NOTE_DERIVED_VERSION]). */
    @ColumnInfo(name = "preview_version", defaultValue = "0") val previewVersion: Int = 0,
    /** The to-dos of the text outside code, and how many are ticked. */
    @ColumnInfo(name = "todo_total", defaultValue = "0") val todoTotal: Int = 0,
    @ColumnInfo(name = "todo_done", defaultValue = "0") val todoDone: Int = 0,
    /** The line of the heading the title is taken from, or null ([me.pallino.logic.notes.titleHeadingLine]). */
    @ColumnInfo(name = "title_line") val titleLine: Int? = null,
    /** When its title, text, tags, project, kind, pin or archive last changed, ISO-8601; null for notes from before. */
    @ColumnInfo(name = "updated_at") val updatedAt: String? = null,
)

/**
 * Every #tag a note's title and text write (and those kept apart by older versions), for the chips and the filters:
 * [NoteTagEntity] keeps three at most. Derived, as the columns of version 8 on notes.
 */
@Entity(
    tableName = "note_filter_tags", primaryKeys = ["note_id", "position"], indices = [Index("tag")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class NoteFilterTagEntity(
    @ColumnInfo(name = "note_id") val noteId: String,
    val position: Int,
    val tag: String,
)

@Entity(
    tableName = "note_tags", primaryKeys = ["note_id", "position"], indices = [Index("tag")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class NoteTagEntity(
    @ColumnInfo(name = "note_id") val noteId: String,
    val position: Int,
    val tag: String,
)

/**
 * A note's text, apart from its row: in SQLite the columns after a long text are read through its overflow pages, so a
 * text in the middle of [NoteEntity] made every query of the notes pay for it. Since version 10.
 */
@Entity(
    tableName = "note_bodies",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class NoteBodyEntity(
    @PrimaryKey @ColumnInfo(name = "note_id") val noteId: String,
    val body: String,
)

@Entity(
    tableName = "tasks", indices = [Index("space_id"), Index("note_id"), Index("parent_id"), Index("project_id"), Index("due_day")],
    foreignKeys = [
        ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.SET_NULL, deferred = true),
        ForeignKey(TaskEntity::class, ["id"], ["parent_id"], onDelete = ForeignKey.SET_NULL, deferred = true),
    ],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Long,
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
    /** Started by hand ([me.pallino.data.Task.started]). Since version 3. */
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
    /**
     * When something of it but its place in the list last changed, here or on Pallino Cloud, ISO-8601; null for tasks
     * from before version 14, whose age isn't known. Since version 14.
     */
    @ColumnInfo(name = "updated_at") val updatedAt: String? = null,
)

@Entity(
    tableName = "task_tags", primaryKeys = ["task_id", "position"], indices = [Index("tag")],
    foreignKeys = [ForeignKey(TaskEntity::class, ["id"], ["task_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class TaskTagEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    val position: Int,
    val tag: String,
)

/** A reminder: at a moment ([at]), or some minutes before the task ([minutesBefore]). */
@Entity(
    tableName = "task_reminders", primaryKeys = ["task_id", "position"],
    foreignKeys = [ForeignKey(TaskEntity::class, ["id"], ["task_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class ReminderEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    val position: Int,
    val at: String?,
    @ColumnInfo(name = "minutes_before") val minutesBefore: Int?,
)

/** A trash entry ([me.pallino.data.TrashCodec]); [id] is when it was deleted, so newest is highest. */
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

/** A note's row without its text ([DataDao.noteHeaders]): what a list of notes reads. */
data class NoteHeaderRow(
    val id: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Long,
    val title: String,
    val pinned: Boolean,
    @ColumnInfo(name = "project_id") val projectId: String?,
    val type: String,
    val archived: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: String?,
    val preview: String,
    @ColumnInfo(name = "preview_version") val previewVersion: Int,
    @ColumnInfo(name = "todo_total") val todoTotal: Int,
    @ColumnInfo(name = "todo_done") val todoDone: Int,
    @ColumnInfo(name = "title_line") val titleLine: Int?,
    @ColumnInfo(name = "updated_at") val updatedAt: String?,
)

/**
 * A picture of the notes, by the SHA-256 of its bytes: its file is img/<hash>.<ext> in the app's files (and its
 * thumbnail img/thumb/<hash>.webp). [width] and [height] keep its room in a note before it is read. Since version 11.
 */
@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey val hash: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
    /** ISO-8601 instant: a file nothing shows is forgotten only some days after it came. */
    @ColumnInfo(name = "created_at") val createdAt: String,
)

/** Which pictures a note's text shows: worked out when the note is written, as its filter tags. Since version 11. */
@Entity(
    tableName = "note_attachments", primaryKeys = ["note_id", "hash"], indices = [Index("hash")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
)
data class NoteAttachmentEntity(
    @ColumnInfo(name = "note_id") val noteId: String,
    val hash: String,
)
