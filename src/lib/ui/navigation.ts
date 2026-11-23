import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';

/** The sections of the sidebar, each a route. */
export type Section = 'tasks' | 'notes' | 'lists' | 'bookmarks';

/** What part of the data a list shows: everything, a space, or a project of a space. */
export interface Scope {
	space: SpaceId | null;
	project: ProjectId | null;
}

export const ALL: Scope = { space: null, project: null };

const LAST_SECTION = 'pallino.section';

/** The section of [pathname] ("/notes?space=…" → notes), or null for another page (a note, Profile). */
export function sectionOf(pathname: string): Section | null {
	const first = pathname.split('/')[1];
	return first === 'tasks' || first === 'notes' || first === 'lists' || first === 'bookmarks' ? first : null;
}

/** The section shown last on this computer: Pallino opens there. Tasks the first time. */
export function lastSection(): Section {
	try {
		return sectionOf(`/${localStorage.getItem(LAST_SECTION) ?? ''}`) ?? 'tasks';
	} catch {
		// no storage (a private window, blocked site data)
		return 'tasks';
	}
}

export function rememberSection(section: Section) {
	try {
		localStorage.setItem(LAST_SECTION, section);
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
