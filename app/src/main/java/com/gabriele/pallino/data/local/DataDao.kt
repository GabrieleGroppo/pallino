package com.gabriele.pallino.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Whole-table reads and per-row writes for [RoomPersistence], through which [RoomStore] loads the data and saves the
 * rows a change altered, inside one transaction.
 */
@Dao
interface DataDao {
    @Query("SELECT * FROM spaces ORDER BY position") fun spaces(): List<SpaceEntity>
    @Query("SELECT * FROM people ORDER BY space_id, position") fun people(): List<PersonEntity>
    @Query("SELECT * FROM projects ORDER BY position") fun projects(): List<ProjectEntity>
    @Query("SELECT * FROM places ORDER BY position") fun places(): List<PlaceEntity>
    @Query("SELECT * FROM notes ORDER BY position") fun notes(): List<NoteEntity>
    @Query("SELECT * FROM note_tags ORDER BY note_id, position") fun noteTags(): List<NoteTagEntity>
    @Query("SELECT * FROM tasks ORDER BY position") fun tasks(): List<TaskEntity>
    @Query("SELECT * FROM task_tags ORDER BY task_id, position") fun taskTags(): List<TaskTagEntity>
    @Query("SELECT * FROM task_reminders ORDER BY task_id, position") fun reminders(): List<ReminderEntity>
    @Query("SELECT * FROM trash ORDER BY id DESC") fun trash(): List<TrashEntity>

    @Upsert fun upsertSpaces(rows: List<SpaceEntity>)
    @Query("DELETE FROM spaces WHERE id IN (:ids)") fun deleteSpaces(ids: List<String>)
    @Query("DELETE FROM people WHERE space_id IN (:spaceIds)") fun deletePeople(spaceIds: List<String>)
    @Insert fun insertPeople(rows: List<PersonEntity>)

    @Upsert fun upsertProjects(rows: List<ProjectEntity>)
    @Query("DELETE FROM projects WHERE id IN (:ids)") fun deleteProjects(ids: List<String>)

    @Upsert fun upsertPlaces(rows: List<PlaceEntity>)
    @Query("DELETE FROM places WHERE id IN (:ids)") fun deletePlaces(ids: List<String>)

    @Upsert fun upsertNotes(rows: List<NoteEntity>)
    @Query("DELETE FROM notes WHERE id IN (:ids)") fun deleteNotes(ids: List<String>)
    @Query("DELETE FROM note_tags WHERE note_id IN (:noteIds)") fun deleteNoteTags(noteIds: List<String>)
    @Insert fun insertNoteTags(rows: List<NoteTagEntity>)
    @Query("DELETE FROM note_filter_tags WHERE note_id IN (:noteIds)") fun deleteNoteFilterTags(noteIds: List<String>)
    @Insert fun insertNoteFilterTags(rows: List<NoteFilterTagEntity>)

    // what a list of notes reads: no text ([NoteHeaderRow]); one note whole
    @Query(
        """SELECT id, space_id, position, title, pinned, project_id, type, archived, created_at, preview, preview_version,
           todo_total, todo_done, title_line, updated_at FROM notes ORDER BY position""",
    )
    fun noteHeaders(): List<NoteHeaderRow>
    @Query("SELECT * FROM note_filter_tags ORDER BY note_id, position") fun noteFilterTags(): List<NoteFilterTagEntity>
    @Query("SELECT * FROM notes WHERE id IN (:ids)") fun notes(ids: List<String>): List<NoteEntity>
    @Query("SELECT * FROM note_bodies") fun noteBodies(): List<NoteBodyEntity>
    @Query("SELECT * FROM note_bodies WHERE note_id IN (:ids)") fun noteBodies(ids: List<String>): List<NoteBodyEntity>
    @Upsert fun upsertNoteBodies(rows: List<NoteBodyEntity>)
    @Query("DELETE FROM note_bodies WHERE note_id IN (:noteIds)") fun deleteNoteBodies(noteIds: List<String>)
    @Query("SELECT * FROM note_tags WHERE note_id IN (:noteIds) ORDER BY note_id, position") fun noteTags(noteIds: List<String>): List<NoteTagEntity>
    @Query("SELECT id FROM notes WHERE preview_version < :version LIMIT :limit") fun notesToDerive(version: Int, limit: Int): List<String>
    @Query("SELECT * FROM notes WHERE type = 'template' ORDER BY position") fun templates(): List<NoteEntity>
    @Query("SELECT * FROM projects WHERE id = :id") fun project(id: String): ProjectEntity?
    @Query(
        """UPDATE notes SET preview = :preview, preview_version = :version, todo_total = :todoTotal, todo_done = :todoDone,
           title_line = :titleLine WHERE id = :id""",
    )
    fun updateNoteDerived(id: String, preview: String, version: Int, todoTotal: Int, todoDone: Int, titleLine: Int?)

