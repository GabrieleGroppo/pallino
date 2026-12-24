import { beforeEach, describe, expect, it } from 'vitest';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { deleteNote, deleteTask, insertNote, insertTask, updateNote, updateTask } from './codecs';
import { QUIET_OFF, QUIET_ON } from './syncMarks';
import { memoryDb, rows, run } from './testing/memoryDb';

/* What a change here marks for the sync (NoteSyncMarks, TaskSyncMarks, RoomPersistence on the phone). */

const S = 's1' as SpaceId;
const note: Note = {
	id: 'n1' as NoteId,
	space: S,
	title: 'Title',
	body: 'Body',
	pinned: false,
	projectId: null,
	type: 'note',
	archived: false,
	createdAt: null,
	tags: ['a']
};
const task: Task = {
	id: 't1' as TaskId,
	space: S,
	title: 'Task',
	desc: '',
	day: null,
	time: '',
	deadline: null,
	deadlineTime: '',
	prio: 4,
	durationMinutes: null,
	who: '',
	location: '',
	done: false,
	started: false,
	noteId: null,
	parentId: null,
	projectId: null,
	recurrence: null,
	habit: NO_HABIT,
	source: '',
	tags: ['x'],
	reminders: []
};

type Db = Awaited<ReturnType<typeof memoryDb>>;
let db: Db;
const noteSync = () => rows<Record<string, unknown>>(db, 'SELECT * FROM note_sync');
const taskSync = () => rows<Record<string, unknown>>(db, 'SELECT * FROM task_sync');
/** Marks as the sync leaves them after the account has had everything: nothing pending, a revision. */
const settle = () =>
	run(db, [
		{ sql: 'UPDATE note_sync SET pending = 0, text_pending = 0, base_revision = 5, text_base_revision = 5, updated_at = ?, text_updated_at = ?', bind: ['old', 'old'] },
		{ sql: 'UPDATE task_sync SET pending = 0, base_revision = 5, updated_at = ?', bind: ['old'] },
		{ sql: 'UPDATE space_sync SET pending = 0, remote_id = space_id, updated_at = ?', bind: ['old'] },
		{ sql: 'UPDATE project_sync SET pending = 0, remote_id = project_id, base_revision = 5, updated_at = ?', bind: ['old'] }
	]);

beforeEach(async () => {
	db = await memoryDb();
	run(db, spaceStatements({ id: S, name: 'Personal', palette: 1, prompt: '', people: [] }, 0));
});

