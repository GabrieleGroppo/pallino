import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';

/** The two sections of Pallino, each a route. Lists and bookmarks are kinds of notes: Notes' filter shows them. */
export type Section = 'tasks' | 'notes';

/** What Notes shows: everything written, as on the phone, or one kind of it (its tabs). */
export type NoteKind = 'all' | 'notes' | 'lists' | 'bookmarks';

/** What part of the data a list shows: everything, a space, or a project of a space. */
export interface Scope {
	space: SpaceId | null;
	project: ProjectId | null;
}

export const ALL: Scope = { space: null, project: null };

const LAST_SECTION = 'pallino.section';
const LAST_SPACE = 'pallino.space';

/**
 * The section of [pathname] ("/notes?space=…" → notes), or null for another page (a note, Profile). "/lists" and
 * "/bookmarks", sections of their own once, are Notes: their addresses lead to it.
 */
export function sectionOf(pathname: string): Section | null {
	const first = pathname.split('/')[1];
	if (first === 'tasks') return 'tasks';
	return first === 'notes' || first === 'lists' || first === 'bookmarks' ? 'notes' : null;
}

/** The kind of notes [url] shows (its "kind"): everything, unless it says. */
export function kindFrom(url: URL): NoteKind {
	const kind = url.searchParams.get('kind');
	return kind === 'notes' || kind === 'lists' || kind === 'bookmarks' ? kind : 'all';
}

/** [kind] as an address has it: everything says nothing. */
export function kindParam(kind: NoteKind): string | null {
	return kind === 'all' ? null : kind;
}

/** The place shown last on this computer ("tasks", "notes", or Notes on a kind: "lists", "bookmarks"). */
function lastPlace(): string {
	try {
		return localStorage.getItem(LAST_SECTION) ?? '';
	} catch {
		// no storage (a private window, blocked site data)
		return '';
	}
}

/** The section shown last on this computer: Pallino opens there. Tasks the first time. */
export function lastSection(): Section {
	return sectionOf(`/${lastPlace()}`) ?? 'tasks';
}

/** The kind of notes shown last, when the last section was Notes on one. */
export function lastKind(): NoteKind {
	const place = lastPlace();
	return place === 'lists' || place === 'bookmarks' ? place : 'all';
}

/** The space chosen last on this computer, or null for all of them: Pallino opens in it, as the phone does. */
export function lastSpace(): SpaceId | null {
	try {
		return (localStorage.getItem(LAST_SPACE) as SpaceId | null) || null;
	} catch {
		return null;
	}
}

export function rememberPlace(section: Section, kind: NoteKind, space: SpaceId | null) {
	try {
		localStorage.setItem(LAST_SECTION, section === 'notes' && (kind === 'lists' || kind === 'bookmarks') ? kind : section);
		if (space) localStorage.setItem(LAST_SPACE, space);
		else localStorage.removeItem(LAST_SPACE);
	} catch {
		// not kept: Pallino opens on Tasks
	}
}

export function scopeFrom(url: URL): Scope {
	return {
		space: (url.searchParams.get('space') as SpaceId | null) || null,
		project: (url.searchParams.get('project') as ProjectId | null) || null
	};
}

function query(params: Record<string, string | null | undefined>): string {
	const q = new URLSearchParams();
	for (const [k, v] of Object.entries(params)) if (v) q.set(k, v);
	const s = q.toString();
	return s ? `?${s}` : '';
}

export function sectionHref(section: Section, scope: Scope = ALL, extra: Record<string, string | null> = {}): string {
	return `/${section}${query({ space: scope.space, project: scope.project, ...extra })}`;
}

export function taskHref(scope: Scope, task: TaskId | null, extra: Record<string, string | null> = {}): string {
	return sectionHref('tasks', scope, { task, ...extra });
}

export function noteHref(id: NoteId, extra: Record<string, string | null> = {}): string {
	return `/note/${id}${query(extra)}`;
}
