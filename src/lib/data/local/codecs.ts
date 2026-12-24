import { imageHashes } from '$lib/logic/notes/noteImages';
import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import { noteTypeOf, type Note, type NoteHeader } from '$lib/data/notes/Note';
import { NO_HABIT, type HabitProgress, type Reminder, type Task } from '$lib/data/tasks/Task';
import { filterTags } from '$lib/logic/notes/NoteLanguage';
import { decodeRecurrence, encodeRecurrence } from '$lib/logic/tasks/recurrence';
import { decodeReminder } from '$lib/logic/tasks/reminders';
import { isoDate, isoDateTime, parseIsoDate } from '$lib/logic/time';
import type { SqlValue, Statement } from './protocol';

/*
 * Rows of Room's tables to and from the app's models (data/local/Mappers.kt). Days are epoch days, as Room keeps
 * them; a habit and a repeat are the JSON of HabitCodec and RecurrenceCodec; booleans are 0 and 1.
 */

const SEP = '\u001f';

export function habitJson(h: HabitProgress): string {
	return JSON.stringify({
		total: h.total,
		streak: h.streak,
		best: h.best,
		lastCompleted: h.lastCompleted == null ? null : isoDate(h.lastCompleted),
		lastScheduled: h.lastScheduled == null ? null : isoDate(h.lastScheduled)
	});
}

export function readHabit(o: unknown): HabitProgress {
	if (o == null || typeof o !== 'object') return NO_HABIT;
	const v = o as Record<string, unknown>;
	const n = (x: unknown) => (typeof x === 'number' && x > 0 ? Math.floor(x) : 0);
	return {
		total: n(v.total),
		streak: n(v.streak),
		best: n(v.best),
		lastCompleted: typeof v.lastCompleted === 'string' ? parseIsoDate(v.lastCompleted) : null,
		lastScheduled: typeof v.lastScheduled === 'string' ? parseIsoDate(v.lastScheduled) : null
	};
}

/** What a task that never repeated keeps: most of them, read without parsing. */
const NO_HABIT_JSON = '{"total":0,"streak":0,"best":0,"lastCompleted":null,"lastScheduled":null}';

export function decodeHabit(text: string | null | undefined): HabitProgress {
	if (!text || text === NO_HABIT_JSON) return NO_HABIT;
	try {
		return readHabit(JSON.parse(text));
	} catch {
		return NO_HABIT;
	}
}

const num = (v: SqlValue): number | null => (v == null ? null : Number(v));
const str = (v: SqlValue): string => (v == null ? '' : String(v));
const split = (v: SqlValue): string[] => (v == null || v === '' ? [] : String(v).split(SEP));

export const TASK_SELECT = `SELECT t.id, t.space_id, t.title, t.description, t.due_day, t.time, t.deadline_day, t.deadline_time,
 t.priority, t.duration_minutes, t.who, t.location, t.done, t.started, t.note_id, t.parent_id, t.project_id, t.recurrence,
 t.habit, t.source,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM task_tags WHERE task_id = t.id) AS tags,
 (SELECT group_concat(CASE WHEN at IS NOT NULL THEN 'at ' || at ELSE 'before ' || minutes_before END, char(31) ORDER BY position)
   FROM task_reminders WHERE task_id = t.id) AS reminders
 FROM tasks t`;
export const TASK_SELECT_COLUMNS = 22;

export function taskFromRow(r: SqlValue[]): Task {
	return {
		id: str(r[0]) as TaskId,
		space: str(r[1]) as SpaceId,
		title: str(r[2]),
		desc: str(r[3]),
		day: num(r[4]),
		time: str(r[5]),
		deadline: num(r[6]),
		deadlineTime: str(r[7]),
		prio: num(r[8]) ?? 4,
		durationMinutes: num(r[9]),
		who: str(r[10]),
		location: str(r[11]),
		done: r[12] === 1,
		started: r[13] === 1,
		noteId: (r[14] as NoteId | null) ?? null,
		parentId: (r[15] as TaskId | null) ?? null,
		projectId: (r[16] as ProjectId | null) ?? null,
		recurrence: decodeRecurrence(r[17] as string | null),
		habit: decodeHabit(r[18] as string | null),
		source: str(r[19]),
		tags: split(r[20]),
		reminders: split(r[21])
			.map(decodeReminder)
			.filter((x): x is Reminder => x != null)
	};
}

const TASK_COLUMNS =
	'space_id, title, description, due_day, time, deadline_day, deadline_time, priority, duration_minutes, who, location, done, started, note_id, parent_id, project_id, recurrence, habit, source';

function taskValues(t: Task): SqlValue[] {
	return [
		t.space,
		t.title,
		t.desc,
		t.day,
		t.time,
		t.deadline,
		t.deadlineTime,
		t.prio,
		t.durationMinutes,
		t.who,
		t.location,
		t.done ? 1 : 0,
		t.started ? 1 : 0,
		t.noteId,
		t.parentId,
		t.projectId,
		encodeRecurrence(t.recurrence),
		habitJson(t.habit),
		t.source
	];
}

