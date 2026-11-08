import { newProjectId, type ProjectId, type SpaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { sameProjectName, type Project } from '../Project';
import type { ProjectRepository } from '../ProjectRepository';

export class SqliteProjectRepository implements ProjectRepository {
	constructor(private readonly store: LocalStore) {}

	observeProjects() {
		return this.store.projects;
	}

	async ensure(space: SpaceId, name: string): Promise<Project> {
		const projects = await this.store.projects.current();
		const found = projects.find((p) => p.space === space && sameProjectName(p.name, name));
		if (found) return found;
		const project: Project = { id: newProjectId(), space, name: name.trim() };
		await this.store.write([
			{
				sql: 'INSERT INTO projects (id, space_id, position, name) VALUES (?, ?, (SELECT COALESCE(MAX(position), -1) + 1 FROM projects), ?)',
				bind: [project.id, project.space, project.name]
			}
		]);
		return project;
	}

	async rename(id: ProjectId, name: string): Promise<boolean> {
		const projects = await this.store.projects.current();
		const p = projects.find((x) => x.id === id);
		if (!p || name.trim() === '' || projects.some((x) => x.id !== id && x.space === p.space && sameProjectName(x.name, name))) return false;
		await this.store.write([{ sql: 'UPDATE projects SET name = ? WHERE id = ?', bind: [name.trim(), id] }]);
		return true;
	}

	async delete(id: ProjectId): Promise<void> {
		await this.store.write([
			{ sql: 'DELETE FROM projects WHERE id = ?', bind: [id] },
			{ sql: 'UPDATE tasks SET project_id = NULL WHERE project_id = ?', bind: [id] },
			{ sql: 'UPDATE notes SET project_id = NULL WHERE project_id = ?', bind: [id] }
		]);
	}
}
