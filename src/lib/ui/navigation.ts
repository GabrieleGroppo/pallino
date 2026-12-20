import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';

/** The two sections of Pallino, each a route. Bookmarks are a kind of notes: Notes' filter shows them. */
export type Section = 'tasks' | 'notes';

/**
 * What Notes shows: notes or bookmarks (its two fixed tabs, as on the phone). Lists aren't a kind of their own
 * any more: a list is written in a note, and the lists made before are among the notes.
 */
export type NoteKind = 'notes' | 'bookmarks';

/** What part of the data a list shows: everything, a space, a project of a space, or its inbox. */
export interface Scope {
	space: SpaceId | null;
	project: ProjectId | null;
	/** What is in none of the space's projects. */
	inbox?: boolean;
}

export const ALL: Scope = { space: null, project: null };

const LAST_SECTION = 'pallino.section';
const LAST_SPACE = 'pallino.space';
const SIDEBAR = 'pallino.sidebar';

/**
 * The section of [pathname] ("/notes?space=…" → notes), or null for another page (a note, Profile). "/lists" and
 * "/bookmarks", sections of their own once, are Notes: their addresses lead to it.
 */
export function sectionOf(pathname: string): Section | null {
	const first = pathname.split('/')[1];
	if (first === 'tasks') return 'tasks';
	return first === 'notes' || first === 'lists' || first === 'bookmarks' ? 'notes' : null;
}

/** The kind of notes [url] shows (its "kind"): notes, unless it says bookmarks. */
export function kindFrom(url: URL): NoteKind {
	return url.searchParams.get('kind') === 'bookmarks' ? 'bookmarks' : 'notes';
}

/** [kind] as an address has it: notes is the default and says nothing. */
export function kindParam(kind: NoteKind): string | null {
	return kind === 'bookmarks' ? 'bookmarks' : null;
}

/** The place shown last on this computer ("tasks", "notes", or Notes on a kind: "bookmarks"). */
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
	return lastPlace() === 'bookmarks' ? 'bookmarks' : 'notes';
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
		localStorage.setItem(LAST_SECTION, section === 'notes' && kind === 'bookmarks' ? kind : section);
		if (space) localStorage.setItem(LAST_SPACE, space);
		else localStorage.removeItem(LAST_SPACE);
	} catch {
		// not kept: Pallino opens on Tasks
	}
}

/** Whether the sidebar was left collapsed on this computer. */
export function sidebarCollapsed(): boolean {
	try {
		return localStorage.getItem(SIDEBAR) === 'collapsed';
	} catch {
		return false;
	}
}

export function rememberSidebar(collapsed: boolean) {
	try {
		if (collapsed) localStorage.setItem(SIDEBAR, 'collapsed');
		else localStorage.removeItem(SIDEBAR);
	} catch {
		// not kept: it is open at the next start
	}
}

export function scopeFrom(url: Pick<URL, 'searchParams'>): Scope {
	const space = (url.searchParams.get('space') as SpaceId | null) || null;
	const project = (url.searchParams.get('project') as ProjectId | null) || null;
	// of all spaces together, "no project" is a filter of Notes: an inbox is a space's
	return { space, project, inbox: space != null && project == null && url.searchParams.get('noProject') === '1' };
}

function query(params: Record<string, string | null | undefined>): string {
	const q = new URLSearchParams();
	for (const [k, v] of Object.entries(params)) if (v) q.set(k, v);
	const s = q.toString();
	return s ? `?${s}` : '';
}

export function sectionHref(section: Section, scope: Scope = ALL, extra: Record<string, string | null> = {}): string {
	return `/${section}${query({ space: scope.space, project: scope.project, noProject: scope.inbox ? '1' : null, ...extra })}`;
}

/** What of [url]'s page stays when the space or the project changes: the days of Tasks; the tab, the archive, the templates of Notes. */
export function keptView(url: URL): Record<string, string | null> {
	const p = url.searchParams;
	const section = sectionOf(url.pathname);
	if (section === 'tasks') return { when: p.get('when') };
	if (section === 'notes') return { kind: kindParam(kindFrom(url)), archived: p.get('archived'), templates: p.get('templates') };
	return {};
}

export function taskHref(scope: Scope, task: TaskId | null, extra: Record<string, string | null> = {}): string {
	return sectionHref('tasks', scope, { task, ...extra });
}

export function noteHref(id: NoteId, extra: Record<string, string | null> = {}): string {
	return `/note/${id}${query(extra)}`;
}

/** The page of the spaces, with [space] open in it. */
export function spacesHref(space: SpaceId | null = null): string {
	return `/spaces${query({ space })}`;
}
