import { PROJECT_ICONS } from '$lib/data/sync/local/syncKeys';

/*
 * The marks a change here leaves for the sync with Pallino Cloud, written in the same transaction as the change: what
 * the app's RoomPersistence (saveSpaces, saveProjects) and NoteSyncMarks, TaskSyncMarks do on the phone, here as
 * triggers, so that every way the web writes (the repositories, the trash, an import) marks what it changes and
 * nothing else has to remember to.
 *
 * They are TEMP triggers: made by the worker each time it opens the file, never stored in it, so the file stays Room's
 * schema. The sync's own writes (what comes from the account) and a restore leave no marks: they run with a row in
 * temp.sync_quiet ([QUIET_ON] … [QUIET_OFF]).
 *
 * What counts as a change is the app's: a space's name, colour and prompt (not its place in the list, not its people);
 * a project's name and space, and its icon while the account's server keeps it; a note's header (space, project, pin,
 * kind, archive, creation, tags) and, apart, its text (title, body); everything of a task but its place in the list.
 * Something deleted that the account never had is just forgotten; one it had is kept as deleted, to tell it.
 */

/** Now, as the sync writes instants: ISO-8601 in UTC with milliseconds, as the account compares them. */
const NOW = "strftime('%Y-%m-%dT%H:%M:%fZ', 'now')";

/** True when the writes of this transaction are the sync's own, or a restore's. */
const LOUD = 'NOT EXISTS (SELECT 1 FROM temp.sync_quiet)';

/** True while the account's server keeps a project's icon. */
const ICONS_KEPT = `EXISTS (SELECT 1 FROM main.meta WHERE key = '${PROJECT_ICONS}' AND value = '1')`;

export const QUIET_TABLE = 'CREATE TEMP TABLE IF NOT EXISTS sync_quiet (x INTEGER)';
export const QUIET_ON = 'INSERT INTO temp.sync_quiet (x) VALUES (1)';
export const QUIET_OFF = 'DELETE FROM temp.sync_quiet';

const markSpace = (id: string) =>
	`INSERT INTO space_sync (space_id, remote_id, updated_at, deleted_at, pending) VALUES (${id}, NULL, ${NOW}, NULL, 1)
	 ON CONFLICT(space_id) DO UPDATE SET updated_at = ${NOW}, deleted_at = NULL, pending = 1;`;

const markProject = (id: string) =>
	`INSERT INTO project_sync (project_id, remote_id, updated_at, deleted_at, base_revision, pending, error) VALUES (${id}, NULL, ${NOW}, NULL, 0, 1, NULL)
	 ON CONFLICT(project_id) DO UPDATE SET updated_at = ${NOW}, deleted_at = NULL, pending = 1, error = NULL;`;

/** New, back from the trash (from the revision of its deletion), or a note from before the sync: everything goes. */
const markNoteWhole = (id: string) =>
	`INSERT INTO note_sync (note_id, base_revision, text_base_revision, updated_at, text_updated_at, deleted_at, pending, text_pending, raw, error)
	 VALUES (${id}, 0, 0, ${NOW}, ${NOW}, NULL, 1, 1, NULL, NULL)
	 ON CONFLICT(note_id) DO UPDATE SET updated_at = ${NOW}, text_updated_at = ${NOW}, deleted_at = NULL, pending = 1, text_pending = 1, error = NULL, text_base = NULL;`;

/** The header changed; one deleted on the sync's side (a row that shouldn't be) comes back whole. */
const markNoteHeader = (id: string) =>
	`INSERT INTO note_sync (note_id, base_revision, text_base_revision, updated_at, text_updated_at, deleted_at, pending, text_pending, raw, error)
	 VALUES (${id}, 0, 0, ${NOW}, ${NOW}, NULL, 1, 1, NULL, NULL)
	 ON CONFLICT(note_id) DO UPDATE SET updated_at = ${NOW}, pending = 1, error = NULL,
	   text_pending = CASE WHEN deleted_at IS NOT NULL THEN 1 ELSE text_pending END,
	   text_updated_at = CASE WHEN deleted_at IS NOT NULL THEN ${NOW} ELSE text_updated_at END, deleted_at = NULL;`;

