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
	const saves: { note: Note; done: () => void; joined: (body: string) => void; fail: () => void }[] = [];
	const app = {
		clock: { nowMs: () => 1_000, today: () => 0, now: () => null },
		notes: {
			observeNote: () => note,
			observeEdits: () => edits,
			update: (n: Note) => new Promise<Note>((resolve, reject) => saves.push({ note: n, done: () => resolve(n), joined: (body) => resolve({ ...n, body }), fail: () => reject(new Error('disk full')) })),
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

	it('keeps the saved title stable when editing the body, unless the first line is an H1', async () => {
		// Initially matches first line ("Book the slot.") — once saved, editing the body keeps that title stable
		db.note.value = { ...NOTE, title: 'Book the slot.', body: 'Book the slot.' };
		await settle();
		vm.setBody('Completely different first line');
		const p1 = vm.flush();
		expect(db.saves[0].note.title).toBe('Book the slot.');
		db.saves[0].done();
		await p1;
		await settle();
		expect(vm.uiState.title).toBe('Book the slot.');
		expect(vm.uiState.leadingH1).toBe(false);

		// Adding a leading "# H1" makes the title coincide with that heading
		vm.setBody('# Visa appointment\nBring two photos');
		const p2 = vm.flush();
		expect(db.saves[1].note.title).toBe('Visa appointment');
		db.saves[1].done();
		await p2;
		await settle();
		expect(vm.uiState.title).toBe('Visa appointment');
		expect(vm.uiState.leadingH1).toBe(true);

		// Updating the leading H1 updates the title live
		vm.setBody('# Passport renewal plan\nBring two photos');
		await settle();
		expect(vm.uiState.title).toBe('Passport renewal plan');
		const p3 = vm.flush();
		expect(db.saves[2].note.title).toBe('Passport renewal plan');
		db.saves[2].done();
		await p3;

		// Removing the leading H1 leaves that last title stable
		vm.setBody('Just plain text now');
		const p4 = vm.flush();
		expect(db.saves[3].note.title).toBe('Passport renewal plan');
		db.saves[3].done();
		await p4;
		await settle();
		expect(vm.uiState.leadingH1).toBe(false);
		expect(vm.uiState.title).toBe('Passport renewal plan');

		// Explicit rename overrides even a note that starts with a leading H1
		db.note.value = { ...NOTE, title: 'The long one', body: '# The long one\n\nBody' };
		await settle();
		expect(vm.uiState.leadingH1).toBe(true);
		const p5 = vm.rename('Another name');
		expect(db.saves[4].note.title).toBe('Another name');
		db.saves[4].done();
		db.note.value = { ...NOTE, title: 'Another name', body: '# The long one\n\nBody' };
		await p5;
		await settle();
		expect(vm.uiState.title).toBe('Another name');

		// ...and stays as the text goes on, even with the H1 changed: the name was chosen over it
		vm.setBody('# The long one, longer\n\nBody');
		await settle();
		expect(vm.uiState.title).toBe('Another name');
		expect(vm.uiState.leadingH1).toBe(false);
		const p6 = vm.flush();
		expect(db.saves[5].note.title).toBe('Another name');
		db.saves[5].done();
		await p6;
	});
});