    @Upsert fun upsertTasks(rows: List<TaskEntity>)
    // some tasks whole, a row at a time: what the sync applies of a page
    @Query("SELECT * FROM tasks WHERE id IN (:ids)") fun tasks(ids: List<String>): List<TaskEntity>
    @Query("SELECT * FROM task_tags WHERE task_id IN (:taskIds) ORDER BY task_id, position") fun taskTags(taskIds: List<String>): List<TaskTagEntity>
    @Query("SELECT * FROM task_reminders WHERE task_id IN (:taskIds) ORDER BY task_id, position") fun reminders(taskIds: List<String>): List<ReminderEntity>
    @Query("SELECT MIN(position) FROM tasks") fun firstTaskPosition(): Long?

    // the pictures of the notes
    @Upsert fun upsertAttachments(rows: List<AttachmentEntity>)
    @Query("SELECT * FROM attachments WHERE hash IN (:hashes)") fun attachments(hashes: List<String>): List<AttachmentEntity>
    @Query("SELECT * FROM attachments") fun attachments(): List<AttachmentEntity>
    @Query("DELETE FROM attachments WHERE hash IN (:hashes)") fun deleteAttachments(hashes: List<String>)
    @Query("SELECT DISTINCT hash FROM note_attachments") fun shownAttachments(): List<String>
    @Query("DELETE FROM note_attachments WHERE note_id IN (:noteIds)") fun deleteNoteAttachments(noteIds: List<String>)
    @Insert fun insertNoteAttachments(rows: List<NoteAttachmentEntity>)

    // a task's links to a note or a parent task that has gone, emptied before a transaction ends, as SET NULL does
    @Query("UPDATE tasks SET note_id = NULL WHERE note_id IS NOT NULL AND note_id NOT IN (SELECT id FROM notes)")
    fun dropLinksToGoneNotes()
    @Query("UPDATE tasks SET parent_id = NULL WHERE parent_id IS NOT NULL AND parent_id NOT IN (SELECT id FROM tasks)")
    fun dropLinksToGoneParents()
    @Query("DELETE FROM tasks WHERE id IN (:ids)") fun deleteTasks(ids: List<String>)
    @Query("DELETE FROM task_tags WHERE task_id IN (:taskIds)") fun deleteTaskTags(taskIds: List<String>)
    @Insert fun insertTaskTags(rows: List<TaskTagEntity>)
    @Query("DELETE FROM task_reminders WHERE task_id IN (:taskIds)") fun deleteReminders(taskIds: List<String>)
    @Insert fun insertReminders(rows: List<ReminderEntity>)

    @Upsert fun upsertTrash(rows: List<TrashEntity>)
    @Query("DELETE FROM trash WHERE id IN (:ids)") fun deleteTrash(ids: List<Long>)

    @Query("SELECT * FROM settings") fun settings(): List<SettingEntity>
    @Query("SELECT value FROM settings WHERE `key` = :key") fun setting(key: String): String?
    @Upsert fun upsertSetting(row: SettingEntity)
    @Query("DELETE FROM settings") fun clearSettings()

    @Query("SELECT value FROM meta WHERE `key` = :key") fun meta(key: String): String?
    @Query("SELECT value FROM meta WHERE `key` = :key") fun observeMeta(key: String): Flow<String?>
    @Upsert fun upsertMeta(row: MetaEntity)
    @Query("DELETE FROM meta WHERE `key` = :key") fun deleteMeta(key: String)