/**
 * The text changed: it goes, the header as it was (a pin put elsewhere meanwhile stays). [before]: its words until now,
 * as the core's noteWords has them. At the first change since the account's text they are what this one goes on from (a
 * text the account refused was never its own).
 */
const markNoteText = (id: string, before = 'NULL') =>
	`INSERT INTO note_sync (note_id, base_revision, text_base_revision, updated_at, text_updated_at, deleted_at, pending, text_pending, raw, error)
	 VALUES (${id}, 0, 0, ${NOW}, ${NOW}, NULL, 1, 1, NULL, NULL)
	 ON CONFLICT(note_id) DO UPDATE SET text_updated_at = ${NOW}, pending = max(pending, deleted_at IS NOT NULL), text_pending = 1, error = NULL,
	   text_base = CASE WHEN deleted_at IS NOT NULL THEN NULL WHEN text_pending = 0 AND error IS NULL AND text_base_revision > 0 THEN ${before} ELSE text_base END,
	   updated_at = CASE WHEN deleted_at IS NOT NULL THEN ${NOW} ELSE updated_at END, deleted_at = NULL;`;

/** A note's title and text in one, as the core's noteWords. */
const wordsOf = (title: string, body: string) => `replace(${title}, char(10), ' ') || char(10) || coalesce(${body}, '')`;

const markTask = (id: string) =>
	`INSERT INTO task_sync (task_id, base_revision, updated_at, deleted_at, pending, raw, who, error) VALUES (${id}, 0, ${NOW}, NULL, 1, NULL, NULL, NULL)
	 ON CONFLICT(task_id) DO UPDATE SET updated_at = ${NOW}, deleted_at = NULL, pending = 1, error = NULL;`;

const changed = (columns: string[]) => columns.map((c) => `old.${c} IS NOT new.${c}`).join(' OR ');

const TASK_COLUMNS = [
	'space_id',
	'title',
	'description',
	'due_day',
	'time',
	'deadline_day',
	'deadline_time',
	'priority',
	'duration_minutes',
	'who',
	'location',
	'done',
	'started',
	'note_id',
	'parent_id',
	'project_id',
	'recurrence',
	'habit',
	'source'
];
const NOTE_HEADER = ['space_id', 'project_id', 'pinned', 'type', 'archived', 'created_at'];

function trigger(name: string, when: string, body: string) {
	return `CREATE TEMP TRIGGER IF NOT EXISTS ${name} ${when} BEGIN ${body} END`;
}

