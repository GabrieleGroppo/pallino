import type { Flow } from '$lib/data/Flow';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from './Project';

export interface ProjectRepository {
	/** Every project, space by space, in their order. */
	observeProjects(): Flow<Project[]>;
	/**
	 * The project of that name in [space] (as "&" reads names), made if there isn't one; null when it would be one more
	 * than MAX_PROJECTS, unless [beyondLimit] (an import loses nothing).
	 */
	ensure(space: SpaceId, name: string, beyondLimit?: boolean): Promise<Project | null>;
	/** Renames a project; false for an empty name or one another project of its space has. */
	rename(id: ProjectId, name: string): Promise<boolean>;
	/** Gives a project the icon of [icon] (logic/projects/projectIcons.ts), or none for ""; false when it isn't there. */
	setIcon(id: ProjectId, icon: string): Promise<boolean>;
	/** Puts a project in the trash, with the id of its entry; its tasks and notes stay, without it until it comes back. */
	delete(id: ProjectId): Promise<number | null>;
}
