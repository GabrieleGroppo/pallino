import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { EVERYWHERE, type Pool, type PoolPlace } from '$lib/logic/pool/Pool';
import { tagKey } from '$lib/logic/pool/PoolLine';

/** The two places of Pallino, each a route: what to do, and what is written. */
export type Section = 'tasks' | 'notes';

/** The section of [pathname]: a note is among the notes. Null for another page (Profile, the trash). */
export function sectionOf(pathname: string): Section | null {
	const first = pathname.split('/')[1];
	return first === 'tasks' ? 'tasks' : first === 'notes' || first === 'note' ? 'notes' : null;
}

/** What is read of an address: the page's own, which can't be written, or one being made. */
export interface Address {
	searchParams: Pick<URLSearchParams, 'get' | 'has'>;
}

/**
 * What of the pool the page at [url] shows: a space, a project, or both. An address of earlier versions names the project
 * by its id ("?project="): it is looked up in [pool].
 */
export function placeFrom(url: Address, pool: Pool | null = null): PoolPlace {
	const q = url.searchParams;
	const project = pool?.projects.find((p) => p.id === q.get('project'));
	const place: PoolPlace = { space: (q.get('space') as SpaceId | null) || project?.space || null, tag: q.get('tag') || (project ? tagKey(project.name) : null) };
	return pool ? pool.stillThere(place) : place;
}

function query(params: Record<string, string | null | undefined>): string {
	const q = new URLSearchParams();
	for (const [k, v] of Object.entries(params)) if (v) q.set(k, v);
	const s = q.toString();
	return s ? `?${s}` : '';
}

export function placeHref(section: Section, place: PoolPlace = EVERYWHERE, extra: Record<string, string | null> = {}): string {
	return `/${section}${query({ space: place.space, tag: place.tag, ...extra })}`;
}

export function taskHref(place: PoolPlace, task: TaskId | null): string {
	return placeHref('tasks', place, { task });
}

export function noteHref(id: NoteId, extra: Record<string, string | null> = {}): string {
	return `/note/${id}${query(extra)}`;
}

/** The page of the spaces, with [space] open in it. */
export function spacesHref(space: SpaceId | null = null): string {
	return `/spaces${query({ space })}`;
}