/**
 * The statements that make the rows of [table] for [owner] ([key]) what [rows] says, position by position, touching
 * only what differs: a row that is already so isn't written, so the sync's marks (syncMarks.ts) see only real changes.
 */
export function childRows(table: string, key: string, owner: string, columns: string[], rows: SqlValue[][]): Statement[] {
	const set = columns.map((c) => `${c} = excluded.${c}`).join(', ');
	const differs = columns.map((c) => `${table}.${c} IS NOT excluded.${c}`).join(' OR ');
	return [
		{ sql: `DELETE FROM ${table} WHERE ${key} = ? AND position >= ?`, bind: [owner, rows.length] },
		...rows.map((values, i) => ({
			sql: `INSERT INTO ${table} (${key}, position, ${columns.join(', ')}) VALUES (?, ?, ${columns.map(() => '?').join(', ')})
			 ON CONFLICT(${key}, position) DO UPDATE SET ${set} WHERE ${differs}`,
			bind: [owner, i, ...values]
		}))
	];
}

function taskChildren(t: Task): Statement[] {
	return [
		...childRows('task_tags', 'task_id', t.id, ['tag'], t.tags.map((tag) => [tag])),
		...childRows(
			'task_reminders',
			'task_id',
			t.id,
			['at', 'minutes_before'],
			t.reminders.map((r) => [r.kind === 'at' ? isoDateTime(r.time) : null, r.kind === 'before' ? r.minutes : null])
		)
	];
}

/** A new task, at the top of the list (Android adds at position 0), or at [position]. */
export function insertTask(t: Task, position?: number): Statement[] {
	const pos = position == null ? '(SELECT COALESCE(MIN(position), 0) - 1 FROM tasks)' : '?';
	const columns = TASK_COLUMNS.split(',').map((c) => c.trim());
	return [
		{
			sql: `INSERT INTO tasks (id, position, ${TASK_COLUMNS}) VALUES (?, ${pos}, ${columns.map(() => '?').join(', ')})
			 ON CONFLICT(id) DO UPDATE SET position = excluded.position, ${columns.map((c) => `${c} = excluded.${c}`).join(', ')}`,
			bind: position == null ? [t.id, ...taskValues(t)] : [t.id, position, ...taskValues(t)]
		},
		...taskChildren(t)
	];
}

/** A changed task, where it is in the list. */
export function updateTask(t: Task): Statement[] {
	return [
		{
			sql: `UPDATE tasks SET ${TASK_COLUMNS.split(',').map((c) => `${c.trim()} = ?`).join(', ')} WHERE id = ?`,
			bind: [...taskValues(t), t.id]
		},
		...taskChildren(t)
	];
}

export function deleteTask(id: TaskId): Statement[] {
	return [
		{ sql: 'DELETE FROM tasks WHERE id = ?', bind: [id] },
		{ sql: 'DELETE FROM task_tags WHERE task_id = ?', bind: [id] },
		{ sql: 'DELETE FROM task_reminders WHERE task_id = ?', bind: [id] }
	];
}

export const NOTE_SELECT = `SELECT n.id, n.space_id, n.title, COALESCE(b.body, ''), n.pinned, n.project_id, n.type, n.archived, n.created_at,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM note_tags WHERE note_id = n.id) AS tags
 FROM notes n LEFT JOIN note_bodies b ON b.note_id = n.id`;

export function noteFromRow(r: SqlValue[]): Note {
	return {
		id: str(r[0]) as NoteId,
		space: str(r[1]) as SpaceId,
		title: str(r[2]),
		body: str(r[3]),
		pinned: r[4] === 1,
		projectId: (r[5] as ProjectId | null) ?? null,
		type: noteTypeOf(r[6] as string),
		archived: r[7] === 1,
		createdAt: (r[8] as string | null) ?? null,
		tags: split(r[9])
	};
}

/**
 * A note's header: the columns of notes, its tags, the tags it is listed under (note_filter_tags) and the start of its
 * text, kept apart in web_note_previews (webSchema.ts). The text itself, in note_bodies, isn't read at all.
 */
export const NOTE_HEADER_SELECT = `SELECT n.id, n.space_id, n.title, coalesce(p.preview, ''), n.pinned, n.project_id, n.type, n.archived, n.created_at,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM note_tags WHERE note_id = n.id) AS tags,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM note_filter_tags WHERE note_id = n.id) AS filter_tags, p.todos
 FROM notes n LEFT JOIN web_note_previews p ON p.note_id = n.id`;
export const NOTE_HEADER_COLUMNS = 12;

export function noteHeaderFromRow(r: SqlValue[]): NoteHeader {
	const { body, ...rest } = noteFromRow(r);
	const [done, all] = String(r[11] ?? '0/0').split('/').map(Number);
	return { ...rest, preview: body, filterTags: split(r[10]), todoDone: done, todoTotal: all };
}

