import type { Space } from '$lib/data/spaces/Space';

/** A part of the path a page is at: ~, a place of Pallino's, a space, a folder in it, a library of Notes, or the page's own title. */
export interface Crumb {
	kind: 'root' | 'place' | 'space' | 'folder' | 'library' | 'title';
	name: string;
	href: string;
	space?: Space;
	icon?: string;
}
