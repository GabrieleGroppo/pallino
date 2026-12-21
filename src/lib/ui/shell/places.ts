import type { Space } from '$lib/data/spaces/Space';
import { POMODORO_ENABLED, sectionHref, type Scope, type Section } from '$lib/ui/navigation';
import { projectIconName } from '$lib/ui/projects/projectIcons';
import type { SidebarSpace } from './ShellViewModel.svelte';

/*
 * What a phone's Go to folder lists (ui/workspace/FolderPaths.kt): Pallino's own places, each an icon in its colour, and
 * the user's folders, their spaces and projects, by their path.
 */

export interface Place {
	/** Its path ("~/tasks/"), and what it is found by. */
	path: string;
	/** Its name in the path; none for Home, which is "~". */
	name: string;
	href: string;
	icon: string;
	colour: string;
}

const place = (name: string, href: string, icon: string, colour: string): Place => ({ path: name ? `~/${name}/` : '~/', name, href, icon, colour });

/** Pallino's places, in the order they are shown. */
export const PLACES: Place[] = [
	place('', '/home', 'home', '#8a6a4f'),
	place('tasks', '/tasks', 'tasks', '#477bb9'),
	place('notes', '/notes', 'noteDoc', '#c77c29'),
	place('spaces', '/spaces', 'layers', '#438776'),
	place('search', '/search', 'search', '#4f63b5'),
	...(POMODORO_ENABLED ? [place('pomodoro', '/pomodoro', 'tomato', '#c9503c')] : []),
	place('profile', '/profile', 'person', '#6c7683'),
	place('trash', '/trash', 'trash', '#8b6f63')
];

/** The colour of the place called [name] ("tasks"); null for no place of Pallino's. */
export function placeOf(name: string): Place | null {
	return PLACES.find((p) => p.name === name.toLowerCase()) ?? null;
}

export interface OwnFolder {
	path: string;
	/** The path of the folder it is in. */
	parent: string;
	name: string;
	href: string;
	space: Space;
	/** The icon of a project or of Loose; null for a space, which has its shape. */
	icon: string | null;
}

/** The spaces of [section], each followed by its Loose and its projects; of Tasks, then of Notes, without one. */
export function ownFolders(spaces: SidebarSpace[], section?: Section): OwnFolder[] {
	return (section ? [section] : (['tasks', 'notes'] as const)).flatMap((sec) =>
		spaces.flatMap(({ space, projects }) => {
			const parent = `~/${sec}/`;
			const root = `${parent}${space.name}/`;
			const inside = (name: string, icon: string, scope: Partial<Scope>): OwnFolder => ({
				path: `${root}${name}/`,
				parent: root,
				name,
				href: sectionHref(sec, { space: space.id, project: null, ...scope }),
				space,
				icon
			});
			return [
				{ path: root, parent, name: space.name, href: sectionHref(sec, { space: space.id, project: null }), space, icon: null },
				inside('Loose', 'inbox', { inbox: true }),
				...projects.map((p) => inside(p.name, projectIconName(p.icon), { project: p.id }))
			];
		})
	);
}

/**
 * The [items] whose path has every word of [query] ("uni thesis", "~/tasks/uni"), best first: those whose name starts
 * with its last word, then the ones higher up. All of them, as they are, for no words.
 */
export function matching<T extends { path: string; name: string }>(items: T[], query: string): T[] {
	const words = query.toLowerCase().split(/[~/\s]+/).filter(Boolean);
	if (words.length === 0) return items;
	const last = words[words.length - 1];
	const starts = (x: T) => Number(x.name.toLowerCase().startsWith(last));
	const depth = (x: T) => x.path.split('/').length;
	return items
		.filter((x) => words.every((w) => x.path.toLowerCase().includes(w)))
		.sort((a, b) => starts(b) - starts(a) || depth(a) - depth(b));
}

export interface FolderMatches {
	places: Place[];
	own: OwnFolder[];
	/** What Enter opens: the best of both. */
	best: Place | OwnFolder | null;
}

/**
 * What Go to folder shows for [query], opened from [section]: that section's folders, and the other's too for words that
 * are in none of them.
 */
export function goTo(spaces: SidebarSpace[], section: Section | undefined, query: string): FolderMatches {
	const find = (own: OwnFolder[]) => matching<Place | OwnFolder>([...PLACES, ...own], query);
	let all = find(ownFolders(spaces, section));
	if (all.length === 0) all = find(ownFolders(spaces));
	return {
		places: all.filter((x): x is Place => !('space' in x)),
		own: all.filter((x): x is OwnFolder => 'space' in x),
		best: all[0] ?? null
	};
}