/** A note's text lives in note_bodies (Room 10): written only when it differs. */
function noteBody(n: Note): Statement {
	return {
		sql: 'INSERT INTO note_bodies (note_id, body) VALUES (?, ?) ON CONFLICT(note_id) DO UPDATE SET body = excluded.body WHERE note_bodies.body IS NOT excluded.body',
		bind: [n.id, n.body]
	};
}

/**
 * A note's text, its tags, and the tags it is listed under: its own and the #tags written in it (Room's
 * note_filter_tags, which the phone also works out as it saves a note, NoteDerived.kt), so that a list filters by tag
 * without reading the text. Every way a note is written (here, the sync, a restore, the trash) goes through this.
 */
function noteChildren(n: Note): Statement[] {
	return [
		noteBody(n),
		...childRows('note_tags', 'note_id', n.id, ['tag'], n.tags.map((tag) => [tag])),
		...childRows('note_filter_tags', 'note_id', n.id, ['tag'], filterTags(n).map((tag) => [tag])),
		...notePictures(n)
	];
}

/** The pictures the note's text shows (the app's NoteRowsWriter): what is to go to the account with it, and to be kept. */
function notePictures(n: Note): Statement[] {
	const hashes = imageHashes(n.body);
	const others = hashes.length > 0 ? ` AND hash NOT IN (${hashes.map(() => '?').join(', ')})` : '';
	return [
		{ sql: `DELETE FROM note_attachments WHERE note_id = ?${others}`, bind: [n.id, ...hashes] },
		...hashes.map((hash) => ({ sql: 'INSERT OR IGNORE INTO note_attachments (note_id, hash) VALUES (?, ?)', bind: [n.id, hash] }))
	];
}

const NOTE_COLUMNS = ['space_id', 'title', 'pinned', 'project_id', 'type', 'archived', 'created_at'];

function noteValues(n: Note): SqlValue[] {
	return [n.space, n.title, n.pinned ? 1 : 0, n.projectId, n.type, n.archived ? 1 : 0, n.createdAt];
}

export function insertNote(n: Note, position?: number): Statement[] {
	const pos = position == null ? '(SELECT COALESCE(MIN(position), 0) - 1 FROM notes)' : '?';
	return [
		{
			sql: `INSERT INTO notes (id, position, ${NOTE_COLUMNS.join(', ')}) VALUES (?, ${pos}, ${NOTE_COLUMNS.map(() => '?').join(', ')})
			 ON CONFLICT(id) DO UPDATE SET position = excluded.position, ${NOTE_COLUMNS.map((c) => `${c} = excluded.${c}`).join(', ')}`,
			bind: position == null ? [n.id, ...noteValues(n)] : [n.id, position, ...noteValues(n)]
		},
		...noteChildren(n)
	];
}

/**
 * [n] written over what the note is. With [old], only if the note is still that one, all it says (its type aside: the
 * phone has some of its own, read here as notes): else nothing is written, and the write has no changes.
 */
export function updateNote(n: Note, editedAt?: number, old?: Note): Statement[] {
	const still = old
		? ` AND space_id = ? AND title = ? AND pinned = ? AND project_id IS ? AND archived = ?
		 AND coalesce((SELECT body FROM note_bodies WHERE note_id = notes.id), '') = ?
		 AND coalesce((SELECT group_concat(tag, char(31) ORDER BY position) FROM note_tags WHERE note_id = notes.id), '') = ?`
		: '';
	const out: Statement[] = [
		{
			sql: `UPDATE notes SET space_id = ?, title = ?, pinned = ?, project_id = ?, type = ?, archived = ? WHERE id = ?${still}`,
			bind: [
				...[n.space, n.title, n.pinned ? 1 : 0, n.projectId, n.type, n.archived ? 1 : 0, n.id],
				...(old ? [old.space, old.title, old.pinned ? 1 : 0, old.projectId, old.archived ? 1 : 0, old.body, old.tags.join('\u001f')] : [])
			],
			must: !!old
		},
		...noteChildren(n)
	];
	if (editedAt != null) out.push(noteEdited(n.id, editedAt));
	return out;
}

export function noteEdited(id: NoteId, at: number): Statement {
	return { sql: 'INSERT OR REPLACE INTO web_note_edits (note_id, edited_at) VALUES (?, ?)', bind: [id, at] };
}

/** The rows of a note, of every table that has one for it (what Room's foreign keys would cascade). */
export function deleteNote(id: NoteId): Statement[] {
	return [
		{ sql: 'DELETE FROM notes WHERE id = ?', bind: [id] },
		{ sql: 'DELETE FROM note_bodies WHERE note_id = ?', bind: [id] },
		{ sql: 'DELETE FROM note_tags WHERE note_id = ?', bind: [id] },
		{ sql: 'DELETE FROM note_filter_tags WHERE note_id = ?', bind: [id] },
		{ sql: 'DELETE FROM note_attachments WHERE note_id = ?', bind: [id] },
		{ sql: 'DELETE FROM web_note_edits WHERE note_id = ?', bind: [id] }
	];
}