/** The triggers, made after [QUIET_TABLE] each time the database is opened. */
export const SYNC_MARKS: string[] = [
	// spaces: order and people aren't synced
	trigger('sync_space_insert', `AFTER INSERT ON main.spaces WHEN ${LOUD}`, markSpace('new.id')),
	trigger(
		'sync_space_update',
		`AFTER UPDATE OF name, palette, prompt ON main.spaces WHEN ${LOUD} AND (${changed(['name', 'palette', 'prompt'])})`,
		markSpace('new.id')
	),
	trigger(
		'sync_space_delete',
		`AFTER DELETE ON main.spaces WHEN ${LOUD}`,
		`DELETE FROM space_sync WHERE space_id = old.id AND remote_id IS NULL;
		 UPDATE space_sync SET deleted_at = ${NOW}, pending = 1 WHERE space_id = old.id AND remote_id IS NOT NULL AND deleted_at IS NULL;`
	),
	// projects
	trigger('sync_project_insert', `AFTER INSERT ON main.projects WHEN ${LOUD}`, markProject('new.id')),
	// the icon alone only while the account's server keeps it
	trigger(
		'sync_project_update',
		`AFTER UPDATE OF name, space_id, icon ON main.projects WHEN ${LOUD} AND (${changed(['name', 'space_id'])} OR (old.icon IS NOT new.icon AND ${ICONS_KEPT}))`,
		markProject('new.id')
	),
	trigger(
		'sync_project_delete',
		`AFTER DELETE ON main.projects WHEN ${LOUD}`,
		`DELETE FROM project_sync WHERE project_id = old.id AND remote_id IS NULL;
		 UPDATE project_sync SET deleted_at = ${NOW}, pending = 1, error = NULL WHERE project_id = old.id AND remote_id IS NOT NULL AND deleted_at IS NULL;`
	),
	// notes: the header and the text apart
	trigger('sync_note_insert', `AFTER INSERT ON main.notes WHEN ${LOUD}`, markNoteWhole('new.id')),
	trigger('sync_note_header', `AFTER UPDATE OF ${NOTE_HEADER.join(', ')} ON main.notes WHEN ${LOUD} AND (${changed(NOTE_HEADER)})`, markNoteHeader('new.id')),
	trigger('sync_note_title', `AFTER UPDATE OF title ON main.notes WHEN ${LOUD} AND old.title IS NOT new.title`, markNoteText('new.id', wordsOf('old.title', '(SELECT body FROM main.note_bodies WHERE note_id = new.id)'))),
	trigger(
		'sync_note_delete',
		`AFTER DELETE ON main.notes WHEN ${LOUD}`,
		`DELETE FROM note_sync WHERE note_id = old.id AND base_revision = 0;
		 UPDATE note_sync SET deleted_at = ${NOW}, pending = 1, text_pending = 0, error = NULL, text_base = NULL WHERE note_id = old.id AND base_revision > 0;`
	),
	trigger(
		'sync_note_body_insert',
		`AFTER INSERT ON main.note_bodies WHEN ${LOUD} AND EXISTS (SELECT 1 FROM main.notes WHERE id = new.note_id)`,
		markNoteText('new.note_id')
	),
	trigger(
		'sync_note_body_update',
		`AFTER UPDATE OF body ON main.note_bodies WHEN ${LOUD} AND old.body IS NOT new.body`,
		markNoteText('new.note_id', wordsOf('(SELECT title FROM main.notes WHERE id = new.note_id)', 'old.body'))
	),
	trigger(
		'sync_note_tag_insert',
		`AFTER INSERT ON main.note_tags WHEN ${LOUD} AND EXISTS (SELECT 1 FROM main.notes WHERE id = new.note_id)`,
		markNoteHeader('new.note_id')
	),
	trigger('sync_note_tag_update', `AFTER UPDATE ON main.note_tags WHEN ${LOUD} AND old.tag IS NOT new.tag`, markNoteHeader('new.note_id')),
	trigger(
		'sync_note_tag_delete',
		`AFTER DELETE ON main.note_tags WHEN ${LOUD} AND EXISTS (SELECT 1 FROM main.notes WHERE id = old.note_id)`,
		markNoteHeader('old.note_id')
	),
	// tasks: everything but their place in the list
	trigger('sync_task_insert', `AFTER INSERT ON main.tasks WHEN ${LOUD}`, markTask('new.id')),
	trigger('sync_task_update', `AFTER UPDATE OF ${TASK_COLUMNS.join(', ')} ON main.tasks WHEN ${LOUD} AND (${changed(TASK_COLUMNS)})`, markTask('new.id')),
	trigger(
		'sync_task_delete',
		`AFTER DELETE ON main.tasks WHEN ${LOUD}`,
		`DELETE FROM task_sync WHERE task_id = old.id AND base_revision = 0;
		 UPDATE task_sync SET deleted_at = ${NOW}, pending = 1, error = NULL WHERE task_id = old.id AND base_revision > 0;`
	),
	...['task_tags', 'task_reminders'].flatMap((table) => {
		const name = table === 'task_tags' ? 'tag' : 'reminder';
		const exists = (row: string) => `EXISTS (SELECT 1 FROM main.tasks WHERE id = ${row}.task_id)`;
		const columns = table === 'task_tags' ? ['tag'] : ['at', 'minutes_before'];
		return [
			trigger(`sync_task_${name}_insert`, `AFTER INSERT ON main.${table} WHEN ${LOUD} AND ${exists('new')}`, markTask('new.task_id')),
			trigger(`sync_task_${name}_update`, `AFTER UPDATE ON main.${table} WHEN ${LOUD} AND (${changed(columns)})`, markTask('new.task_id')),
			trigger(`sync_task_${name}_delete`, `AFTER DELETE ON main.${table} WHEN ${LOUD} AND ${exists('old')}`, markTask('old.task_id'))
		];
	})
];
