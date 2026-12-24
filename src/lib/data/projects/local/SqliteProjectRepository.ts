import { newProjectId, type ProjectId, type SpaceId } from '$lib/data/ids';
import { updateNote } from '$lib/data/local/codecs';
import { noteHints, type LocalStore } from '$lib/data/local/LocalStore';
import type { Relink } from '$lib/data/trash/Trash';
import { titleFollowingText } from '$lib/logic/notes/NoteLanguage';
import { withProjectRenamed } from '$lib/logic/notes/noteProjects';
import { tagKey } from '$lib/logic/pool/PoolLine';
import { suggestProjectIcon } from '$lib/logic/projects/projectIcons';
import { MAX_PROJECTS, sameProjectName, type Project } from '../Project';
import type { ProjectRepository } from '../ProjectRepository';

const MOST_ROUNDS = 20;

export class SqliteProjectRepository implements ProjectRepository {
	constructor(private readonly store: LocalStore) {}

	observeProjects() {
		return this.store.projects;
	}

	async ensure(space: SpaceId, name: string, beyondLimit = false): Promise<Project | null> {
		const projects = await this.store.projects.current();
		const found = projects.find((p) => p.space === space && sameProjectName(p.name, name));
		if (found) return found;
		if (!beyondLimit && projects.filter((p) => p.space === space).length >= MAX_PROJECTS) return null;
		// the icon its name suggests, if any ("Exams" a graduation cap); the user can change it
		const project: Project = { id: newProjectId(), space, name: name.trim(), icon: suggestProjectIcon(name) ?? '' };
		await this.store.write([
			{
				sql: 'INSERT INTO projects (id, space_id, position, name, icon) VALUES (?, ?, (SELECT COALESCE(MAX(position), -1) + 1 FROM projects), ?, ?)',
				bind: [project.id, project.space, project.name, project.icon]
			}
		]);
		return project;
	}

	async setIcon(id: ProjectId, icon: string): Promise<boolean> {
		const projects = await this.store.projects.current();
		if (!projects.some((x) => x.id === id)) return false;
		await this.store.write([{ sql: 'UPDATE projects SET icon = ? WHERE id = ?', bind: [icon, id] }]);
		return true;
	}

	async rename(id: ProjectId, name: string): Promise<boolean> {
		const projects = await this.store.projects.current();
		const p = projects.find((x) => x.id === id);
		if (!p || name.trim() === '' || projects.some((x) => x.id !== id && x.space === p.space && sameProjectName(x.name, name))) return false;
		await this.store.write([{ sql: 'UPDATE projects SET name = ? WHERE id = ?', bind: [name.trim(), id] }]);
		await this.renameInNotes(p, name.trim());
		return true;
	}

	/** The notes that are in [project] by a tag stay in it, now that it is called [name]. */
	private async renameInNotes({ space, name: old }: Project, name: string): Promise<void> {
		const there = (await this.store.noteHeaders.current()).filter((n) => n.space === space && n.tags.some((t) => tagKey(t) === tagKey(old)));
		for (const { id } of there) {
			// written while this is read, it is read again: nobody's words are written over
			for (let round = 0; round < MOST_ROUNDS; round++) {
				const n = await this.store.readNote(id);
				const renamed = n && withProjectRenamed(n, old, name);
				if (!renamed || renamed === n) break;
				const title = titleFollowingText(n, renamed);
				const { changes } = await this.store.write(updateNote({ ...renamed, title }, renamed.body !== n.body ? this.store.clock.nowMs() : undefined, n), noteHints([id]));
				if (changes > 0) break;
			}
		}
	}

	async delete(id: ProjectId): Promise<number | null> {
		const projects = await this.store.projects.current();
		const p = projects.find((x) => x.id === id);
		if (!p) return null;
		const [tasks, notes] = await Promise.all([this.store.tasks.current(), this.store.noteHeaders.current()]);
		// its tasks and notes stay where they are; putting it back gives it back to them
		const relinks: Relink[] = [
			...tasks.filter((t) => t.projectId === id).map((t) => ({ field: 'Project' as const, before: id, after: null, taskId: t.id, noteId: null })),
			...notes.filter((n) => n.projectId === id).map((n) => ({ field: 'Project' as const, before: id, after: null, taskId: null, noteId: n.id }))
		];
		const { id: entry, statement } = await this.store.trashEntry({
			label: `Project “${p.name}”`,
			tasks: [],
			taskIndex: 0,
			notes: [],
			noteIndex: 0,
			projects: [p],
			projectIndex: Math.max(0, projects.indexOf(p)),
			space: null,
			relinks
		});
		await this.store.write([
			statement,
			{ sql: 'DELETE FROM projects WHERE id = ?', bind: [id] },
			{ sql: 'UPDATE tasks SET project_id = NULL WHERE project_id = ?', bind: [id] },
			{ sql: 'UPDATE notes SET project_id = NULL WHERE project_id = ?', bind: [id] }
		]);
		return entry;
	}
}
