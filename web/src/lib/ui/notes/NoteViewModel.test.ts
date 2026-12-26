import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { AppContainer } from '$lib/app/AppContainer';
import { StateFlow } from '$lib/data/Flow';
import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS } from '$lib/data/settings/AppSettings';
import type { Task } from '$lib/data/tasks/Task';
import { projectOfNote } from '$lib/logic/notes/noteProjects';
import { atTime, dateOf } from '$lib/logic/time';
import { NoteViewModel } from './NoteViewModel.svelte';

const ID = 'n1' as NoteId;
const TODAY = dateOf(2026, 11, 4);
const NOW = atTime(TODAY, 600);
const NOTE: Note = {
	id: ID,
	space: 's1' as SpaceId,
	title: 'Passport',
	body: 'Book the slot.',
	pinned: false,
	tags: [],
	projectId: null,
	type: 'note',
	archived: false,
	createdAt: null
};

/** A database whose answers come when the test says: a save, its echo in the note, its time in the edits. */
function slowDatabase() {
	const note = new StateFlow<Note | null>(NOTE);
	const edits = new StateFlow<Map<NoteId, number>>(new Map());
	const tasks = new StateFlow<Task[]>([]);
	const projects = new StateFlow<Project[]>([]);
	const gone: string[] = [];
	const saves: { note: Note; done: () => void; joined: (body: string) => void; fail: () => void }[] = [];
	// what is saved is there for who reads it at once, before the screen hears of it
	let saved: Note | null = NOTE;
	note.subscribe((n) => (saved = n));
	const app = {
		clock: { nowMs: () => 1_000, today: () => TODAY, now: () => NOW },
		notes: {
			observeNote: () => ({ subscribe: note.subscribe.bind(note), current: async () => saved }),
			observeEdits: () => edits,
			update: (n: Note) => new Promise<Note>((resolve, reject) => saves.push({ note: n, done: () => ((saved = n), resolve(n)), joined: (body) => resolve({ ...n, body }), fail: () => reject(new Error('disk full')) })),
			commit: async () => {},
			delete: async () => (gone.push('deleted'), 7),
			moveToSpace: async (_: NoteId, space: SpaceId) => (gone.push(`moved to ${space}`), [{ id: 't0', noteId: ID }, { id: 't1', noteId: null }])
		},
		spaces: { observeSpaces: () => new StateFlow([]) },
		projects: {
			observeProjects: () => projects,
			ensure: async (space: SpaceId, name: string) => {
				if (name === 'Full') return null;
				const p = { id: `p${projects.value.length}`, space, name } as Project;
				projects.value = [...projects.value, p];
				return p;
			}
		},
		tasks: {
			observeNoteTasks: () => tasks,
			restore: async (before: Task[]) => void gone.push(`restored ${before.length}`),
			add: async (t: Task) => {
				const made = { ...t, id: `t${tasks.value.length}` as TaskId };
				tasks.value = [...tasks.value, made];
				return made;
			}
		},
		settings: { observeSettings: () => new StateFlow(DEFAULT_SETTINGS) },
		trash: { forget: async (entry: number) => void gone.push(`forgot ${entry}`) }
	} as unknown as AppContainer;
	return { app, note, edits, saves, tasks, projects, gone };
}

const settle = async () => {
	for (let i = 0; i < 10; i++) await Promise.resolve();
};

