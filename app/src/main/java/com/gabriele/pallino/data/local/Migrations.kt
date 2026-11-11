package com.gabriele.pallino.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 9 → 10, by hand: the texts of the notes move to `note_bodies`, and the rows that belong to a note or a task get
 * foreign keys. Room's own migration would drop `notes.body` with what is in it. SQLite can't add a foreign key to a
 * table, so `notes`, its tags, `tasks`, its tags and its reminders are made again and filled from the old ones (the
 * steps SQLite documents, with the keys off, as Room turns them on only once the database is open).
 *
 * First, what the keys would refuse and nobody can see: tags and reminders of a note or a task that isn't there any
 * more are dropped, and a task's link to a note or a parent that isn't there is emptied. Nothing else changes.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ORPHANS.forEach(db::execSQL)
        REBUILD.forEach(db::execSQL)
        db.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) { "A row still points to nothing after 9 → 10" } }
    }

    private val ORPHANS = listOf(
        "DELETE FROM `note_tags` WHERE `note_id` NOT IN (SELECT `id` FROM `notes`)",
        "DELETE FROM `note_filter_tags` WHERE `note_id` NOT IN (SELECT `id` FROM `notes`)",
        "DELETE FROM `task_tags` WHERE `task_id` NOT IN (SELECT `id` FROM `tasks`)",
        "DELETE FROM `task_reminders` WHERE `task_id` NOT IN (SELECT `id` FROM `tasks`)",
        "UPDATE `tasks` SET `note_id` = NULL WHERE `note_id` IS NOT NULL AND `note_id` NOT IN (SELECT `id` FROM `notes`)",
        "UPDATE `tasks` SET `parent_id` = NULL WHERE `parent_id` IS NOT NULL AND `parent_id` NOT IN (SELECT `id` FROM `tasks`)",
    )

    // the CREATE statements are those of app/schemas/…/10.json
    private val REBUILD = listOf(
            // note_bodies
            "CREATE TABLE `note_bodies` (`note_id` TEXT NOT NULL, `body` TEXT NOT NULL, PRIMARY KEY(`note_id`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `note_bodies` (`note_id`, `body`) SELECT `id`, `body` FROM `notes`",
            // notes
            "CREATE TABLE `notes_new` (`id` TEXT NOT NULL, `space_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `project_id` TEXT, `type` TEXT NOT NULL, `archived` INTEGER NOT NULL, `created_at` TEXT, `preview` TEXT NOT NULL DEFAULT '', `preview_version` INTEGER NOT NULL DEFAULT 0, `todo_total` INTEGER NOT NULL DEFAULT 0, `todo_done` INTEGER NOT NULL DEFAULT 0, `title_line` INTEGER, `updated_at` TEXT, PRIMARY KEY(`id`))",
            "INSERT INTO `notes_new` (`id`, `space_id`, `position`, `title`, `pinned`, `project_id`, `type`, `archived`, `created_at`, `preview`, `preview_version`, `todo_total`, `todo_done`, `title_line`, `updated_at`) SELECT `id`, `space_id`, `position`, `title`, `pinned`, `project_id`, `type`, `archived`, `created_at`, `preview`, `preview_version`, `todo_total`, `todo_done`, `title_line`, `updated_at` FROM `notes`",
            "DROP TABLE `notes`",
            "ALTER TABLE `notes_new` RENAME TO `notes`",
            "CREATE INDEX IF NOT EXISTS `index_notes_space_id` ON `notes` (`space_id`)",
            "CREATE INDEX IF NOT EXISTS `index_notes_project_id` ON `notes` (`project_id`)",
            // note_tags
            "CREATE TABLE `note_tags_new` (`note_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`note_id`, `position`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `note_tags_new` (`note_id`, `position`, `tag`) SELECT `note_id`, `position`, `tag` FROM `note_tags`",
            "DROP TABLE `note_tags`",
            "ALTER TABLE `note_tags_new` RENAME TO `note_tags`",
            "CREATE INDEX IF NOT EXISTS `index_note_tags_tag` ON `note_tags` (`tag`)",
            // note_filter_tags
            "CREATE TABLE `note_filter_tags_new` (`note_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`note_id`, `position`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `note_filter_tags_new` (`note_id`, `position`, `tag`) SELECT `note_id`, `position`, `tag` FROM `note_filter_tags`",
            "DROP TABLE `note_filter_tags`",
            "ALTER TABLE `note_filter_tags_new` RENAME TO `note_filter_tags`",
            "CREATE INDEX IF NOT EXISTS `index_note_filter_tags_tag` ON `note_filter_tags` (`tag`)",
            // tasks
            "CREATE TABLE `tasks_new` (`id` TEXT NOT NULL, `space_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `due_day` INTEGER, `time` TEXT NOT NULL, `deadline_day` INTEGER, `deadline_time` TEXT NOT NULL, `priority` INTEGER NOT NULL, `duration_minutes` INTEGER, `who` TEXT NOT NULL, `location` TEXT NOT NULL, `done` INTEGER NOT NULL, `started` INTEGER NOT NULL DEFAULT 0, `note_id` TEXT, `parent_id` TEXT, `project_id` TEXT, `recurrence` TEXT, `habit` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL DEFERRABLE INITIALLY DEFERRED, FOREIGN KEY(`parent_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `tasks_new` (`id`, `space_id`, `position`, `title`, `description`, `due_day`, `time`, `deadline_day`, `deadline_time`, `priority`, `duration_minutes`, `who`, `location`, `done`, `started`, `note_id`, `parent_id`, `project_id`, `recurrence`, `habit`, `source`) SELECT `id`, `space_id`, `position`, `title`, `description`, `due_day`, `time`, `deadline_day`, `deadline_time`, `priority`, `duration_minutes`, `who`, `location`, `done`, `started`, `note_id`, `parent_id`, `project_id`, `recurrence`, `habit`, `source` FROM `tasks`",
            "DROP TABLE `tasks`",
            "ALTER TABLE `tasks_new` RENAME TO `tasks`",
            "CREATE INDEX IF NOT EXISTS `index_tasks_space_id` ON `tasks` (`space_id`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_note_id` ON `tasks` (`note_id`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_parent_id` ON `tasks` (`parent_id`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_project_id` ON `tasks` (`project_id`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_due_day` ON `tasks` (`due_day`)",
            // task_tags
            "CREATE TABLE `task_tags_new` (`task_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`task_id`, `position`), FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `task_tags_new` (`task_id`, `position`, `tag`) SELECT `task_id`, `position`, `tag` FROM `task_tags`",
            "DROP TABLE `task_tags`",
            "ALTER TABLE `task_tags_new` RENAME TO `task_tags`",
            "CREATE INDEX IF NOT EXISTS `index_task_tags_tag` ON `task_tags` (`tag`)",
            // task_reminders
            "CREATE TABLE `task_reminders_new` (`task_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `at` TEXT, `minutes_before` INTEGER, PRIMARY KEY(`task_id`, `position`), FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)",
            "INSERT INTO `task_reminders_new` (`task_id`, `position`, `at`, `minutes_before`) SELECT `task_id`, `position`, `at`, `minutes_before` FROM `task_reminders`",
            "DROP TABLE `task_reminders`",
            "ALTER TABLE `task_reminders_new` RENAME TO `task_reminders`",
    )
}
