import { describe, expect, it, vi } from 'vitest';
import type { NoteId, SpaceId } from '$lib/data/ids';
import { insertNote } from '$lib/data/local/codecs';
import { LocalStore } from '$lib/data/local/LocalStore';
import { memoryDatabase } from '$lib/data/local/testing/memoryDatabase';
import { memoryDb, run } from '$lib/data/local/testing/memoryDb';
import type { Note } from '$lib/data/notes/Note';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { dayClock } from '$lib/data/time/Clock';
import { SqliteProjectRepository } from './SqliteProjectRepository';

const HOME = 'home' as SpaceId;
const WORK = 'work' as SpaceId;

async function fixture() {
	const sql = await memoryDb();
	run(sql, [HOME, WORK].flatMap((id, i) => spaceStatements({ id, name: id, palette: i, prompt: '', people: [] }, i)));
	const store = new LocalStore(memoryDatabase(sql), dayClock(20_000));
	const projects = new SqliteProjectRepository(store);
	const trip = (await projects.ensure(HOME, 'Summer trip'))!;
	const add = async (id: string, over: Partial<Note>) => {
		await store.write(insertNote({ id: id as NoteId, space: HOME, title: id, body: '', type: 'note', pinned: false, tags: [], archived: false, projectId: null, createdAt: null, ...over }, 0));
	};
	return { store, projects, trip, add, read: (id: string) => store.readNote(id as NoteId) };
}

describe('a project with another name', () => {
	it('keeps the notes that are in it by a tag, in their text too', async () => {
		const { projects, trip, add, read } = await fixture();
		await add('tagged', { body: 'Tickets #summer-trip and #food\n\n`#summer-trip` in code', tags: ['summer-trip', 'food'] });
		await add('aside', { body: 'Nothing said', tags: ['Summer-Trip'] });
		await add('by id', { body: 'Its own', projectId: trip.id });
		await add('elsewhere', { body: 'Not this one #summer-trip', tags: ['summer-trip'], space: WORK });
		expect(await projects.rename(trip.id, ' Autumn trip ')).toBe(true);
		expect(await read('tagged')).toMatchObject({ body: 'Tickets #Autumn-trip and #food\n\n`#summer-trip` in code', tags: ['Autumn-trip', 'food'] });
		expect(await read('aside')).toMatchObject({ body: 'Nothing said', tags: ['Autumn-trip'] });
		expect(await read('by id')).toMatchObject({ body: 'Its own', projectId: trip.id });
		expect(await read('elsewhere')).toMatchObject({ body: 'Not this one #summer-trip', tags: ['summer-trip'] });
	});

	it('leaves everything as it is when another one has the name', async () => {
		const { projects, trip, add, read } = await fixture();
		await projects.ensure(HOME, 'Garden');
		await add('tagged', { body: 'Tickets #summer-trip', tags: ['summer-trip'] });
		expect(await projects.rename(trip.id, 'garden')).toBe(false);
		expect(await read('tagged')).toMatchObject({ body: 'Tickets #summer-trip' });
	});

	it('never writes over what is written meanwhile', async () => {
		const { store, projects, trip, add, read } = await fixture();
		await add('tagged', { body: 'Tickets #summer-trip', tags: ['summer-trip'] });
		const once = store.readNote.bind(store);
		vi.spyOn(store, 'readNote').mockImplementationOnce(async (id) => {
			const note = await once(id);
			await store.write([{ sql: 'UPDATE note_bodies SET body = ? WHERE note_id = ?', bind: ['Tickets and a tent #summer-trip', id] }]);
			return note;
		});
		await projects.rename(trip.id, 'Autumn trip');
		expect(await read('tagged')).toMatchObject({ body: 'Tickets and a tent #Autumn-trip', tags: ['Autumn-trip'] });
	});
});
