import { mapped, type Flow } from '$lib/data/Flow';
import { newSpaceId, type SpaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { taskHints } from '$lib/data/local/LocalStore';
import { deleteNote, deleteTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import { LOOKS, SPACE_LOOKS } from '$lib/data/sync/local/syncKeys';
import { MAX_SPACES, PALETTE_COUNT, freeSpaceName, personKey, sameSpaceName, type Person, type Space } from '../Space';
import { sameProjectName } from '$lib/data/projects/Project';
import { availablePalette, withDistinctPalettes } from '../spacePalettes';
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
	private readonly spaces: Flow<Space[]>;

	constructor(private readonly store: LocalStore) {
		// no two look the same here, whatever colours a backup or a shared space brings: what is saved stays as it is
		this.spaces = mapped(store.spaces, withDistinctPalettes);
	}

	observeSpaces() {
		return this.spaces;
	}

	async add(name: string, palette: number): Promise<AddSpaceResult> {
		const spaces = await this.store.spaces.current();
		if (spaces.length >= MAX_SPACES) return { kind: 'tooMany' };
		const space: Space = { id: newSpaceId(), name: freeSpaceName(name.trim() || 'New space', spaces.map((s) => s.name)), palette: availablePalette(spaces, palette), prompt: '', people: [] };
		await this.store.write(spaceStatements(space, spaces.length));
		// The caller can open the returned id immediately, including from the existing Spaces page.
		await this.store.spaces.current();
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
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === space.id);
		if (i < 0 || space.name.trim() === '' || spaces.some((s) => s.id !== space.id && sameSpaceName(s.name, space.name))) return false;
		// a colour drawn here only because another space has the same isn't a choice, nor is one another space is drawn in
		const shown = withDistinctPalettes(spaces);
		const chosen = space.palette >= 0 && space.palette < PALETTE_COUNT && space.palette !== shown[i].palette && !shown.some((s) => s.palette === space.palette);
		const next: Space = { ...space, name: space.name.trim(), palette: chosen ? space.palette : spaces[i].palette };
		const metadata = spaces[i].name !== next.name || spaces[i].palette !== next.palette || spaces[i].prompt !== next.prompt;
		if (metadata && (await this.sharedWithYou(space.id))) return false;
		await this.store.write(spaceStatements(next, i));
		return true;
	}

	async setLook(id: SpaceId, palette: number): Promise<boolean> {
		const spaces = await this.store.spaces.current();
		const taken = withDistinctPalettes(spaces).some((s) => s.id !== id && s.palette === palette);
		if (!spaces.some((s) => s.id === id) || taken || !(palette >= 0 && palette < PALETTE_COUNT) || !(await this.sharedWithYou(id))) return false;
		const { rows } = await this.store.db.query('SELECT 1 FROM meta WHERE key = ? AND value = ?', [SPACE_LOOKS, '1']);
		if (rows.length === 0) return false;
		// the change of the space's row marks it to go (syncMarks.ts), with the look kept beside it
		await this.store.write([
			{ sql: 'UPDATE spaces SET palette = ? WHERE id = ?', bind: [palette, id] },
			{ sql: 'UPDATE space_sync SET pending = 1 WHERE space_id = ?', bind: [id] },
			{
				sql: `INSERT INTO meta (key, value) VALUES (?1, json_object(?2, json(?3)))
				 ON CONFLICT(key) DO UPDATE SET value = json_set(value, '$."' || ?2 || '"', json(?3))`,
				bind: [LOOKS, id, JSON.stringify({ palette, at: new Date().toISOString(), pending: true })]
			}
		]);
		return true;
	}

	async move(from: number, to: number): Promise<void> {
		const spaces = [...(await this.store.spaces.current())];
		if (from < 0 || from >= spaces.length || to < 0 || to >= spaces.length || from === to) return;
		const [s] = spaces.splice(from, 1);
		spaces.splice(to, 0, s);
		await this.store.write(spaces.map((x, i) => ({ sql: 'UPDATE spaces SET position = ? WHERE id = ?', bind: [i, x.id] })));
	}

	async delete(id: SpaceId, moveTo: SpaceId | null = null): Promise<number | null> {
		const spaces = await this.store.spaces.current();
		const space = spaces.find((s) => s.id === id);
		if (!space || spaces.length <= 1 || (await this.sharedWithYou(id))) return null;
		const target = moveTo && moveTo !== id ? spaces.find((s) => s.id === moveTo) : undefined;
		if (moveTo && !target) return null;
		if (target) return this.moveAndDelete(space, target);
		const [tasks, notes, projects] = await Promise.all([this.store.tasks.current(), this.store.readNotes('n.space_id = ?', [id]), this.store.projects.current()]);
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

	/**
	 * What moving the projects of [from] into [to] does, as the phone lists it before Move and delete: each one joins the
	 * project of [to] with its name, or moves.
	 */
	async movePlan(from: SpaceId, to: SpaceId): Promise<{ project: string; joins: string | null }[]> {
		const projects = await this.store.projects.current();
		return projects
			.filter((p) => p.space === from)
			.map((p) => ({ project: p.name, joins: projects.find((q) => q.space === to && sameProjectName(q.name, p.name))?.name ?? null }));
	}

	private async moveAndDelete(space: Space, target: Space): Promise<number> {
		const projects = await this.store.projects.current();
		const statements: Statement[] = [];
		for (const p of projects.filter((x) => x.space === space.id)) {
			const same = projects.find((q) => q.space === target.id && sameProjectName(q.name, p.name));
			if (same) {
				// joins the project of the other space with its name: its tasks and notes go there
				statements.push(
					{ sql: 'UPDATE tasks SET project_id = ? WHERE project_id = ?', bind: [same.id, p.id] },
					{ sql: 'UPDATE notes SET project_id = ? WHERE project_id = ?', bind: [same.id, p.id] },
					{ sql: 'DELETE FROM projects WHERE id = ?', bind: [p.id] }
				);
			} else statements.push({ sql: 'UPDATE projects SET space_id = ? WHERE id = ?', bind: [target.id, p.id] });
		}
		statements.push(
			{ sql: 'UPDATE tasks SET space_id = ? WHERE space_id = ?', bind: [target.id, space.id] },
			{ sql: 'UPDATE notes SET space_id = ? WHERE space_id = ?', bind: [target.id, space.id] }
		);
		// its people go with their tasks
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === target.id);
		const people = space.people.filter((p) => !target.people.some((q) => personKey(q.name) === personKey(p.name)));
		if (people.length > 0) statements.push(...spaceStatements({ ...target, people: [...target.people, ...people].slice(0, MAX_PEOPLE) }, i));
		const { id: entry, statement } = await this.store.trashEntry({
			label: `Space “${space.name}”`,
			tasks: [],
			taskIndex: 0,
			notes: [],
			noteIndex: 0,
			projects: [],
			projectIndex: 0,
			space: { ...space, people: [] },
			relinks: []
		});
		statements.push(statement, { sql: 'DELETE FROM spaces WHERE id = ?', bind: [space.id] }, { sql: 'DELETE FROM people WHERE space_id = ?', bind: [space.id] });
		await this.store.write(statements);
		return entry;
	}

	async updatePerson(spaceId: SpaceId, name: string, person: Person): Promise<boolean> {
		const spaces = await this.store.spaces.current();
		const i = spaces.findIndex((s) => s.id === spaceId);
		const next = person.name.trim();
		if (i < 0 || next === '') return false;
		const space = spaces[i];
		if (!space.people.some((p) => p.name === name)) return false;
		if (space.people.some((p) => p.name !== name && personKey(p.name) === personKey(next))) return false;
		const people = space.people.map((p) => (p.name === name ? { name: next, role: person.role.trim() } : p));
		const tasks = next === name ? [] : (await this.store.tasks.current()).filter((t) => t.space === spaceId && t.who === name);
		await this.store.write(
			[...spaceStatements({ ...space, people }, i), ...tasks.map((t) => ({ sql: 'UPDATE tasks SET who = ? WHERE id = ?', bind: [next, t.id] }))],
			tasks.length > 0 ? taskHints(tasks.map((t) => t.id)) : undefined
		);
		return true;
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
