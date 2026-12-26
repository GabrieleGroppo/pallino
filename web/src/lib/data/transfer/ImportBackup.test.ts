import { describe, expect, it } from 'vitest';
import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Space } from '$lib/data/spaces/Space';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import type { BackupContents } from './Backup';
import { planImport, type Here } from './ImportBackup';

/* A backup added to what is here, as the phone's Import (DataEditor.importBackup). */

let n = 0;
const ids = {
	space: () => `s-new-${n++}` as SpaceId,
	project: () => `p-new-${n++}` as ProjectId,
	place: () => `pl-new-${n++}` as never,
	note: () => `n-new-${n++}` as NoteId,
	task: () => `t-new-${n++}` as TaskId
};
const space = (id: string, name: string, more: Partial<Space> = {}): Space => ({ id: id as SpaceId, name, palette: 0, prompt: '', people: [], ...more });
const task = (id: string, s: string, title: string, more: Partial<Task> = {}): Task => ({
	id: id as TaskId,
	space: s as SpaceId,
	title,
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
	tags: [],
	reminders: [],
	...more
});
const note = (id: string, s: string, title: string, body = ''): Note => ({
	id: id as NoteId,
	space: s as SpaceId,
	title,
	body,
	pinned: false,
	tags: [],
	projectId: null,
	type: 'note',
	archived: false,
	createdAt: null
});
const here = (more: Partial<Here> = {}): Here => ({
	spaces: [space('mine', 'Personal')],
	projects: [],
	places: [],
	tasks: [],
	notes: [],
	trash: 0,
	hasUser: true,
	startOnAccount: false,
	...more
});
const backup = (more: Partial<BackupContents> = {}): BackupContents => ({
	tasks: [],
	notes: [],
	settings: null,
	exportedAt: '',
	spaces: [],
	projects: [],
	places: [],
	trash: [],
	...more
});

describe('importing a backup', () => {
	it('a new start takes the backup’s spaces in their order, and gives up its own Personal', () => {
		const plan = planImport(here(), backup({ spaces: [space('u', 'University'), space('p', 'Personal')] }), ids);
		expect(plan.dropSpace).toBe('mine');
		expect(plan.spaces.map((s) => [s.id, s.name])).toEqual([
			['u', 'University'],
			['p', 'Personal']
		]);
	});

	it('spaces and projects join the ones with the same name; a space takes the people it hasn’t and a prompt when it has none', () => {
		const h = here({
			spaces: [space('mine', 'Personal', { people: [{ name: 'Luca', role: '' }] })],
			projects: [{ id: 'pr' as ProjectId, space: 'mine' as SpaceId, name: 'Home', icon: '' }],
			tasks: [task('t0', 'mine', 'Mine')]
		});
		const plan = planImport(
			h,
			backup({
				spaces: [space('theirs', 'personal', { prompt: 'Family first', people: [{ name: 'luca', role: '' }, { name: 'Anna', role: '' }] })],
				projects: [{ id: 'p2' as ProjectId, space: 'theirs' as SpaceId, name: 'home', icon: 'home' }],
				tasks: [task('t1', 'theirs', 'Fix the sink', { projectId: 'p2' as ProjectId })]
			}),
			ids
		);
		expect(plan.dropSpace).toBeNull();
		expect(plan.spaces).toEqual([space('mine', 'Personal', { prompt: 'Family first', people: [{ name: 'Luca', role: '' }, { name: 'Anna', role: '' }] })]);
		expect(plan.projects).toEqual([]);
		expect(plan.tasks).toMatchObject([{ space: 'mine', projectId: 'pr', title: 'Fix the sink' }]);
		expect(plan.tasks[0].id).not.toBe('t1');
	});

	it('importing the same file twice adds nothing; a note changed since comes in as a copy', () => {
		const h = here({
			tasks: [task('x', 'mine', 'Call', { noteId: 'n1' as NoteId })],
			notes: [note('n1', 'mine', 'Same', 'body'), note('n2', 'mine', 'Changed', 'new text')]
		});
		const plan = planImport(
			h,
			backup({
				spaces: [space('mine', 'Personal')],
				notes: [note('n1', 'mine', 'Same', 'body'), note('n2', 'mine', 'Changed', 'old text')],
				tasks: [task('other-id', 'mine', 'Call', { noteId: 'n1' as NoteId })]
			}),
			ids
		);
		expect(plan.tasks).toEqual([]);
		expect(plan.notes.map((x) => [x.title, x.body])).toEqual([['Changed', 'old text']]);
		expect(plan.notes[0].id).not.toBe('n2');
	});

	it('links follow the new ids; a subtask of a subtask goes under the top one; its person joins the space', () => {
		const plan = planImport(
			here({ tasks: [task('t', 'mine', 'here')] }),
			backup({
				spaces: [space('mine', 'Personal')],
				notes: [note('n', 'mine', 'N')],
				tasks: [
					task('c', 'mine', 'child', { parentId: 'b' as TaskId }),
					task('a', 'mine', 'top', { noteId: 'n' as NoteId, who: 'Marta' }),
					task('b', 'mine', 'middle', { parentId: 'a' as TaskId })
				]
			}),
			ids
		);
		const by = Object.fromEntries(plan.tasks.map((t) => [t.title, t]));
		expect(by.top.noteId).toBe('n');
		expect(by.middle.parentId).toBe(by.top.id);
		expect(by.child.parentId).toBe(by.top.id);
		expect(plan.tasks.map((t) => t.title)).toEqual(['child', 'top', 'middle']);
		expect(plan.spaces[0].people).toEqual([{ name: 'Marta', role: '' }]);
	});

	it('the same content read in another order of its fields is the same', () => {
		const t = task('x', 'mine', 'Call');
		const reordered = Object.fromEntries(Object.entries(t).reverse()) as unknown as Task;
		const plan = planImport(here({ tasks: [reordered] }), backup({ spaces: [space('mine', 'Personal')], tasks: [{ ...t, id: 'y' as TaskId }] }), ids);
		expect(plan.tasks).toEqual([]);
	});

	it('the preferences come only when there is no user yet (the welcome)', () => {
		const b = backup({ settings: { theme: 'dark' } });
		expect(planImport(here(), b, ids).settings).toBeNull();
		expect(planImport(here({ hasUser: false }), b, ids).settings).toEqual({ theme: 'dark' });
	});

	it('the Personal of a new start that is on the account stays', () => {
		expect(planImport(here({ startOnAccount: true }), backup({ spaces: [space('u', 'Uni')] }), ids).dropSpace).toBeNull();
	});
});
