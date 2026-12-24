/*
 * Room's migrations, by the version they start from: MIGRATIONS[7] takes a database from 7 to 8. They follow the
 * app's (data/local/PallinoDatabase.kt and Migrations.kt): when Room's schema moves on, copy its new <n>.json to
 * schema/room/, run `npm run gen:schema`, and put the same SQL here. A browser always starts at the newest version, so
 * the steps before 7 (the first web schema) are never needed. migrations.test.ts takes a database of 7 through every
 * step and checks each against Room's own <n>.json.
 *
 * Room's auto-migrations add columns and tables: the same statements by hand. 9 → 10 is the app's MIGRATION_9_10,
 * word for word: the texts of the notes move to note_bodies, and the tables that belong to a note or a task are made
 * again with their foreign keys.
 */

/** How far apart the order keys of notes and tasks are from 9 on (OrderKeys.kt, ORDER_STEP). */
export const ORDER_STEP = 1 << 20;

const MIGRATION_9_10 = [
	// what the keys would refuse and nobody can see
	'DELETE FROM `note_tags` WHERE `note_id` NOT IN (SELECT `id` FROM `notes`)',
	'DELETE FROM `note_filter_tags` WHERE `note_id` NOT IN (SELECT `id` FROM `notes`)',
	'DELETE FROM `task_tags` WHERE `task_id` NOT IN (SELECT `id` FROM `tasks`)',
	'DELETE FROM `task_reminders` WHERE `task_id` NOT IN (SELECT `id` FROM `tasks`)',
	'UPDATE `tasks` SET `note_id` = NULL WHERE `note_id` IS NOT NULL AND `note_id` NOT IN (SELECT `id` FROM `notes`)',
	'UPDATE `tasks` SET `parent_id` = NULL WHERE `parent_id` IS NOT NULL AND `parent_id` NOT IN (SELECT `id` FROM `tasks`)',
	// note_bodies
	'CREATE TABLE `note_bodies` (`note_id` TEXT NOT NULL, `body` TEXT NOT NULL, PRIMARY KEY(`note_id`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
	'INSERT INTO `note_bodies` (`note_id`, `body`) SELECT `id`, `body` FROM `notes`',
	// notes
	"CREATE TABLE `notes_new` (`id` TEXT NOT NULL, `space_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `project_id` TEXT, `type` TEXT NOT NULL, `archived` INTEGER NOT NULL, `created_at` TEXT, `preview` TEXT NOT NULL DEFAULT '', `preview_version` INTEGER NOT NULL DEFAULT 0, `todo_total` INTEGER NOT NULL DEFAULT 0, `todo_done` INTEGER NOT NULL DEFAULT 0, `title_line` INTEGER, `updated_at` TEXT, PRIMARY KEY(`id`))",
	'INSERT INTO `notes_new` (`id`, `space_id`, `position`, `title`, `pinned`, `project_id`, `type`, `archived`, `created_at`, `preview`, `preview_version`, `todo_total`, `todo_done`, `title_line`, `updated_at`) SELECT `id`, `space_id`, `position`, `title`, `pinned`, `project_id`, `type`, `archived`, `created_at`, `preview`, `preview_version`, `todo_total`, `todo_done`, `title_line`, `updated_at` FROM `notes`',
	'DROP TABLE `notes`',
	'ALTER TABLE `notes_new` RENAME TO `notes`',
	'CREATE INDEX IF NOT EXISTS `index_notes_space_id` ON `notes` (`space_id`)',
	'CREATE INDEX IF NOT EXISTS `index_notes_project_id` ON `notes` (`project_id`)',
	// note_tags
	'CREATE TABLE `note_tags_new` (`note_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`note_id`, `position`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
	'INSERT INTO `note_tags_new` (`note_id`, `position`, `tag`) SELECT `note_id`, `position`, `tag` FROM `note_tags`',
	'DROP TABLE `note_tags`',
	'ALTER TABLE `note_tags_new` RENAME TO `note_tags`',
	'CREATE INDEX IF NOT EXISTS `index_note_tags_tag` ON `note_tags` (`tag`)',
	// note_filter_tags
	'CREATE TABLE `note_filter_tags_new` (`note_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`note_id`, `position`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
	'INSERT INTO `note_filter_tags_new` (`note_id`, `position`, `tag`) SELECT `note_id`, `position`, `tag` FROM `note_filter_tags`',
	'DROP TABLE `note_filter_tags`',
	'ALTER TABLE `note_filter_tags_new` RENAME TO `note_filter_tags`',
	'CREATE INDEX IF NOT EXISTS `index_note_filter_tags_tag` ON `note_filter_tags` (`tag`)',
	// tasks
	"CREATE TABLE `tasks_new` (`id` TEXT NOT NULL, `space_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `due_day` INTEGER, `time` TEXT NOT NULL, `deadline_day` INTEGER, `deadline_time` TEXT NOT NULL, `priority` INTEGER NOT NULL, `duration_minutes` INTEGER, `who` TEXT NOT NULL, `location` TEXT NOT NULL, `done` INTEGER NOT NULL, `started` INTEGER NOT NULL DEFAULT 0, `note_id` TEXT, `parent_id` TEXT, `project_id` TEXT, `recurrence` TEXT, `habit` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL DEFERRABLE INITIALLY DEFERRED, FOREIGN KEY(`parent_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL DEFERRABLE INITIALLY DEFERRED)",
	'INSERT INTO `tasks_new` (`id`, `space_id`, `position`, `title`, `description`, `due_day`, `time`, `deadline_day`, `deadline_time`, `priority`, `duration_minutes`, `who`, `location`, `done`, `started`, `note_id`, `parent_id`, `project_id`, `recurrence`, `habit`, `source`) SELECT `id`, `space_id`, `position`, `title`, `description`, `due_day`, `time`, `deadline_day`, `deadline_time`, `priority`, `duration_minutes`, `who`, `location`, `done`, `started`, `note_id`, `parent_id`, `project_id`, `recurrence`, `habit`, `source` FROM `tasks`',
	'DROP TABLE `tasks`',
	'ALTER TABLE `tasks_new` RENAME TO `tasks`',
	'CREATE INDEX IF NOT EXISTS `index_tasks_space_id` ON `tasks` (`space_id`)',
	'CREATE INDEX IF NOT EXISTS `index_tasks_note_id` ON `tasks` (`note_id`)',
	'CREATE INDEX IF NOT EXISTS `index_tasks_parent_id` ON `tasks` (`parent_id`)',
	'CREATE INDEX IF NOT EXISTS `index_tasks_project_id` ON `tasks` (`project_id`)',
	'CREATE INDEX IF NOT EXISTS `index_tasks_due_day` ON `tasks` (`due_day`)',
	// task_tags
	'CREATE TABLE `task_tags_new` (`task_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`task_id`, `position`), FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
	'INSERT INTO `task_tags_new` (`task_id`, `position`, `tag`) SELECT `task_id`, `position`, `tag` FROM `task_tags`',
	'DROP TABLE `task_tags`',
	'ALTER TABLE `task_tags_new` RENAME TO `task_tags`',
	'CREATE INDEX IF NOT EXISTS `index_task_tags_tag` ON `task_tags` (`tag`)',
	// task_reminders
	'CREATE TABLE `task_reminders_new` (`task_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `at` TEXT, `minutes_before` INTEGER, PRIMARY KEY(`task_id`, `position`), FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
	'INSERT INTO `task_reminders_new` (`task_id`, `position`, `at`, `minutes_before`) SELECT `task_id`, `position`, `at`, `minutes_before` FROM `task_reminders`',
	'DROP TABLE `task_reminders`',
	'ALTER TABLE `task_reminders_new` RENAME TO `task_reminders`'
];

