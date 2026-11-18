import { newSpaceId, type SpaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { taskHints } from '$lib/data/local/LocalStore';
import { deleteNote, deleteTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import { MAX_SPACES, freeSpaceName, personKey, sameSpaceName, type Person, type Space } from '../Space';
import type { AddSpaceResult, SpaceRepository } from '../SpaceRepository';

/** The most people a space can have, as on the phone. */
const MAX_PEOPLE = 30;

/** Statements that write a space's row and its people where it is. */
export function spaceStatements(s: Space, position: number): Statement[] {
	return [
		{
			sql: `INSERT INTO spaces (id, position, name, palette, prompt) VALUES (?, ?, ?, ?, ?)
			 ON CONFLICT(id) DO UPDATE SET position = excluded.position, name = excluded.name, palette = excluded.palette, prompt = excluded.prompt`,
			bind: [s.id, position, s.name, s.palette, s.prompt]
		},
		{ sql: 'DELETE FROM people WHERE space_id = ?', bind: [s.id] },
		...s.people.map((p, i) => ({ sql: 'INSERT INTO people (space_id, position, name, role) VALUES (?, ?, ?, ?)', bind: [s.id, i, p.name, p.role] }))
	];
}

export class SqliteSpaceRepository implements SpaceRepository {
	constructor(private readonly store: LocalStore) {}

	observeSpaces() {
		return this.store.spaces;
	}

	async add(name: string, palette: number): Promise<AddSpaceResult> {
		const spaces = await this.store.spaces.current();
		if (spaces.length >= MAX_SPACES) return { kind: 'tooMany' };
		const space: Space = { id: newSpaceId(), name: freeSpaceName(name.trim() || 'New space', spaces.map((s) => s.name)), palette, prompt: '', people: [] };
		await this.store.write(spaceStatements(space, spaces.length));
		return { kind: 'added', space };
	}

	/**
	 * Whether [id] is a space another account shares with this one: its name, colour and prompt are its owner's, and
	 * it can be left, not deleted (pallino-cloud's API.md, «Chi può fare che cosa»).
	 */
	async sharedWithYou(id: SpaceId): Promise<boolean> {
		const { rows } = await this.store.db.query("SELECT 1 FROM space_sync WHERE space_id = ? AND remote_id IS NOT NULL AND deleted_at IS NULL AND role = 'member'", [id]);
		return rows.length > 0;
	}

	async update(space: Space): Promise<boolean> {
		const before = (await this.store.spaces.current()).find((s) => s.id === space.id);
		const metadata = before && (before.name !== space.name || before.palette !== space.palette || before.prompt !== space.prompt);
		if (metadata && (await this.sharedWithYou(space.id))) return false;
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === space.id);
		if (i < 0 || space.name.trim() === '' || spaces.some((s) => s.id !== space.id && sameSpaceName(s.name, space.name))) return false;
		await this.store.write(spaceStatements({ ...space, name: space.name.trim() }, i));
		return true;
	}

	async move(from: number, to: number): Promise<void> {
		const spaces = [...(await this.store.spaces.current())];
		if (from < 0 || from >= spaces.length || to < 0 || to >= spaces.length || from === to) return;
		const [s] = spaces.splice(from, 1);
		spaces.splice(to, 0, s);
		await this.store.write(spaces.map((x, i) => ({ sql: 'UPDATE spaces SET position = ? WHERE id = ?', bind: [i, x.id] })));
	}

	async delete(id: SpaceId): Promise<number | null> {
		const spaces = await this.store.spaces.current();
		const space = spaces.find((s) => s.id === id);
		if (!space || spaces.length <= 1 || (await this.sharedWithYou(id))) return null;
		const [tasks, notes, projects] = await Promise.all([this.store.tasks.current(), this.store.notes.current(), this.store.projects.current()]);
		const gone = {
			tasks: tasks.filter((t) => t.space === id),
			notes: notes.filter((n) => n.space === id),
			projects: projects.filter((p) => p.space === id)
		};
		const { id: entry, statement } = await this.store.trashEntry({
			label: `Space “${space.name}”`,
			tasks: gone.tasks,
			taskIndex: 0,
			notes: gone.notes,
			noteIndex: 0,
			projects: gone.projects,
			projectIndex: 0,
			space,
			relinks: []
		});
		await this.store.write([
			statement,
			{ sql: 'DELETE FROM spaces WHERE id = ?', bind: [id] },
			{ sql: 'DELETE FROM people WHERE space_id = ?', bind: [id] },
			{ sql: 'DELETE FROM projects WHERE space_id = ?', bind: [id] },
			...gone.tasks.flatMap((t) => deleteTask(t.id)),
			...gone.notes.flatMap((n) => deleteNote(n.id))
		]);
		return entry;
	}

	async addPerson(spaceId: SpaceId, person: Person): Promise<boolean> {
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === spaceId);
		const name = person.name.trim();
		if (i < 0 || name === '') return false;
		const space = spaces[i];
		if (space.people.length >= MAX_PEOPLE || space.people.some((p) => personKey(p.name) === personKey(name))) return false;
		await this.store.write(spaceStatements({ ...space, people: [...space.people, { name, role: person.role.trim() }] }, i));
		return true;
	}

	async removePerson(spaceId: SpaceId, name: string): Promise<void> {
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === spaceId);
		if (i < 0) return;
		const space = spaces[i];
		const tasks = (await this.store.tasks.current()).filter((t) => t.space === spaceId && t.who === name);
		await this.store.write(
			[
				...spaceStatements({ ...space, people: space.people.filter((p) => p.name !== name) }, i),
				...tasks.map((t) => ({ sql: 'UPDATE tasks SET who = ? WHERE id = ?', bind: ['', t.id] }))
			],
			tasks.length > 0 ? taskHints(tasks.map((t) => t.id)) : undefined
		);
	}
}
