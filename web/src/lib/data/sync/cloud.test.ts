import { describe, expect, it } from 'vitest';
import { LocalStore } from '$lib/data/local/LocalStore';
import { memoryDatabase } from '$lib/data/local/testing/memoryDatabase';
import { SqliteSpaceRepository } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { ME } from '$lib/data/tasks/Task';
import { dayClock } from '$lib/data/time/Clock';
import { VersionsApi } from '$lib/data/notes/remote/VersionsApi';
import { kotlinCore } from '$lib/logic/core/kotlinCore';
import { isoDateTime, parseIsoDateTime } from '$lib/logic/time';
import { TestClient, someone } from './testing/TestClient';

/*
 * The web's sync against a real Pallino Cloud (the app's CloudServerSyncTest): TEST_CLOUD_URL=http://127.0.0.1:8080
 * with open registration. Skipped without it, as the Go tests are without TEST_DATABASE_URL. Each test makes its own
 * accounts; a run signs in about fifteen times, under the server's 20 a minute.
 */

const server = process.env.TEST_CLOUD_URL;
const cloud = describe.skipIf(!server);

// a sign-in may wait a minute for the server's limit
const SLOW = 180_000;

async function signedIn(account: ReturnType<typeof someone>, registered = true) {
	const c = await TestClient.open(server!);
	if (!registered) await c.register(account);
	await c.signIn(account.login, account.password);
	return c;
}