describe('sync marks', () => {
	it('a new note goes whole, a new task too', () => {
		run(db, [...insertNote(note), ...insertTask(task)]);
		expect(noteSync()).toMatchObject([{ note_id: 'n1', base_revision: 0, pending: 1, text_pending: 1, deleted_at: null }]);
		expect(taskSync()).toMatchObject([{ task_id: 't1', base_revision: 0, pending: 1 }]);
	});

	it('the same note saved again marks nothing; a pin is the header alone, a word the text', () => {
		run(db, insertNote(note));
		settle();
		run(db, updateNote(note));
		expect(noteSync()).toMatchObject([{ pending: 0, text_pending: 0, updated_at: 'old' }]);
		run(db, updateNote({ ...note, pinned: true }));
		expect(noteSync()).toMatchObject([{ pending: 1, text_pending: 0, text_updated_at: 'old' }]);
		settle();
		run(db, updateNote({ ...note, pinned: true, body: 'Body!' }));
		expect(noteSync()).toMatchObject([{ pending: 0, text_pending: 1, updated_at: 'old', text_base: 'Title\nBody' }]);
		// the words until the first change since the account's, whatever is written next
		run(db, updateNote({ ...note, title: 'New', pinned: true, body: 'Body!!' }));
		expect(noteSync()).toMatchObject([{ text_base: 'Title\nBody' }]);
		run(db, updateNote({ ...note, pinned: true, body: 'Body!' }));
		settle();
		run(db, updateNote({ ...note, pinned: true, body: 'Body!', tags: ['a', 'b'] }));
		expect(noteSync()).toMatchObject([{ pending: 1, text_pending: 0 }]);
	});

	it('a task saved unchanged, or only moved in its list, marks nothing', () => {
		run(db, insertTask(task));
		settle();
		run(db, [...updateTask(task), { sql: 'UPDATE tasks SET position = position + 10 WHERE id = ?', bind: [task.id] }]);
		expect(taskSync()).toMatchObject([{ pending: 0, updated_at: 'old' }]);
		run(db, updateTask({ ...task, reminders: [{ kind: 'before', minutes: 30 }] }));
		expect(taskSync()).toMatchObject([{ pending: 1 }]);
	});

	it('deleted: forgotten when the account never had it, kept as deleted when it had', () => {
		run(db, [...insertNote(note), ...insertTask(task)]);
		run(db, [...deleteNote(note.id), ...deleteTask(task.id)]);
		expect(noteSync()).toEqual([]);
		expect(taskSync()).toEqual([]);
		run(db, [...insertNote(note), ...insertTask(task)]);
		settle();
		run(db, [...deleteNote(note.id), ...deleteTask(task.id)]);
		expect(noteSync()).toMatchObject([{ pending: 1, text_pending: 0, base_revision: 5 }]);
		expect(noteSync()[0].deleted_at).not.toBeNull();
		expect(taskSync()).toMatchObject([{ pending: 1, base_revision: 5 }]);
		// back from the trash: from the revision of its deletion, whole
		run(db, insertNote(note));
		expect(noteSync()).toMatchObject([{ pending: 1, text_pending: 1, base_revision: 5, deleted_at: null }]);
	});

	it('spaces and projects: name, colour and prompt count, order and people do not', () => {
		settle();
		run(db, spaceStatements({ id: S, name: 'Personal', palette: 1, prompt: '', people: [{ name: 'Luca', role: '' }] }, 3));
		expect(rows(db, 'SELECT pending FROM space_sync')).toEqual([{ pending: 0 }]);
		run(db, spaceStatements({ id: S, name: 'Home', palette: 1, prompt: '', people: [] }, 3));
		expect(rows(db, 'SELECT pending FROM space_sync')).toEqual([{ pending: 1 }]);
		run(db, [{ sql: "INSERT INTO projects (id, space_id, position, name) VALUES ('p1', ?, 0, 'Thesis')", bind: [S] }]);
		expect(rows(db, 'SELECT project_id, pending, remote_id FROM project_sync')).toEqual([{ project_id: 'p1', pending: 1, remote_id: null }]);
		settle();
		run(db, [{ sql: "DELETE FROM projects WHERE id = 'p1'" }]);
		expect(rows(db, 'SELECT pending, deleted_at IS NOT NULL AS gone FROM project_sync')).toEqual([{ pending: 1, gone: 1 }]);
	});

	it('a project’s icon alone is a change only while the account’s server keeps it', () => {
		const icon = (key: string) => run(db, [{ sql: "UPDATE projects SET icon = ? WHERE id = 'p1'", bind: [key] }]);
		const pending = () => rows(db, 'SELECT pending FROM project_sync');
		run(db, [{ sql: "INSERT INTO projects (id, space_id, position, name) VALUES ('p1', ?, 0, 'Thesis')", bind: [S] }]);
		settle();
		icon('school');
		expect(pending()).toEqual([{ pending: 0 }]);
		run(db, [{ sql: "INSERT INTO meta (key, value) VALUES ('sync_project_icons', '1')" }]);
		icon('school');
		expect(pending()).toEqual([{ pending: 0 }]);
		icon('');
		expect(pending()).toEqual([{ pending: 1 }]);
		settle();
		run(db, [{ sql: QUIET_ON }, { sql: "UPDATE projects SET icon = 'book' WHERE id = 'p1'" }, { sql: QUIET_OFF }]);
		expect(pending()).toEqual([{ pending: 0 }]);
	});

	it('the sync’s own writes and a restore leave no marks', () => {
		run(db, [{ sql: QUIET_ON }, ...insertNote(note), ...insertTask(task), { sql: QUIET_OFF }]);
		expect(noteSync()).toEqual([]);
		expect(taskSync()).toEqual([]);
		run(db, insertTask({ ...task, id: 't2' as TaskId }));
		expect(taskSync()).toMatchObject([{ task_id: 't2' }]);
	});
});
