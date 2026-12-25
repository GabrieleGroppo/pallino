import { beforeEach, describe, expect, it } from 'vitest';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { insertNote, insertTask, updateNote } from '$lib/data/local/codecs';
import { memoryDb, rows, run } from '$lib/data/local/testing/memoryDb';
import { LocalStore } from '$lib/data/local/LocalStore';
import { memoryDatabase } from '$lib/data/local/testing/memoryDatabase';
import { SqliteSpaceRepository, spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { dayClock } from '$lib/data/time/Clock';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import type { Note } from '$lib/data/notes/Note';
import type { RemoteNote, RemoteProject, RemoteSpace, RemoteTask, SyncDelta } from '../SyncExchange';
import { SqliteSyncStore } from './SqliteSyncStore';

/*
 * The store's rules for what the account sends (the app's ProjectSyncTest, NoteSyncMarksTest, TaskSyncTest, the cases
 * a real server makes hard to reach), on a database in memory, with answers written by hand.
 */

const ACCOUNT = 'http://cloud|u1';
const SPACE = '10000000-0000-4000-8000-000000000001' as SpaceId;
const ME = 'aaaaaaaa-0000-4000-8000-000000000001';
const ANNA = 'aaaaaaaa-0000-4000-8000-000000000002';
const N1 = '20000000-0000-4000-8000-000000000001';
const T1 = '30000000-0000-4000-8000-000000000001';
const T2 = '30000000-0000-4000-8000-000000000002';

const task = (id: string, title: string): Task => ({
	id: id as TaskId,
	space: SPACE,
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
	reminders: []
});

type Db = Awaited<ReturnType<typeof memoryDb>>;
let db: Db;
let store: SqliteSyncStore;
let ids = 0;

const delta = (more: Partial<SyncDelta> = {}): SyncDelta => ({
	revision: 10,
	nextSince: 10,
	more: false,
	page: null,
	epoch: 'e1',
	until: 10,
	projects: [],
	deleted: [],
	notes: [],
	deletedNotes: [],
	tasks: [],
	deletedTasks: [],
	outcomes: [],
	spaces: {
		spaces: [
			{
				id: SPACE,
				name: 'Casa',
				palette: 1,
				prompt: '',
				updatedAt: '2026-11-16T10:00:00Z',
				owned: true,
				sharing: {
					membershipId: ME,
					owner: 'ada',
					members: [
						{ id: ME, name: 'Ada', role: 'owner' },
						{ id: ANNA, name: 'Anna', role: 'member' }
					]
				}
			}
		],
		deleted: [],
		rejected: []
	},
	...more
});
const remoteNote = (more: Partial<RemoteNote> = {}): RemoteNote => ({
	id: N1,
	spaceId: SPACE,
	projectId: null,
	updatedAt: '2026-11-16T10:00:00Z',
	revision: 5,
	data: { schema: 1, type: 'note', pinned: false, archived: false, tags: [] },
	textRevision: 5,
	text: { title: 'From the account', body: 'remote body', updatedAt: '2026-11-16T10:00:00Z', blobs: [] },
	...more
});
const remoteTask = (more: Partial<RemoteTask> = {}): RemoteTask => ({
	id: T1,
	spaceId: SPACE,
	projectId: null,
	noteId: null,
	parentId: null,
	updatedAt: '2026-11-16T10:00:00Z',
	revision: 6,
	data: { schema: 1, title: 'Remote task', who: ME },
	...more
});
const apply = (d: SyncDelta, sent: { notes?: never[]; tasks?: never[] } = {}) =>
	store.transaction(() => store.apply(ACCOUNT, store.readSpaces(), [], d, false, sent.notes ?? [], sent.tasks ?? []), true).value;
const tasks = () => rows<{ id: string; title: string; who: string; parent_id: string | null }>(db, 'SELECT id, title, who, parent_id FROM tasks ORDER BY position');
const noteSync = (id = N1) => rows<Record<string, unknown>>(db, 'SELECT * FROM note_sync WHERE note_id = ?', [id])[0];

beforeEach(async () => {
	db = await memoryDb();
	store = new SqliteSyncStore(db, () => `40000000-0000-4000-8000-${String(++ids).padStart(12, '0')}`);
	run(db, spaceStatements({ id: SPACE, name: 'Casa', palette: 1, prompt: '', people: [] }, 0));
	store.transaction(() => {
		store.forAccount(ACCOUNT);
		store.assignSpaces([]);
	});
	apply(delta());
});

describe('applying what the account sends', () => {
	it('is idempotent: the same page twice, or an older one, changes nothing', () => {
		apply(delta({ notes: [remoteNote()], tasks: [remoteTask()] }));
		const before = JSON.stringify([rows(db, 'SELECT * FROM notes'), rows(db, 'SELECT * FROM note_bodies'), rows(db, 'SELECT * FROM task_sync')]);
		apply(delta({ notes: [remoteNote()], tasks: [remoteTask()] }));
		apply(delta({ notes: [remoteNote({ revision: 3, textRevision: 3, text: { title: 'Old', body: 'old', updatedAt: 'x', blobs: [] } })] }));
		expect(JSON.stringify([rows(db, 'SELECT * FROM notes'), rows(db, 'SELECT * FROM note_bodies'), rows(db, 'SELECT * FROM task_sync')])).toBe(before);
		expect(rows(db, 'SELECT * FROM note_sync WHERE pending OR text_pending')).toEqual([]);
	});

	it('a text that comes while one is being written here is joined to it, and the header comes; one changed here stays, until the account answers what goes', () => {
		apply(delta({ notes: [remoteNote({ text: { title: 'From the account', body: 'one\n\ntwo', updatedAt: 'x', blobs: [] } })] }));
		const [n] = rows<{ id: string }>(db, 'SELECT id FROM notes');
		const here: Note = { id: n.id as NoteId, space: SPACE, title: 'From the account', body: 'one\n\ntwo, typed here', pinned: false, tags: [], projectId: null, type: 'note', archived: false, createdAt: null };
		run(db, updateNote(here));
		apply(delta({ notes: [remoteNote({ revision: 7, textRevision: 7, data: { pinned: true }, text: { title: 'Other', body: 'one, from there\n\ntwo', updatedAt: 'y', blobs: [] } })] }));
		expect(rows(db, 'SELECT body FROM note_bodies')).toEqual([{ body: 'one, from there\n\ntwo, typed here' }]);
		expect(rows(db, 'SELECT title, pinned FROM notes')).toEqual([{ title: 'Other', pinned: 1 }]);
		expect(noteSync()).toMatchObject({ text_pending: 1, pending: 0, base_revision: 7, text_base_revision: 7, text_base: 'Other\none, from there\n\ntwo' });
		run(db, updateNote({ ...here, title: 'Other', body: 'one, from there\n\ntwo, typed here', pinned: true, archived: true }));
		apply(delta({ notes: [remoteNote({ revision: 9, textRevision: 7, data: { pinned: false }, text: null })] }));
		expect(rows(db, 'SELECT pinned, archived FROM notes')).toEqual([{ pinned: 1, archived: 1 }]);
		// it hasn't seen the account's: the later of the two stays there
		expect(noteSync()).toMatchObject({ pending: 1, base_revision: 7 });
	});

	it('without the text the two came from, the one here stays and goes as one that has not seen the account’s', () => {
		apply(delta({ notes: [remoteNote()] }));
		const here = { id: N1 as NoteId, space: SPACE, title: 'From the account', pinned: false, tags: [], projectId: null, type: 'note' as const, archived: false, createdAt: null };
		run(db, updateNote({ ...here, body: 'typed here' }));
		run(db, [{ sql: 'UPDATE note_sync SET text_base = NULL' }]);
		const theirs = delta({ notes: [remoteNote({ revision: 7, textRevision: 7, text: { title: 'Other', body: 'other', updatedAt: 'y', blobs: [] } })] });
		expect(store.joinsTexts(theirs)).toBe(false);
		apply(theirs);
		expect(rows(db, 'SELECT body FROM note_bodies')).toEqual([{ body: 'typed here' }]);
		expect(noteSync()).toMatchObject({ text_pending: 1, base_revision: 7, text_base_revision: 5 });
	});

	it('the same words come from the account: nothing is left to send', () => {
		apply(delta({ notes: [remoteNote()] }));
		run(db, updateNote({ id: N1 as NoteId, space: SPACE, title: 'From the account', body: 'same', pinned: false, tags: [], projectId: null, type: 'note', archived: false, createdAt: null }));
		const theirs = delta({ notes: [remoteNote({ revision: 7, textRevision: 7, text: { title: 'From the account', body: 'same', updatedAt: 'y', blobs: [] } })] });
		expect(store.joinsTexts(theirs)).toBe(true);
		apply(theirs);
		expect(noteSync()).toMatchObject({ text_pending: 0, text_base_revision: 7, text_base: null });
	});

	it('who: this account’s membership is "me", another member is their name and a person of the space', () => {
		apply(delta({ tasks: [remoteTask(), remoteTask({ id: T2, data: { title: 'For Anna', who: ANNA } })] }));
		expect(tasks().map((t) => [t.title, t.who]).sort()).toEqual([
			['For Anna', 'Anna'],
			['Remote task', 'me']
		]);
		expect(rows(db, 'SELECT name FROM people')).toEqual([{ name: 'Anna' }]);
		// unchanged here, it goes back as it came
		expect(store.transaction(() => store.prepareTasks()).value).toEqual([]);
	});

	it('a subtask whose parent comes in a later round is skipped, not stuck', () => {
		const ok = apply(delta({ until: 5, tasks: [remoteTask({ id: T2, parentId: T1, revision: 9 })] }));
		expect(ok).toBe(true);
		expect(tasks()).toEqual([]);
	});

	it('deleted on the account: into the trash, its subtask stays without a parent', () => {
		apply(delta({ tasks: [remoteTask(), remoteTask({ id: T2, parentId: T1, revision: 7, data: { title: 'Child' } })] }));
		expect(tasks().find((t) => t.id === T2)?.parent_id).toBe(T1);
		apply(delta({ deletedTasks: [{ id: T1, spaceId: SPACE, deletedAt: '2026-11-16T11:00:00Z', revision: 8 }] }));
		expect(tasks().map((t) => [t.id, t.parent_id])).toEqual([[T2, null]]);
		expect(rows<{ label: string }>(db, 'SELECT label FROM trash').map((t) => t.label)).toEqual(['Task “Remote task”']);
		// what the account deleted isn't a deletion to send back
		expect(rows(db, 'SELECT pending FROM task_sync WHERE task_id = ?', [T1])).toEqual([{ pending: 0 }]);
	});
});

describe('outcomes', () => {

	it('invalid: kept here, not sent again until it changes', () => {
		run(db, insertTask(task(T1, 'x')));
		const sent = store.transaction(() => store.prepareTasks()).value;
		expect(sent).toHaveLength(1);
		store.transaction(
			() =>
				store.apply(
					ACCOUNT,
					store.readSpaces(),
					[],
					delta({
						outcomes: [{ kind: 'task', id: T1, code: 'invalid', reason: 'data', project: null, note: null, task: null, deleted: null, missingBlobs: [] }]
					}),
					false,
					[],
					sent
				),
			true
		);
		expect(store.state().refused).toEqual([{ kind: 'task', id: T1, name: 'x', reason: 'data' }]);
		expect(store.transaction(() => store.prepareTasks()).value).toEqual([]);
		run(db, [{ sql: "UPDATE tasks SET title = 'fixed' WHERE id = ?", bind: [T1] }]);
		expect(store.state().refused).toEqual([]);
		expect(store.transaction(() => store.prepareTasks()).value).toHaveLength(1);
	});

	it('id_taken: the note gets a new id, with the tasks that point to it, and goes again', () => {
		const n: Note = { id: N1 as NoteId, space: SPACE, title: 'Mine', body: 'b', pinned: false, tags: [], projectId: null, type: 'note', archived: false, createdAt: null };
		run(db, [...insertNote(n), ...insertTask({ ...task(T1, 'linked'), noteId: N1 as NoteId })]);
		const sent = store.transaction(() => store.prepareNotes(new Date(Date.now() + 60_000).toISOString())).value;
		store.transaction(
			() =>
				store.apply(
					ACCOUNT,
					store.readSpaces(),
					[],
					delta({ outcomes: [{ kind: 'note', id: N1, code: 'id_taken', reason: null, project: null, note: null, task: null, deleted: null, missingBlobs: [] }] }),
					false,
					sent
				),
			true
		);
		const [renamed] = rows<{ id: string }>(db, 'SELECT id FROM notes');
		expect(renamed.id).not.toBe(N1);
		expect(rows(db, 'SELECT note_id FROM tasks')).toEqual([{ note_id: renamed.id }]);
		expect(noteSync(renamed.id)).toMatchObject({ pending: 1, text_pending: 1, base_revision: 0 });
		expect(rows(db, 'SELECT pending FROM task_sync WHERE task_id = ?', [T1])).toEqual([{ pending: 1 }]);
	});
});

describe('the pictures added here', () => {
	const H = 'ab'.repeat(32);
	const OTHER = 'cd'.repeat(32);
	const note = (body: string): Note => ({ id: N1 as NoteId, space: SPACE, title: 'Mine', body, pinned: false, tags: [], projectId: null, type: 'note', archived: false, createdAt: null });
	const added = (hash: string) => [{ sql: 'INSERT INTO attachments (hash, mime, width, height, bytes, created_at) VALUES (?, ?, 10, 20, 300, ?)', bind: [hash, 'image/jpeg', '2026-11-16T10:00:00Z'] }];
	const uploads = () => store.transaction(() => store.uploads()).value;
	const blobs = () => rows<{ hash: string; state: string }>(db, 'SELECT hash, state FROM blob_sync ORDER BY hash').map((r) => [r.hash.slice(0, 2), r.state]);

	it('go once the note that shows them is here and its space on the account: those only, and once', () => {
		run(db, added(H));
		expect(uploads()).toEqual([]);
		// another's picture, that only the account has, isn't this browser's to send
		run(db, insertNote(note(`![](img/${H}.jpg)\n\n![](img/${OTHER}.webp)`)));
		expect(uploads()).toEqual([{ space: SPACE, remoteSpace: SPACE, file: `${H}.jpg` }]);
		const [mine] = uploads();
		store.transaction(() => store.pictureHeld(mine));
		expect(uploads()).toEqual([]);
		expect(blobs()).toEqual([['ab', 'held']]);
	});

	it('are declared with their size, and not taken for the account’s when the note comes back', () => {
		run(db, [...added(H), ...insertNote(note(`![](img/${H}.jpg)`))]);
		const sent = store.transaction(() => store.prepareNotes(new Date(Date.now() + 60_000).toISOString())).value;
		expect(sent[0].blobs).toEqual([{ file: `${H}.jpg`, width: 10, height: 20, bytes: 300 }]);
		// a note of the account that shows it too (written on the phone, say), next to one only the account has
		const N2 = '20000000-0000-4000-8000-000000000002';
		const body = `![](img/${H}.jpg)\n![](img/${OTHER}.webp)`;
		const told = [
			{ file: `${H}.jpg`, width: 10, height: 20, bytes: 300 },
			{ file: `${OTHER}.webp`, width: 1, height: 2, bytes: 3 }
		];
		apply(delta({ notes: [remoteNote({ id: N2, text: { title: 'Theirs', body, updatedAt: '2026-11-16T10:00:00Z', blobs: told } })] }));
		expect(blobs()).toEqual([['cd', 'remote']]);
		expect(uploads().map((u) => u.file)).toEqual([`${H}.jpg`]);
	});

	it('that the account says it is missing go again; refused ones don’t', () => {
		run(db, [...added(H), ...added(OTHER), ...insertNote(note(`![](img/${H}.jpg)\n![](img/${OTHER}.jpg)`))]);
		const [a, b] = uploads();
		store.transaction(() => {
			store.pictureHeld(a);
			store.pictureRefused(b, 'quota_exceeded');
		});
		expect(uploads()).toEqual([]);
		store.transaction(
			() => store.apply(ACCOUNT, store.readSpaces(), [], delta({ outcomes: [{ kind: 'note', id: N1, code: 'settled', reason: null, project: null, note: null, task: null, deleted: null, missingBlobs: [H, OTHER] }] }), false),
			true
		);
		expect(uploads()).toEqual([a]);
	});

	it('are what the note shows now: a line taken off takes the picture with it', () => {
		run(db, [...added(H), ...insertNote(note(`![](img/${H}.jpg)`))]);
		run(db, updateNote(note('no picture any more')));
		expect(rows(db, 'SELECT * FROM note_attachments')).toEqual([]);
		expect(uploads()).toEqual([]);
	});
});

describe('a project’s icon', () => {
	const P1 = '50000000-0000-4000-8000-000000000001';
	const remoteProject = (more: Partial<RemoteProject> = {}): RemoteProject => ({
		id: P1,
		spaceId: SPACE,
		name: 'Thesis',
		updatedAt: '2026-11-16T10:00:00Z',
		revision: 3,
		icon: null,
		...more
	});
	const projects = () => rows<{ name: string; icon: string }>(db, 'SELECT name, icon FROM projects');
	const iconsKept = () => rows(db, "SELECT value FROM meta WHERE key = 'sync_project_icons'");

	it('from the account: none (a server from before icons) leaves the one here, even on a rename; empty takes it off', () => {
		apply(delta({ projects: [remoteProject({ icon: 'school' })] }));
		expect(projects()).toEqual([{ name: 'Thesis', icon: 'school' }]);
		apply(delta({ projects: [remoteProject({ name: 'Tesi', revision: 4 })] }));
		expect(projects()).toEqual([{ name: 'Tesi', icon: 'school' }]);
		apply(delta({ projects: [remoteProject({ name: 'Tesi', revision: 5, icon: 'future-key' })] }));
		expect(projects()).toEqual([{ name: 'Tesi', icon: 'future-key' }]);
		apply(delta({ projects: [remoteProject({ name: 'Tesi', revision: 6, icon: '' })] }));
		expect(projects()).toEqual([{ name: 'Tesi', icon: '' }]);
		expect(rows(db, 'SELECT pending FROM project_sync')).toEqual([{ pending: 0 }]);
	});

	it('a new project from the account takes its icon, or none', () => {
		apply(delta({ projects: [remoteProject({ icon: 'plane' }), remoteProject({ id: '50000000-0000-4000-8000-000000000002', name: 'Home' })] }));
		expect(projects()).toEqual([
			{ name: 'Thesis', icon: 'plane' },
			{ name: 'Home', icon: '' }
		]);
	});

	it('whether the server keeps them is kept per account, without rewinding the cursor', () => {
		store.transaction(() => store.startKinds(['project'], true));
		expect(iconsKept()).toEqual([{ value: '1' }]);
		expect(store.cursor()).toBe(10);
		store.transaction(() => store.startKinds(['project'], false));
		expect(iconsKept()).toEqual([]);
		store.transaction(() => store.startKinds(['project'], true));
		store.transaction(() => store.forget());
		expect(iconsKept()).toEqual([]);
	});

	it('goes with the project; changed again while on its way, the answer doesn’t take it back', () => {
		store.transaction(() => store.startKinds(['project'], true));
		apply(delta({ projects: [remoteProject({ icon: 'school' })] }));
		run(db, [{ sql: "UPDATE projects SET icon = 'book'" }]);
		const sent = store.transaction(() => store.prepareProjects()).value;
		expect(sent).toMatchObject([{ remoteId: P1, local: { name: 'Thesis', icon: 'book' } }]);
		run(db, [{ sql: "UPDATE projects SET icon = 'code'" }]);
		const outcome = { kind: 'project', id: P1, code: 'applied', reason: null, project: remoteProject({ revision: 4, icon: 'book' }), note: null, task: null, deleted: null, missingBlobs: [] };
		store.transaction(() => store.apply(ACCOUNT, store.readSpaces(), sent, delta({ outcomes: [outcome] }), false, [], []), true);
		expect(projects()).toEqual([{ name: 'Thesis', icon: 'code' }]);
		expect(rows(db, 'SELECT pending FROM project_sync')).toEqual([{ pending: 1 }]);
	});
});

describe('the look of a space someone else shares', () => {
	const KINDS = ['project', 'note', 'task'];
	/** Casa as another account shares it with this one. */
	const casa = (more: Partial<RemoteSpace> = {}) => {
		const [space] = delta().spaces.spaces;
		return delta({ spaces: { spaces: [{ ...space, owned: false, look: null, ...more }], deleted: [], rejected: [] } });
	};
	const palette = () => rows<{ palette: number }>(db, 'SELECT palette FROM spaces WHERE id = ?', [SPACE])[0].palette;
	const kept = () => JSON.parse(store.meta('space_looks') ?? '{}');
	const toSend = () => store.readSpaces().spaces.find((s) => s.id === SPACE)?.look;
	const answer = (sent: ReturnType<SqliteSyncStore['readSpaces']>, d: SyncDelta) => store.transaction(() => store.apply(ACCOUNT, sent, [], d, false), true);
	let spaces: SqliteSpaceRepository;

	const shared = (looks = true) => {
		store.transaction(() => store.startKinds(KINDS, true, looks));
		apply(casa());
		spaces = new SqliteSpaceRepository(new LocalStore(memoryDatabase(db), dayClock(0)));
	};

	it('chosen here it is seen at once, waits to go, and stands once the account has it', async () => {
		shared();
		expect(store.sharing()[0]).toMatchObject({ role: 'member', ownLook: true });
		expect(await spaces.setLook(SPACE, 5)).toBe(true);
		expect(palette()).toBe(5);
		expect(store.state().pending.spaces).toBe(true);
		const sent = store.readSpaces();
		expect(sent.spaces[0]).toMatchObject({ pending: true, look: { palette: 5 } });
		answer(sent, casa({ palette: 5, look: sent.spaces[0].look }));
		expect(palette()).toBe(5);
		expect(kept()).toEqual({ [SPACE]: { palette: 5, at: sent.spaces[0].look!.updatedAt, pending: false } });
		expect(store.state().pending.spaces).toBe(false);
		expect(toSend()).toBeUndefined();
	});

	it('an answer that knows nothing of it, or of the one before, doesn’t take it back', async () => {
		shared();
		await spaces.setLook(SPACE, 5);
		const first = store.readSpaces();
		// the owner renames the space meanwhile: the name comes, the choice stays and still has to go
		answer({ ...first, spaces: [] }, casa({ name: 'Home', updatedAt: '2099-01-01T00:00:00Z' }));
		expect(rows(db, 'SELECT name, palette FROM spaces')).toEqual([{ name: 'Home', palette: 5 }]);
		expect(toSend()).toMatchObject({ palette: 5 });
		expect(store.state().pending.spaces).toBe(true);
		// changed again while the first was on its way
		const sent = store.readSpaces();
		await new Promise((r) => setTimeout(r, 5));
		await spaces.setLook(SPACE, 7);
		answer(sent, casa({ name: 'Home', palette: 5, look: sent.spaces[0].look, updatedAt: '2099-01-01T00:00:00Z' }));
		expect(palette()).toBe(7);
		expect(toSend()).toMatchObject({ palette: 7 });
		expect(store.state().pending.spaces).toBe(true);
	});

	it('one chosen later on another device wins, and the account’s answer to what went stands', async () => {
		shared();
		await spaces.setLook(SPACE, 5);
		const later = { palette: 3, updatedAt: '2099-01-01T00:00:00Z' };
		answer({ ...store.readSpaces(), spaces: [] }, casa({ palette: 3, look: later, updatedAt: '2099-01-01T00:00:00Z' }));
		expect(palette()).toBe(3);
		expect(kept()).toEqual({ [SPACE]: { palette: 3, at: later.updatedAt, pending: false } });
		expect(toSend()).toBeUndefined();
	});

	it('without one, the owner’s colour is followed; in one’s own space there is none to choose', async () => {
		shared();
		apply(casa({ palette: 4, updatedAt: '2026-11-17T10:00:00Z' }));
		expect(palette()).toBe(4);
		expect(kept()).toEqual({});
		apply(delta());
		expect(store.sharing()[0]).toMatchObject({ role: 'owner', ownLook: false });
		expect(await spaces.setLook(SPACE, 5)).toBe(false);
	});

	it('a server without looks: none can be chosen, and nothing of one goes', async () => {
		shared(false);
		expect(store.sharing()[0]).toMatchObject({ role: 'member', ownLook: false });
		expect(await spaces.setLook(SPACE, 5)).toBe(false);
		expect(palette()).toBe(1);
		// chosen while the server took them, which then went back to an older version: kept, and sent when it takes them again
		store.transaction(() => store.startKinds(KINDS, true, true));
		await spaces.setLook(SPACE, 6);
		store.transaction(() => store.startKinds(KINDS, true, false));
		expect(toSend()).toBeUndefined();
		answer(store.readSpaces(), casa({ look: undefined }));
		expect(kept()[SPACE]).toMatchObject({ palette: 6, pending: true });
		store.transaction(() => store.startKinds(KINDS, true, true));
		expect(store.state().pending.spaces).toBe(true);
		expect(toSend()).toMatchObject({ palette: 6 });
	});

	it('not the colour another space here has; its people and place stay; out of the space or the account it goes', async () => {
		shared();
		run(db, spaceStatements({ id: 'p' as SpaceId, name: 'Personal', palette: 2, prompt: '', people: [] }, 1));
		const people = rows(db, 'SELECT * FROM people');
		expect(await spaces.setLook(SPACE, 2)).toBe(false);
		expect(await spaces.setLook(SPACE, 8)).toBe(false);
		expect(await spaces.setLook(SPACE, 5)).toBe(true);
		expect(rows(db, 'SELECT * FROM people')).toEqual(people);
		store.transaction(() => store.reset());
		expect(toSend()).toMatchObject({ palette: 5 });
		apply(delta({ spaces: { spaces: [], deleted: [{ id: SPACE, deletedAt: '2099-01-01T00:00:00Z', reason: 'left' }], rejected: [] } }));
		expect(kept()).toEqual({});
		store.transaction(() => store.forget());
		expect(store.meta('space_looks')).toBeNull();
	});
});

describe('the account’s history', () => {
	it('a reset keeps the data and the ids, and sends everything again from base 0', () => {
		apply(delta({ notes: [remoteNote()], tasks: [remoteTask()] }));
		store.transaction(() => store.reset());
		expect(store.cursor()).toBe(0);
		expect(store.initialized()).toBe(false);
		expect(rows(db, 'SELECT base_revision, pending FROM task_sync')).toEqual([{ base_revision: 0, pending: 1 }]);
		expect(rows(db, 'SELECT base_revision, text_base_revision, pending, text_pending FROM note_sync')).toEqual([
			{ base_revision: 0, text_base_revision: 0, pending: 1, text_pending: 1 }
		]);
		expect(rows(db, 'SELECT COUNT(*) AS n FROM tasks')).toEqual([{ n: 1 }]);
	});

	it('out of a shared space: what is on the account goes without the trash, what only this browser had to the trash', () => {
		run(db, spaceStatements({ id: 'p' as SpaceId, name: 'Personal', palette: 0, prompt: '', people: [] }, 1));
		apply(delta({ tasks: [remoteTask()] }));
		run(db, insertTask(task(T2, 'Only here')));
		apply(delta({ spaces: { spaces: [], deleted: [{ id: SPACE, deletedAt: '2026-11-16T12:00:00Z', reason: 'removed' }], rejected: [] } }));
		expect(rows(db, 'SELECT name FROM spaces')).toEqual([{ name: 'Personal' }]);
		expect(tasks()).toEqual([]);
		const [entry] = rows<{ label: string; data: string }>(db, 'SELECT label, data FROM trash');
		expect(entry.label).toMatch(/Space “Casa”/);
		expect(JSON.parse(entry.data).tasks.map((t: { title: string }) => t.title).sort()).toEqual(['Only here', 'Remote task']);
		expect(rows(db, 'SELECT * FROM task_sync')).toEqual([]);
	});
});