    @Query("SELECT * FROM space_sync") fun spaceSync(): List<SpaceSyncEntity>
    @Query("SELECT * FROM space_sync WHERE space_id = :spaceId") fun spaceSync(spaceId: String): SpaceSyncEntity?
    @Query("SELECT * FROM space_sync WHERE space_id = :spaceId") fun observeSpaceSync(spaceId: String): Flow<SpaceSyncEntity?>
    @Query("SELECT * FROM space_sync") fun observeAllSpaceSync(): Flow<List<SpaceSyncEntity>>
    @Upsert fun upsertSpaceSync(rows: List<SpaceSyncEntity>)
    @Query("DELETE FROM space_sync WHERE space_id IN (:spaceIds)") fun deleteSpaceSync(spaceIds: List<String>)
    @Query("DELETE FROM space_sync WHERE deleted_at IS NOT NULL") fun deleteSpaceTombstones()
    @Query("UPDATE space_sync SET remote_id = NULL, pending = 1") fun forgetRemoteSpaces()
    @Query("DELETE FROM space_sync") fun clearSpaceSync()

    @Query("SELECT * FROM note_sync WHERE note_id IN (:ids)") fun noteSync(ids: List<String>): List<NoteSyncEntity>
    @Query("SELECT MIN(position) FROM notes") fun firstNotePosition(): Long?
    @Query("SELECT * FROM note_sync WHERE pending OR text_pending") fun pendingNoteSync(): List<NoteSyncEntity>
    @Query("SELECT id FROM notes WHERE id NOT IN (SELECT note_id FROM note_sync)") fun notesNeverSynced(): List<String>
    @Upsert fun upsertNoteSync(rows: List<NoteSyncEntity>)
    @Query("DELETE FROM note_sync WHERE note_id IN (:ids)") fun deleteNoteSync(ids: List<String>)
    @Query("DELETE FROM note_sync") fun clearNoteSync()
    @Query("UPDATE note_sync SET base_revision = 0, text_base_revision = 0, pending = 1, text_pending = deleted_at IS NULL") fun sendAllNotesAgain()
    @Query("SELECT EXISTS(SELECT 1 FROM note_sync WHERE pending OR text_pending) OR EXISTS(SELECT 1 FROM notes WHERE id NOT IN (SELECT note_id FROM note_sync))")
    fun observeNotesToSync(): Flow<Boolean>
    @Query("SELECT * FROM task_sync WHERE task_id IN (:ids)") fun taskSync(ids: List<String>): List<TaskSyncEntity>
    @Query("SELECT * FROM task_sync WHERE pending") fun pendingTaskSync(): List<TaskSyncEntity>
    @Query("SELECT id FROM tasks WHERE id NOT IN (SELECT task_id FROM task_sync)") fun tasksNeverSynced(): List<String>
    @Upsert fun upsertTaskSync(rows: List<TaskSyncEntity>)
    @Query("DELETE FROM task_sync WHERE task_id IN (:ids)") fun deleteTaskSync(ids: List<String>)
    @Query("DELETE FROM task_sync") fun clearTaskSync()
    @Query("UPDATE task_sync SET base_revision = 0, pending = 1") fun sendAllTasksAgain()
    @Query("SELECT EXISTS(SELECT 1 FROM task_sync WHERE pending) OR EXISTS(SELECT 1 FROM tasks WHERE id NOT IN (SELECT task_id FROM task_sync))")
    fun observeTasksToSync(): Flow<Boolean>
    // the pictures of the notes on the account (blob_sync)
    @Query("SELECT * FROM blob_sync WHERE space_id = :spaceId AND hash IN (:hashes)") fun blobSync(spaceId: String, hashes: List<String>): List<BlobSyncEntity>
    @Query("SELECT * FROM blob_sync WHERE hash IN (:hashes)") fun blobSync(hashes: List<String>): List<BlobSyncEntity>
    @Upsert fun upsertBlobSync(rows: List<BlobSyncEntity>)
    @Query("DELETE FROM blob_sync WHERE space_id = :spaceId AND hash IN (:hashes) AND state = 'held'") fun forgetHeldBlobs(spaceId: String, hashes: List<String>)
    @Query("DELETE FROM blob_sync") fun clearBlobSync()
    @Query("SELECT * FROM blob_sync WHERE state = 'remote' AND (wanted OR :all)") fun blobsToDownload(all: Boolean): List<BlobSyncEntity>
    /** The pictures to upload: shown by a note in a space on the account, their file here, not known in that space. */
    @Query(
        """SELECT DISTINCT n.space_id AS space_id, s.remote_id AS remote_space, a.hash AS hash FROM note_attachments a
           JOIN notes n ON n.id = a.note_id JOIN space_sync s ON s.space_id = n.space_id JOIN attachments f ON f.hash = a.hash
           WHERE s.remote_id IS NOT NULL AND s.deleted_at IS NULL
           AND NOT EXISTS (SELECT 1 FROM blob_sync b WHERE b.hash = a.hash AND b.space_id = n.space_id)""",
    )
    fun blobsToUpload(): List<BlobUploadRow>
    @Query(
        """SELECT EXISTS(SELECT 1 FROM note_attachments a JOIN notes n ON n.id = a.note_id JOIN space_sync s ON s.space_id = n.space_id
           JOIN attachments f ON f.hash = a.hash WHERE s.remote_id IS NOT NULL AND s.deleted_at IS NULL
           AND NOT EXISTS (SELECT 1 FROM blob_sync b WHERE b.hash = a.hash AND b.space_id = n.space_id))
           OR EXISTS(SELECT 1 FROM blob_sync WHERE state = 'remote' AND wanted AND error IS NULL)""",
    )
    fun observeBlobsToTransfer(): Flow<Boolean>
    @Query("SELECT EXISTS(SELECT 1 FROM blob_sync WHERE state = 'remote')") fun observeBlobsAway(): Flow<Boolean>
    @Query("SELECT * FROM blob_sync WHERE hash IN (:hashes)") fun observeBlobSync(hashes: List<String>): Flow<List<BlobSyncEntity>>
    @Query("SELECT * FROM attachments WHERE hash IN (:hashes)") fun observeAttachments(hashes: List<String>): Flow<List<AttachmentEntity>>
    @Query("UPDATE note_sync SET text_pending = 1 WHERE base_revision > 0 AND deleted_at IS NULL AND note_id IN (SELECT note_id FROM note_attachments)")
    fun sendTextsWithPicturesAgain()

