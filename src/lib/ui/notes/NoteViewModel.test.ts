import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { AppContainer } from '$lib/app/AppContainer';
import { StateFlow } from '$lib/data/Flow';
import type { NoteId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { NoteViewModel } from './NoteViewModel.svelte';

const ID = 'n1' as NoteId;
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
	const saves: { note: Note; done: () => void; fail: () => void }[] = [];
	const app = {
		clock: { nowMs: () => 1_000, today: () => 0, now: () => null },
		notes: {
			observeNote: () => note,
			observeEdits: () => edits,
			update: (n: Note) => new Promise<Note>((resolve, reject) => saves.push({ note: n, done: () => resolve(n), fail: () => reject(new Error('disk full')) })),
			commit: async () => {},
			toggleTodo: async (n: Note) => void toggled.push(n.body)
		},
		spaces: { observeSpaces: () => new StateFlow([]) },
		projects: { observeProjects: () => new StateFlow([]) },
		tasks: { observeNoteTasks: () => new StateFlow([]) }
	} as unknown as AppContainer;
	const toggled: string[] = [];
	return { app, note, edits, saves, toggled };
}

const settle = async () => {
	for (let i = 0; i < 5; i++) await Promise.resolve();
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

	it('waits for the body to land before renaming, and callers see the last write', async () => {
		vm.setBody('Latest text');
		const first = vm.flush();
		const renaming = vm.rename('Trip');
		let finished = false;
		const exporting = vm.flush().then(() => (finished = true));
		await settle();
		expect(db.saves).toHaveLength(1);
		expect(finished).toBe(false);
		db.saves[0].done();
		await first;
		await settle();
		expect(db.saves[1].note).toMatchObject({ title: 'Trip', body: 'Latest text' });
		expect(finished).toBe(false);
		db.saves[1].done();
		await Promise.all([renaming, exporting]);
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

	it('ticks a to-do on the text as it was saved a moment ago', async () => {
		vm.setBody('- [ ] photos\n- [ ] stamps');
		const ticking = vm.toggleTodo(1);
		db.saves[0].done();
		await ticking;
		expect(db.toggled).toEqual(['- [ ] photos\n- [ ] stamps']);
	});

	it('leaves the title as it is being typed, with its space at the end', async () => {
		vm.setTitle('Passport and ');
		void vm.flush();
		db.saves[0].done();
		await settle();
		db.note.value = { ...NOTE, title: 'Passport and' };
		await settle();
		expect(vm.uiState.title).toBe('Passport and ');
	});
});
