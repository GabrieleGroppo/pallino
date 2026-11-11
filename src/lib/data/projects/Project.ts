import type { ProjectId, SpaceId } from '$lib/data/ids';
import { projectKey } from '$lib/logic/tasks/TaskLanguage';

/** How many projects a space has at most (data/projects, MAX_PROJECTS): import, restore and the trash can go beyond. */
export const MAX_PROJECTS = 10;

/** A project inside a space (no subprojects). Tasks and notes can belong to one. */
export interface Project {
	id: ProjectId;
	space: SpaceId;
	name: string;
}

/**
 * Two project names are the same project when they differ only in case, spaces or punctuation, as "&" reads them
 * ("Charity dinner", "charity-dinner"). A name of only symbols is compared as written.
 */
export function sameProjectName(a: string, b: string): boolean {
	const ka = projectKey(a);
	const kb = projectKey(b);
	return ka === '' || kb === '' ? a.trim().toLowerCase() === b.trim().toLowerCase() : ka === kb;
}