    @Query("SELECT * FROM project_sync") fun projectSync(): List<ProjectSyncEntity>
    @Query("SELECT p.name AS name, s.error AS reason FROM project_sync s JOIN projects p ON p.id = s.project_id WHERE s.error IS NOT NULL ORDER BY p.name")
    fun observeRefusedProjects(): Flow<List<RefusedProjectRow>>
    @Query("UPDATE project_sync SET base_revision = 0, pending = 1 WHERE remote_id IS NOT NULL") fun sendAllProjectsAgain()
    @Query("UPDATE space_sync SET pending = 1 WHERE remote_id IS NOT NULL") fun sendAllSpacesAgain()
    @Upsert fun upsertProjectSync(rows: List<ProjectSyncEntity>)
    @Query("DELETE FROM project_sync WHERE project_id IN (:ids)") fun deleteProjectSync(ids: List<String>)
    @Query("DELETE FROM project_sync") fun clearProjectSync()
    @Query("SELECT EXISTS(SELECT 1 FROM project_sync WHERE pending) OR EXISTS(SELECT 1 FROM projects WHERE id NOT IN (SELECT project_id FROM project_sync))")
    fun observeProjectsToSync(): Flow<Boolean>

    /** Whether a space change hasn't reached the account yet; spaces from before the sync have no row and count too. */
    @Query(
        """SELECT EXISTS(SELECT 1 FROM space_sync WHERE pending)
           OR EXISTS(SELECT 1 FROM spaces WHERE id NOT IN (SELECT space_id FROM space_sync))""",
    )
    fun observeSpacesToSync(): Flow<Boolean>
}

/** A project the account refused, by name, and the field it named. */
data class RefusedProjectRow(val name: String, val reason: String)