cloud('sync with a real Pallino Cloud', () => {
	it('a project’s icon goes with it, changed or taken off alone, where the server keeps it', async () => {
		const ada = someone('ada');
		const a = await signedIn(ada, false);
		const caps = await a.syncApi.capabilities(server!);
		const kept = caps.ok && caps.value.projectIcons;
		const P = '11111111-1111-4111-8111-111111111112';
		a.write([{ sql: "INSERT INTO projects (id, space_id, position, name, icon) VALUES (?, ?, 0, 'Thesis', 'school')", bind: [P, a.space('Personal')] }]);
		await a.synced();
		const b = await a.another();
		await b.synced();
		expect(b.rows('SELECT name, icon FROM projects')).toEqual([{ name: 'Thesis', icon: kept ? 'school' : '' }]);
		// the icon alone, changed with nothing else: it goes only to a server that keeps it
		a.write([{ sql: "UPDATE projects SET icon = 'book' WHERE id = ?", bind: [P] }]);
		expect(a.store.state().pending.projects).toBe(kept);
		await a.synced();
		await b.synced();
		expect(b.rows('SELECT icon FROM projects')).toEqual([{ icon: kept ? 'book' : '' }]);
		if (!kept) return;
		b.write([{ sql: "UPDATE projects SET icon = ''" }]);
		await b.synced();
		await a.synced();
		expect(a.rows('SELECT name, icon FROM projects')).toEqual([{ name: 'Thesis', icon: '' }]);
	}, SLOW);

	it('tasks, notes and projects go from one browser to another of the same account, and come back changed', async () => {
		const ada = someone('ada');
		const a = await signedIn(ada, false);
		const personal = a.space('Personal');
		a.write([{ sql: "INSERT INTO projects (id, space_id, position, name) VALUES ('11111111-1111-4111-8111-111111111111', ?, 0, 'Thesis')", bind: [personal] }]);
		const note = a.addNote(personal, 'Chapter 2', '# Chapter 2\n- [ ] write it', { tags: ['idee'], projectId: '11111111-1111-4111-8111-111111111111' as never });
		const draft = kotlinCore.parse('Write chapter 2 tomorrow at 10am by tomorrow at 7pm ;30m ;tomorrow 9am',
			parseIsoDateTime('2030-01-03T08:00')!).toTask(personal);
		const task = a.addTask(personal, draft.title, {
			day: draft.day, time: draft.time, deadline: draft.deadline, deadlineTime: draft.deadlineTime, reminders: draft.reminders,
			noteId: note.id, projectId: '11111111-1111-4111-8111-111111111111' as never, prio: 2, tags: ['docs'], who: ME
		});
		a.addTask(personal, 'Outline', { parentId: task.id });
		a.rest();
		await a.synced();
		expect(a.store.state().pending).toEqual({ spaces: false, projects: false, notes: false, tasks: false });

		const b = await a.another();
		await b.synced();
		expect(b.spaces().map((s) => s.name)).toEqual(['Personal']);
		const bNote = b.note('Chapter 2')!;
		expect(bNote).toMatchObject({ body: '# Chapter 2\n- [ ] write it', tags: ['idee'] });
		expect(b.rows('SELECT name FROM projects')).toEqual([{ name: 'Thesis' }]);
		const bTask = b.task('Write chapter 2')!;
		expect(bTask).toMatchObject({ prio: 2, tags: ['docs'], who: ME, noteId: bNote.id,
			reminders: draft.reminders, deadline: draft.deadline, deadlineTime: '7:00 PM' });
		expect(bTask.reminders).toContainEqual({ kind: 'before', minutes: 30 });
		expect(kotlinCore.reminders.times(bTask, 30).map(isoDateTime)).toEqual(['2030-01-04T09:00', '2030-01-04T09:30']);
		expect(kotlinCore.reminders.deadlinePassed(bTask, parseIsoDateTime('2030-01-04T19:01')!)).toBe(true);
		expect(bTask.projectId).not.toBeNull();
		expect(bNote.projectId).toBe(bTask.projectId);
		expect(b.task('Outline')!.parentId).toBe(bTask.id);

		// B completes the task and writes in the note; A gets both
		b.updateTask({ ...bTask, done: true });
		b.updateNote({ ...bNote, body: '# Chapter 2\n- [x] write it' });
		b.rest();
		await b.synced();
		await a.synced();
		expect(a.task('Write chapter 2')!.done).toBe(true);
		expect(kotlinCore.reminders.times(a.task('Write chapter 2')!, 30)).toEqual([]);
		expect(a.note('Chapter 2')!.body).toBe('# Chapter 2\n- [x] write it');
		// nothing new: one request, nothing written
		const before = a.rows('SELECT * FROM note_sync');
		await a.synced();
		expect(a.rows('SELECT * FROM note_sync')).toEqual(before);
	}, SLOW);

	it('a deletion goes to the trash of the other browser, and a task deleted there loses its subtask’s link', async () => {
		const bob = someone('bob');
		const a = await signedIn(bob, false);
		const personal = a.space('Personal');
		const parent = a.addTask(personal, 'Parent');
		a.addTask(personal, 'Child', { parentId: parent.id });
		const n = a.addNote(personal, 'Gone', 'soon');
		a.rest();
		await a.synced();
		const b = await a.another();
		await b.synced();
		expect(b.tasks().map((t) => t.title).sort()).toEqual(['Child', 'Parent']);
		// A deletes the parent task and the note
		a.write([
			{ sql: 'DELETE FROM tasks WHERE id = ?', bind: [parent.id] },
			{ sql: 'UPDATE tasks SET parent_id = NULL WHERE parent_id = ?', bind: [parent.id] },
			{ sql: 'DELETE FROM notes WHERE id = ?', bind: [n.id] },
			{ sql: 'DELETE FROM note_bodies WHERE note_id = ?', bind: [n.id] }
		]);
		await a.synced();
		await b.synced();
		expect(b.tasks().map((t) => t.title)).toEqual(['Child']);
		expect(b.task('Child')!.parentId).toBeNull();
		expect(b.notes()).toEqual([]);
		const trash = b.rows<{ label: string }>('SELECT label FROM trash ORDER BY id');
		expect(trash.map((t) => t.label).sort()).toEqual(['Note “Gone”', 'Task “Parent”']);
	}, SLOW);

	it('a text written in two browsers: the note has both, and only one that has not seen the other’s leaves it in the versions', async () => {
		const cy = someone('cy');
		const a = await signedIn(cy, false);
		const personal = a.space('Personal');
		const n = a.addNote(personal, 'Shared', 'first');
		a.rest();
		await a.synced();
		const b = await a.another();
		await b.synced();
		const bn = b.note('Shared')!;
		a.updateNote({ ...a.note('Shared')!, body: 'from A' });
		await new Promise((r) => setTimeout(r, 20));
		b.updateNote({ ...bn, body: 'from B, later' });
		a.rest();
		b.rest();
		await a.synced();
		await b.synced();
		await a.synced();
		expect(a.note('Shared')!.body).toBe('from A\nfrom B, later');
		expect(b.note('Shared')!.body).toBe('from A\nfrom B, later');
		// one that comes while another is being written here, with a pause in between: joined at once
		a.updateNote({ ...a.note('Shared')!, body: 'from A, again\nfrom B, later' });
		a.rest();
		await a.synced();
		b.updateNote({ ...b.note('Shared')!, body: 'from A\nfrom B, later, and more' });
		await b.synced();
		expect(b.note('Shared')!.body).toBe('from A, again\nfrom B, later, and more');
		b.rest();
		await b.synced();
		await a.synced();
		expect(a.note('Shared')!.body).toBe('from A, again\nfrom B, later, and more');
		// as marks from before version 18: the later stays, the other is in the versions
		a.updateNote({ ...a.note('Shared')!, body: 'A alone' });
		await new Promise((r) => setTimeout(r, 20));
		b.updateNote({ ...b.note('Shared')!, body: 'B alone' });
		for (const x of [a, b]) x.write([{ sql: 'UPDATE note_sync SET text_base = NULL' }]);
		a.rest();
		b.rest();
		await a.synced();
		await b.synced();
		await a.synced();
		expect([a.note('Shared')!.body, b.note('Shared')!.body]).toEqual(['B alone', 'B alone']);
		const versions = await a.session.authorized((s, t) => new VersionsApi().list(s, t, n.id));
		if (!versions.ok) throw new Error(JSON.stringify(versions.error));
		const bodies = await Promise.all(versions.value.map((v) => a.session.authorized((s, t) => new VersionsApi().get(s, t, n.id, v.id))));
		expect(bodies.map((v) => (v.ok ? v.value.body : null))).toContain('A alone');
	}, SLOW);

	it('each gives a shared space the look they want: the owner’s is the space’s, a member’s is theirs on all their devices', async () => {
		const o = await signedIn(someone('own'), false);
		const m = await signedIn(someone('mem'), false);
		const caps = await o.syncApi.capabilities(server!);
		if (!caps.ok || !caps.value.spaceLooks) return;
		o.write([{ sql: "UPDATE spaces SET name = 'Casa', palette = 2" }]);
		await o.synced();
		const invitation = await o.session.authorized((sv, t) => o.sharing.invite(sv, t, o.store.sharing()[0].remoteId));
		if (!invitation.ok) throw new Error(JSON.stringify(invitation.error));
		await m.session.authorized((sv, t) => m.sharing.accept(sv, t, invitation.value.link.split('#')[1], 'Marta'));
		await m.synced();
		const palette = (c: TestClient) => c.spaces().find((s) => s.id === c.space('Casa'))!.palette;
		const choose = (c: TestClient, to: number) => new SqliteSpaceRepository(new LocalStore(memoryDatabase(c.db), dayClock(0))).setLook(c.space('Casa'), to);
		expect(palette(m)).toBe(2);
		expect(m.store.sharing().find((s) => s.spaceId === m.space('Casa'))).toMatchObject({ role: 'member', ownLook: true });
		// chosen with no network, seen at once, sent at the next sync: only the member sees it, on each of their devices
		expect(await choose(m, 5)).toBe(true);
		expect(palette(m)).toBe(5);
		await m.synced();
		expect(m.store.state().pending.spaces).toBe(false);
		await o.synced();
		expect(palette(o)).toBe(2);
		const other = await m.another();
		await other.synced();
		expect(palette(other)).toBe(5);
		// the owner's change is the space's, and a member with a look of their own keeps it
		o.write([{ sql: "UPDATE spaces SET name = 'Home', palette = 6" }]);
		await o.synced();
		await m.synced();
		expect(m.spaces().find((s) => s.name === 'Home')?.palette).toBe(5);
		expect(o.spaces().find((s) => s.name === 'Home')?.palette).toBe(6);
	}, SLOW);

	it('a shared space: the member gets its content, tasks for each other travel as memberships, and leaving takes it away', async () => {
		const owner = someone('own');
		const member = someone('mem');
		const o = await signedIn(owner, false);
		const m = await signedIn(member, false);
		o.write([{ sql: "UPDATE spaces SET name = 'Casa' WHERE name = 'Personal'" }]);
		const casa = o.space('Casa');
		o.addTask(casa, 'Buy bread', { who: ME });
		await o.synced();
		const remote = o.store.sharing().find((s) => s.spaceId === casa)!.remoteId;
		const invitation = await o.session.authorized((sv, t) => o.sharing.invite(sv, t, remote));
		if (!invitation.ok) throw new Error(JSON.stringify(invitation.error));
		const secret = invitation.value.link.split('#')[1];
		const accepted = await m.session.authorized((sv, t) => m.sharing.accept(sv, t, secret, 'Marta'));
		expect(accepted.ok).toBe(true);
		await m.synced();
		expect(m.spaces().map((s) => s.name).sort()).toEqual(['Casa', 'Personal']);
		const bread = m.task('Buy bread')!;
		// for the owner, who is a member of the space for the member: their name, a person of the space
		expect(bread.who).not.toBe(ME);
		expect(bread.who).not.toBe('');
		expect(m.rows<{ name: string }>('SELECT name FROM people WHERE space_id = ?', [m.space('Casa')]).map((p) => p.name)).toContain(bread.who);
		expect(m.store.sharing().find((s) => s.spaceId === m.space('Casa'))!.role).toBe('member');
		// the member gives a task to themselves; on the owner's side it is for Marta
		m.addTask(m.space('Casa'), 'Water the plants', { who: ME });
		await m.synced();
		await o.synced();
		expect(o.task('Water the plants')!.who).toBe('Marta');
		expect(o.task('Buy bread')!.who).toBe(ME);
		// the member leaves: the space and what of it is on the account go from the member's browser, without the trash
		const sharing = m.store.sharing().find((s) => s.spaceId === m.space('Casa'))!;
		const left = await m.session.authorized((sv, t) => m.sharing.remove(sv, t, sharing.remoteId, sharing.membershipId!));
		expect(left.ok).toBe(true);
		await m.synced();
		expect(m.spaces().map((s) => s.name)).toEqual(['Personal']);
		expect(m.tasks()).toEqual([]);
		expect(m.rows('SELECT * FROM trash')).toEqual([]);
		await o.synced();
		expect(o.tasks().map((t) => t.title).sort()).toEqual(['Buy bread', 'Water the plants']);
	}, SLOW);

	it('a first sync longer than a page comes whole, in order', async () => {
		const dee = someone('dee');
		const a = await signedIn(dee, false);
		const personal = a.space('Personal');
		const parents = Array.from({ length: 330 }, (_, i) => a.addTask(personal, `Task ${i}`));
		parents.slice(0, 200).forEach((p, i) => a.addTask(personal, `Sub ${i}`, { parentId: p.id }));
		for (let i = 0; i < 120; i++) a.addNote(personal, `Note ${i}`, `body ${i}`);
		a.rest();
		await a.synced();
		expect(a.store.state().pending.tasks).toBe(false);
		const b = await a.another();
		await b.synced();
		expect(b.tasks()).toHaveLength(530);
		expect(b.notes()).toHaveLength(120);
		expect(b.tasks().filter((t) => t.parentId != null)).toHaveLength(200);
	}, SLOW);

	it('ids that are not UUIDs (the demo) get new ones, with their links, before they go', async () => {
		const eve = someone('eve');
		const a = await signedIn(eve, false);
		const personal = a.space('Personal');
		a.write([
			{ sql: 'INSERT INTO temp.sync_quiet VALUES (1)' },
			{
				sql: `INSERT INTO tasks (id, space_id, position, title, description, time, deadline_time, priority, who, location, done, started, note_id, parent_id, habit, source)
				 VALUES ('1', ?, 0, 'Demo parent', '', '', '', 4, '', '', 0, 0, 'n1', NULL, '{}', ''), ('2', ?, 1, 'Demo child', '', '', '', 4, '', '', 0, 0, NULL, '1', '{}', '')`,
				bind: [personal, personal]
			},
			{ sql: "INSERT INTO notes (id, space_id, position, title, pinned, type, archived) VALUES ('n1', ?, 0, 'Demo note', 0, 'note', 0)", bind: [personal] },
			{ sql: "INSERT INTO note_bodies (note_id, body) VALUES ('n1', 'demo')" },
			{ sql: 'DELETE FROM temp.sync_quiet' }
		]);
		a.rest();
		await a.synced();
		const parent = a.task('Demo parent')!;
		expect(parent.id).toMatch(/^[0-9a-f-]{36}$/);
		expect(a.task('Demo child')!.parentId).toBe(parent.id);
		expect(parent.noteId).toBe(a.note('Demo note')!.id);
		const b = await a.another();
		await b.synced();
		expect(b.task('Demo child')!.parentId).toBe(parent.id);
		expect(b.task('Demo parent')!.noteId).toBe(a.note('Demo note')!.id);
	}, SLOW);

	it('what the account refuses as it is waits, marked, and does not stop the rest', async () => {
		const fay = someone('fay');
		const a = await signedIn(fay, false);
		const personal = a.space('Personal');
		a.write([{ sql: 'INSERT INTO projects (id, space_id, position, name) VALUES (?, ?, 0, ?)', bind: [crypto.randomUUID(), personal, 'x'.repeat(150)] }]);
		a.addTask(personal, 'Fine');
		a.rest();
		await a.synced();
		const state = a.store.state();
		expect(state.refused).toMatchObject([{ kind: 'project', reason: 'name' }]);
		expect(state.pending.projects).toBe(false);
		expect(state.pending.tasks).toBe(false);
	}, SLOW);

	it('signing in to another account starts again: what is here goes to it as new', async () => {
		const gus = someone('gus');
		const hal = someone('hal');
		const a = await signedIn(gus, false);
		const personal = a.space('Personal');
		a.addTask(personal, 'Before');
		a.rest();
		await a.synced();
		a.session.forget();
		await a.register(hal);
		await a.signIn(hal.login, hal.password);
		a.rest();
		await a.synced();
		const b = await a.another();
		await b.synced();
		expect(b.task('Before')).toBeDefined();
	}, SLOW);
});
