import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { insertNote, insertTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { sameSpaceName } from '$lib/data/spaces/Space';
import type { TrashRepository } from '../TrashRepository';
import { TRASH_DAYS, type Trashed } from '../Trash';

const COLUMN = { Parent: 'parent_id', Note: 'note_id', Project: 'project_id' } as const;

export class SqliteTrashRepository implements TrashRepository {
	constructor(private readonly store: LocalStore) {}

	observeTrash() {
		return this.store.trash;
	}

	/** Forgets what has been in the trash longer than TRASH_DAYS; run once at start. */
	async dropOld(): Promise<void> {
		const limit = (this.store.clock.today() - TRASH_DAYS) * 1440;
		const old = (await this.store.trash.current()).filter((e) => e.at < limit);
		if (old.length > 0) await this.store.write(old.map((e) => ({ sql: 'DELETE FROM trash WHERE id = ?', bind: [e.id] })));
	}

	async restore(id: number): Promise<boolean> {
		const entry = (await this.store.trash.current()).find((e) => e.id === id);
		if (!entry) return false;
		await this.store.write([...(await this.restoreStatements(entry)), { sql: 'DELETE FROM trash WHERE id = ?', bind: [id] }]);
		return true;
	}

	private async restoreStatements(e: Trashed): Promise<Statement[]> {
		const spaces = await this.store.spaces.current();
		const out: Statement[] = [];
		const known = new Set<string>(spaces.map((s) => s.id));
		if (e.space && !known.has(e.space.id)) {
			out.push(...spaceStatements(e.space, spaces.length));
			known.add(e.space.id);
		}
		// what belonged to a space that has gone since finds one with the same name, or the first
		const spaceFor = (id: SpaceId): SpaceId => {
			if (known.has(id)) return id;
			const name = e.spaceNames[id];
			return (spaces.find((s) => name != null && sameSpaceName(s.name, name))?.id ?? spaces[0]?.id ?? id) as SpaceId;
		};
		for (const p of e.projects) {
			out.push({
				sql: 'INSERT OR REPLACE INTO projects (id, space_id, position, name, icon) VALUES (?, ?, (SELECT COALESCE(MAX(position), -1) + 1 FROM projects), ?, ?)',
				bind: [p.id, spaceFor(p.space), p.name, p.icon ?? '']
			});
		}
		for (const t of [...e.tasks].reverse()) out.push(...insertTask({ ...t, space: spaceFor(t.space) }));
		for (const n of [...e.notes].reverse()) out.push(...insertNote({ ...n, space: spaceFor(n.space) }));
		// the links the deletion changed go back, where they are still as it left them
		for (const r of e.relinks) {
			const column = COLUMN[r.field];
			if (r.taskId) {
				out.push({
					sql: `UPDATE tasks SET ${column} = ? WHERE id = ? AND ${column} IS ?`,
					bind: [r.before, r.taskId as TaskId, r.after]
				});
			} else if (r.noteId && r.field === 'Project') {
				out.push({ sql: 'UPDATE notes SET project_id = ? WHERE id = ? AND project_id IS ?', bind: [r.before, r.noteId as NoteId, r.after] });
			}
		}
		return out;
	}

	async forget(id: number): Promise<void> {
		await this.store.write([{ sql: 'DELETE FROM trash WHERE id = ?', bind: [id] }]);
	}

	async empty(): Promise<void> {
		await this.store.write([{ sql: 'DELETE FROM trash' }]);
	}
}
