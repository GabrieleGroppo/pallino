import { expect, it } from 'vitest';
import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import { insertNote } from '$lib/data/local/codecs';
import { LocalStore } from '$lib/data/local/LocalStore';
import { SqliteProjectRepository } from '$lib/data/projects/local/SqliteProjectRepository';
import { SqliteSpaceRepository, spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { SqliteTaskRepository } from '$lib/data/tasks/local/SqliteTaskRepository';
import { emptyTask } from '$lib/data/tasks/Task';
import { first } from '$lib/data/Flow';
import { memoryDatabase } from '$lib/data/local/testing/memoryDatabase';
import { memoryDb, run } from '$lib/data/local/testing/memoryDb';
import { dayClock } from '$lib/data/time/Clock';
import { SqliteNoteRepository } from './SqliteNoteRepository';

const HERE = 'here' as SpaceId;
const THERE = 'there' as SpaceId;
const NOTE = 'note' as NoteId;

/** A link holds within one space, on Pallino Cloud too: the tasks of a note go where it goes. */
it('a note goes to another space with its tasks', async ({ onTestFinished }) => {
	const sql = await memoryDb();
	onTestFinished(() => sql.close());
	run(sql, [
		...spaceStatements({ id: HERE, name: 'Personal', palette: 1, prompt: '', people: [] }, 0),
		...spaceStatements({ id: THERE, name: 'Shop', palette: 2, prompt: '', people: [] }, 1),
		...insertNote({ id: NOTE, title: 'Bags', space: HERE, body: 'For the trip #idea', type: 'note', pinned: false, tags: ['garden', 'idea'], archived: false, projectId: null, createdAt: null }, 0)
	]);
	const store = new LocalStore(memoryDatabase(sql), dayClock(20_000));
	const projects = new SqliteProjectRepository(store);
	const tasks = new SqliteTaskRepository(store, projects, new SqliteSpaceRepository(store));
	const notes = new SqliteNoteRepository(store, projects);
	notes.tasks = tasks;
	const trip = (await projects.ensure(HERE, 'Trip'))!.id;
	await projects.ensure(HERE, 'Garden');
	await notes.update({ ...(await first(notes.observeNote(NOTE)))!, projectId: trip });
	const task = async (title: string, more: { noteId?: NoteId; parentId?: TaskId; space?: SpaceId; who?: string } = {}) =>
		(await tasks.add({ ...emptyTask(more.space ?? HERE), projectId: more.space ? null : trip, title, ...more })).id;
	const pack = await task('Pack', { noteId: NOTE, who: 'Anna' });
	const socks = await task('Socks', { parentId: pack });
	const other = await task('Tickets');
	const seat = await task('Choose the seats', { noteId: NOTE, parentId: other });
	const elsewhere = await task('Ask', { noteId: NOTE, space: THERE });
	const read = async () => new Map((await store.tasks.current()).map((t) => [t.id, t]));
	const before = await read();

	const moved = (await notes.moveToSpace(NOTE, THERE))!;
	expect(new Set(moved.map((t) => t.id))).toEqual(new Set([pack, socks, seat]));
	expect(await first(notes.observeNote(NOTE))).toMatchObject({ space: THERE, projectId: null, body: 'For the trip #idea', tags: ['idea'] });
	const now = await read();
	const at = (id: TaskId) => {
		const t = now.get(id)!;
		return [t.space, t.projectId, t.noteId, t.parentId];
	};
	expect(at(pack)).toEqual([THERE, null, NOTE, null]);
	expect(at(socks)).toEqual([THERE, null, null, pack]);
	expect(at(seat)).toEqual([THERE, null, NOTE, null]);
	expect(at(other)).toEqual([HERE, trip as ProjectId, null, null]);
	expect(at(elsewhere)).toEqual([THERE, null, NOTE, null]);
	expect((await store.spaces.current()).find((s) => s.id === THERE)!.people.map((p) => p.name)).toEqual(['Anna']);

	expect(await notes.moveToSpace(NOTE, THERE)).toBeNull();
	expect(await notes.moveToSpace('none' as NoteId, THERE)).toBeNull();
	await tasks.restore(moved);
	expect(await read()).toEqual(before);
});