describe('a note being written, with a database that takes its time', () => {
	let db: ReturnType<typeof slowDatabase>;
	let vm: NoteViewModel;
	beforeEach(async () => {
		db = slowDatabase();
		vm = new NoteViewModel(db.app, ID);
		await settle();
	});
	afterEach(() => void vm.dispose());

	it('keeps the text written while its save is underway, and until the database gives it back', async () => {
		vm.setBody('Book the slot. Bring photos');
		void vm.flush();
		// the edit time comes before the note: what the phone's Chrome did, and the text went back to the old one
		db.edits.value = new Map([[ID, 1]]);
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Bring photos');

		db.saves[0].done();
		await settle();
		db.edits.value = new Map([[ID, 2]]);
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Bring photos');

		db.note.value = { ...NOTE, body: 'Book the slot. Bring photos' };
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Bring photos');
	});

	it('keeps what is typed after a save, whatever that save gives back', async () => {
		vm.setBody('one');
		void vm.flush();
		vm.setBody('one two');
		db.saves[0].done();
		db.note.value = { ...NOTE, body: 'one' };
		await settle();
		expect(vm.uiState.body).toBe('one two');
		void vm.flush();
		db.edits.value = new Map([[ID, 3]]);
		await settle();
		expect(vm.uiState.body).toBe('one two');
	});

	it('takes a change from elsewhere once its own is saved', async () => {
		vm.setBody('mine');
		void vm.flush();
		db.saves[0].done();
		await settle();
		db.note.value = { ...NOTE, body: 'mine' };
		await settle();
		db.note.value = { ...NOTE, body: 'from the phone' };
		await settle();
		expect(vm.uiState.body).toBe('from the phone');
	});

	it('waits for the text to land before a change of the note, and callers see the last write', async () => {
		vm.setBody('Latest text');
		const first = vm.flush();
		const adding = vm.addProject('Trip');
		let finished = false;
		const exporting = vm.flush().then(() => (finished = true));
		await settle();
		expect(db.saves).toHaveLength(1);
		expect(finished).toBe(false);
		db.saves[0].done();
		await first;
		await settle();
		expect(db.saves[1].note).toMatchObject({ projectId: 'p0', body: 'Latest text' });
		db.saves[1].done();
		await Promise.all([adding, exporting]);
		expect(vm.uiState.body).toBe('Latest text');
	});

	it('keeps unsaved text on a failed write and retries the latest edit', async () => {
		vm.setBody('Draft');
		const saving = vm.flush();
		vm.setBody('Draft 👩🏻‍💻 with the last keys');
		db.saves[0].fail();
		expect(await saving).toBe(false);
		await settle();
		expect(vm.uiState.body).toBe('Draft 👩🏻‍💻 with the last keys');
		expect(vm.uiState.saveFailed).toBe(true);
		const retry = vm.flush();
		expect(db.saves[1].note.body).toBe('Draft 👩🏻‍💻 with the last keys');
		db.saves[1].done();
		expect(await retry).toBe(true);
		await settle();
		expect(vm.uiState.saveFailed).toBe(false);
	});

	it('a failed save without further typing never brings the old body back', async () => {
		vm.setBody('Only version');
		const saving = vm.flush();
		db.saves[0].fail();
		expect(await saving).toBe(false);
		db.edits.value = new Map([[ID, 4]]);
		await settle();
		expect(vm.uiState.body).toBe('Only version');
	});

	it('joins what is being written with a change from elsewhere, before its save and during it', async () => {
		db.note.value = { ...NOTE, body: 'Book the slot.\n\nPhotos' };
		await settle();
		vm.setBody('Book the slot. Now\n\nPhotos');
		db.note.value = { ...NOTE, body: 'Book the slot.\n\nPhotos and stamps' };
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Now\n\nPhotos and stamps');

		// the save finds yet another change, and gives back the two joined; meanwhile one goes on writing
		const saving = vm.flush();
		expect(db.saves[0].note.body).toBe('Book the slot. Now\n\nPhotos and stamps');
		vm.setBody('Book the slot. Now, or later\n\nPhotos and stamps');
		db.saves[0].joined('Book the slot. Now\n\nPhotos, passport and stamps');
		await saving;
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Now, or later\n\nPhotos, passport and stamps');
		void vm.flush();
		expect(db.saves[1].note.body).toBe('Book the slot. Now, or later\n\nPhotos, passport and stamps');
	});

	it('joins them also when the save fails', async () => {
		vm.setBody('Book the slot. Now');
		const saving = vm.flush();
		db.note.value = { ...NOTE, body: 'Book the slot.\nFrom the phone' };
		db.saves[0].fail();
		await saving;
		await settle();
		expect(vm.uiState.body).toBe('Book the slot. Now\nFrom the phone');
	});

	it('is named after its text, unless the name is its own', async () => {
		const save = async (body: string) => {
			vm.setBody(body);
			const saving = vm.flush();
			const last = db.saves[db.saves.length - 1];
			last.done();
			await saving;
			db.note.value = last.note;
			await settle();
			return last.note.title;
		};
		// "Passport" was given on the phone: the text goes on without it
		expect(await save('# Visa appointment')).toBe('Passport');
		db.note.value = { ...NOTE, title: 'Book the slot', body: 'Book the slot' };
		await settle();
		expect(await save('# Visa appointment\nBring two photos')).toBe('Visa appointment');
		expect(await save('Bring two photos')).toBe('Bring two photos');
		// a day's note is its day
		db.note.value = { ...NOTE, title: '2026-11-04', body: '' };
		await settle();
		expect(await save('# Morning')).toBe('2026-11-04');
	});

	it('makes tasks of its lines, that stay, each once', async () => {
		db.note.value = { ...NOTE, projectId: 'p1' as Note['projectId'], tags: ['admin'] };
		await settle();
		const text = '# Visa\n- [ ] call the **office**\n- [x] print the form\nwords';
		expect(await vm.makeTasks(text, 0, 0)).toBe('Write something to do on the line first');
		expect(await vm.makeTasks(text, 1, 1)).toBe('Task made: “Call the office”');
		expect(db.tasks.value[0]).toMatchObject({ noteId: ID, projectId: 'p1', space: 's1', done: false, source: '- [ ] call the **office**', tags: ['admin'] });
		expect(await vm.makeTasks(text, 1, 1)).toBe('Already linked to this note');
		expect(await vm.makeTasks(text, 0, 3)).toBe('2 tasks made');
		expect(db.tasks.value.map((t) => [t.title, t.done])).toEqual([['Call the office', false], ['Print the form', true], ['Words', false]]);
		expect(vm.uiState.body).toBe('Book the slot.');
		expect(db.saves).toHaveLength(0);
	});

	it('takes a task written among the linked ones', async () => {
		expect(await vm.addLinkedTask('  ')).toBe(false);
		expect(await vm.addLinkedTask('buy stamps tomorrow !!')).toBe(true);
		expect(db.tasks.value[0]).toMatchObject({ title: 'Buy stamps', noteId: ID, source: '', day: TODAY + 1 });
		expect(await vm.addLinkedTask('Buy stamps')).toBe(false);
	});

	it('goes to another space with its tasks, and back', async () => {
		db.note.value = { ...NOTE, projectId: 'p0' as ProjectId };
		await settle();
		vm.setBody('Book the slot today.');
		const going = vm.setSpace('s2' as SpaceId);
		await settle();
		// what was being written is saved first
		expect(db.saves[0].note.body).toBe('Book the slot today.');
		db.saves[0].done();
		const moved = await going;
		expect(moved?.tasks).toBe(1);
		expect(db.gone).toEqual(['moved to s2']);
		db.note.value = { ...NOTE, body: 'Book the slot today.', space: 's2' as SpaceId, projectId: null };
		const back = moved!.undo();
		await settle();
		expect(db.saves[1].note).toMatchObject({ space: NOTE.space, projectId: 'p0', body: 'Book the slot today.' });
		db.saves[1].done();
		await back;
		expect(db.gone).toEqual(['moved to s2', 'restored 2']);
	});

	it('is in one project at a time, or in none', async () => {
		const put = async (work: Promise<unknown>) => {
			await settle();
			const last = db.saves[db.saves.length - 1];
			last.done();
			await work;
			db.note.value = last.note;
			await settle();
			return projectOfNote(last.note.space, last.note.projectId, last.note.tags, db.projects.value)?.name;
		};
		expect(await put(vm.addProject('Trip'))).toBe('Trip');
		expect(await put(vm.addProject('Paperwork'))).toBe('Paperwork');
		expect(await put(vm.setProject('p0' as ProjectId))).toBe('Trip');
		expect(await put(vm.setProject(null))).toBeUndefined();
		expect(await vm.addProject('Full')).toBe(false);
	});
});

describe('a note just made', () => {
	const left = async (note: Partial<Note>, isNew = true, tasks: Task[] = []) => {
		const db = slowDatabase();
		db.note.value = { ...NOTE, title: 'New note', body: '', ...note };
		db.tasks.value = tasks;
		const vm = new NoteViewModel(db.app, ID, isNew);
		await settle();
		await vm.dispose();
		return db.gone;
	};
	it('left empty was never there', async () => {
		expect(await left({})).toEqual(['deleted', 'forgot 7']);
	});
	it('stays with anything in it', async () => {
		expect(await left({ body: 'x', title: 'x' })).toEqual([]);
		expect(await left({ title: '2026-11-04' })).toEqual([]);
		expect(await left({}, true, [{ id: 't1' } as Task])).toEqual([]);
		// opened from the list, it was there
		expect(await left({}, false)).toEqual([]);
	});
});
