import type { Flow } from '$lib/data/Flow';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from './Project';

export interface ProjectRepository {
	/** Every project, space by space, in their order. */
	observeProjects(): Flow<Project[]>;
	/** The project of that name in [space] (as "&" reads names), made if there isn't one. */
	ensure(space: SpaceId, name: string): Promise<Project>;
	/** Renames a project; false for an empty name or one another project of its space has. */
	rename(id: ProjectId, name: string): Promise<boolean>;
	/** Deletes a project; its tasks and notes stay, without it. */
	delete(id: ProjectId): Promise<void>;
}