export const MIGRATIONS: Record<number, string[]> = {
	// 8: what a note's text gives, for the lists (filled by the app; the web leaves the defaults), and note_filter_tags
	7: [
		"ALTER TABLE `notes` ADD COLUMN `preview` TEXT NOT NULL DEFAULT ''",
		'ALTER TABLE `notes` ADD COLUMN `preview_version` INTEGER NOT NULL DEFAULT 0',
		'ALTER TABLE `notes` ADD COLUMN `todo_total` INTEGER NOT NULL DEFAULT 0',
		'ALTER TABLE `notes` ADD COLUMN `todo_done` INTEGER NOT NULL DEFAULT 0',
		'ALTER TABLE `notes` ADD COLUMN `title_line` INTEGER',
		'ALTER TABLE `notes` ADD COLUMN `updated_at` TEXT',
		'CREATE TABLE IF NOT EXISTS `note_filter_tags` (`note_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `tag` TEXT NOT NULL, PRIMARY KEY(`note_id`, `position`))',
		'CREATE INDEX IF NOT EXISTS `index_note_filter_tags_tag` ON `note_filter_tags` (`tag`)'
	],
	// 9: the positions of notes and tasks are sparse order keys, in the same order (SpreadOrderKeys)
	8: [`UPDATE notes SET position = position * ${ORDER_STEP}`, `UPDATE tasks SET position = position * ${ORDER_STEP}`],
	9: MIGRATION_9_10,
	// 11: the pictures of the notes
	10: [
		'CREATE TABLE IF NOT EXISTS `attachments` (`hash` TEXT NOT NULL, `mime` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `bytes` INTEGER NOT NULL, `created_at` TEXT NOT NULL, PRIMARY KEY(`hash`))',
		'CREATE TABLE IF NOT EXISTS `note_attachments` (`note_id` TEXT NOT NULL, `hash` TEXT NOT NULL, PRIMARY KEY(`note_id`, `hash`), FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)',
		'CREATE INDEX IF NOT EXISTS `index_note_attachments_hash` ON `note_attachments` (`hash`)'
	],
	// 12: shared spaces, and the projects the account refused
	11: [
		"ALTER TABLE `space_sync` ADD COLUMN `role` TEXT NOT NULL DEFAULT 'owner'",
		'ALTER TABLE `space_sync` ADD COLUMN `membership_id` TEXT DEFAULT NULL',
		'ALTER TABLE `space_sync` ADD COLUMN `owner` TEXT DEFAULT NULL',
		"ALTER TABLE `space_sync` ADD COLUMN `members` TEXT NOT NULL DEFAULT '[]'",
		'ALTER TABLE `project_sync` ADD COLUMN `error` TEXT DEFAULT NULL'
	],
	// 13: the notes on the account
	12: [
		'CREATE TABLE IF NOT EXISTS `note_sync` (`note_id` TEXT NOT NULL, `base_revision` INTEGER NOT NULL, `text_base_revision` INTEGER NOT NULL, `updated_at` TEXT NOT NULL, `text_updated_at` TEXT NOT NULL, `deleted_at` TEXT, `pending` INTEGER NOT NULL, `text_pending` INTEGER NOT NULL, `raw` TEXT, `error` TEXT, PRIMARY KEY(`note_id`))'
	],
	// 14: the tasks on the account, and when a task last changed
	13: [
		'ALTER TABLE `tasks` ADD COLUMN `updated_at` TEXT',
		'CREATE TABLE IF NOT EXISTS `task_sync` (`task_id` TEXT NOT NULL, `base_revision` INTEGER NOT NULL, `updated_at` TEXT NOT NULL, `deleted_at` TEXT, `pending` INTEGER NOT NULL, `raw` TEXT, `who` TEXT, `error` TEXT, PRIMARY KEY(`task_id`))'
	],
	// 16: the icon of a project; the projects there are get the one their name suggests, as a new one does
	15: ["ALTER TABLE `projects` ADD COLUMN `icon` TEXT NOT NULL DEFAULT ''", "UPDATE `projects` SET `icon` = pallino_project_icon(`name`)"],
	// 15: the pictures of the notes in the spaces on the account
	14: [
		'CREATE TABLE IF NOT EXISTS `blob_sync` (`hash` TEXT NOT NULL, `space_id` TEXT NOT NULL, `file` TEXT NOT NULL, `state` TEXT NOT NULL, `wanted` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `bytes` INTEGER NOT NULL, `error` TEXT, `updated_at` TEXT NOT NULL, PRIMARY KEY(`hash`, `space_id`))'
	],
	// 17: a list is a note like the others; no note counts as changed for it, so nothing goes to the account
	16: ["UPDATE `notes` SET `type` = 'note' WHERE `type` NOT IN ('note', 'template')"],
	// 18: the text a note's was changed from, while it waits to go to the account
	17: ['ALTER TABLE `note_sync` ADD COLUMN `text_base` TEXT']
};
