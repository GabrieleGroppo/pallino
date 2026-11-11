import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import { noteTypeOf, type Note, type NoteHeader } from '$lib/data/notes/Note';
import { NO_HABIT, type HabitProgress, type Reminder, type Task } from '$lib/data/tasks/Task';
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

function taskChildren(t: Task): Statement[] {
	const out: Statement[] = [
		{ sql: 'DELETE FROM task_tags WHERE task_id = ?', bind: [t.id] },
		{ sql: 'DELETE FROM task_reminders WHERE task_id = ?', bind: [t.id] }
	];
	t.tags.forEach((tag, i) => out.push({ sql: 'INSERT INTO task_tags (task_id, position, tag) VALUES (?, ?, ?)', bind: [t.id, i, tag] }));
	t.reminders.forEach((r, i) =>
		out.push({
			sql: 'INSERT INTO task_reminders (task_id, position, at, minutes_before) VALUES (?, ?, ?, ?)',
			bind: [t.id, i, r.kind === 'at' ? isoDateTime(r.time) : null, r.kind === 'before' ? r.minutes : null]
		})
	);
	return out;
}

/** A new task, at the top of the list (Android adds at position 0), or at [position]. */
export function insertTask(t: Task, position?: number): Statement[] {
	const pos = position == null ? '(SELECT COALESCE(MIN(position), 0) - 1 FROM tasks)' : '?';
	return [
		{
			sql: `INSERT OR REPLACE INTO tasks (id, position, ${TASK_COLUMNS}) VALUES (?, ${pos}, ${TASK_COLUMNS.split(',').map(() => '?').join(', ')})`,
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

export const NOTE_SELECT = `SELECT n.id, n.space_id, n.title, n.body, n.pinned, n.project_id, n.type, n.archived, n.created_at,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM note_tags WHERE note_id = n.id) AS tags
 FROM notes n`;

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
 * A note's header: the columns before the text, its tags, and the start of its text, kept apart in web_note_previews
 * (webSchema.ts). The list reads them through an index that has every one of these columns (web_notes_list): the rows
 * of the notes, and their text, aren't read at all.
 */
export const NOTE_HEADER_SELECT = `SELECT n.id, n.space_id, n.title, coalesce(p.preview, ''), n.pinned, n.project_id, n.type, n.archived, n.created_at,
 (SELECT group_concat(tag, char(31) ORDER BY position) FROM note_tags WHERE note_id = n.id) AS tags
 FROM notes n LEFT JOIN web_note_previews p ON p.note_id = n.id`;

export function noteHeaderFromRow(r: SqlValue[]): NoteHeader {
	const { body, ...rest } = noteFromRow(r);
	return { ...rest, preview: body };
}

function noteTagStatements(n: Note): Statement[] {
	return [
		{ sql: 'DELETE FROM note_tags WHERE note_id = ?', bind: [n.id] },
		...n.tags.map((tag, i) => ({ sql: 'INSERT INTO note_tags (note_id, position, tag) VALUES (?, ?, ?)', bind: [n.id, i, tag] }))
	];
}

export function insertNote(n: Note, position?: number): Statement[] {
	const pos = position == null ? '(SELECT COALESCE(MIN(position), 0) - 1 FROM notes)' : '?';
	const values = [n.space, n.title, n.body, n.pinned ? 1 : 0, n.projectId, n.type, n.archived ? 1 : 0, n.createdAt];
	return [
		{
			sql: `INSERT OR REPLACE INTO notes (id, position, space_id, title, body, pinned, project_id, type, archived, created_at) VALUES (?, ${pos}, ?, ?, ?, ?, ?, ?, ?, ?)`,
			bind: position == null ? [n.id, ...values] : [n.id, position, ...values]
		},
		...noteTagStatements(n)
	];
}

export function updateNote(n: Note, editedAt?: number): Statement[] {
	const out: Statement[] = [
		{
			sql: 'UPDATE notes SET space_id = ?, title = ?, body = ?, pinned = ?, project_id = ?, type = ?, archived = ? WHERE id = ?',
			bind: [n.space, n.title, n.body, n.pinned ? 1 : 0, n.projectId, n.type, n.archived ? 1 : 0, n.id]
		},
		...noteTagStatements(n)
	];
	if (editedAt != null) out.push(noteEdited(n.id, editedAt));
	return out;
}

export function noteEdited(id: NoteId, at: number): Statement {
	return { sql: 'INSERT OR REPLACE INTO web_note_edits (note_id, edited_at) VALUES (?, ?)', bind: [id, at] };
}

export function deleteNote(id: NoteId): Statement[] {
	return [
		{ sql: 'DELETE FROM notes WHERE id = ?', bind: [id] },
		{ sql: 'DELETE FROM note_tags WHERE note_id = ?', bind: [id] },
		{ sql: 'DELETE FROM web_note_edits WHERE note_id = ?', bind: [id] }
	];
}
