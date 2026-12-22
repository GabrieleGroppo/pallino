import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';

/** The two sections of Pallino, each a route. */
export type Section = 'tasks' | 'notes';

/** What part of the data a list shows: everything, a space, a project of a space, or its inbox. */
export interface Scope {
	space: SpaceId | null;
	project: ProjectId | null;
	/** What is in none of the space's projects. */
	inbox?: boolean;
}

export const ALL: Scope = { space: null, project: null };

/** Re-enable the timer, its route and its shortcuts together. */
export const POMODORO_ENABLED = false;

/**
 * The calendar view of Tasks, off for now: a computer has the list and the board, and a calendar or a timeline asked
 * for there (a stored view, `?view=calendar`, `G D`) is the list. Its screen and its tests stay for when it is back.
 */
export const CALENDAR_ENABLED = false;

/**
 * A phone's task views other than the list (the board, the timeline), off for now: a phone shows Tasks as a list, with
 * no tabs of views, and a board or a timeline asked for there (a stored view, `?view=`, `G D`) is the list. Their
 * screens and tests stay for when they are back.
 */
export const PHONE_TASK_VIEWS_ENABLED = false;

const LAST_SECTION = 'pallino.section';
const LAST_SPACE = 'pallino.space';

/** The section of [pathname] ("/notes?space=…" → notes), or null for another page (a note, Profile). */
export function sectionOf(pathname: string): Section | null {
	const first = pathname.split('/')[1];
	return first === 'tasks' || first === 'notes' ? first : null;
}

/** The place shown last on this computer: "tasks" or "notes". */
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

/** The space chosen last on this computer, or null for all of them: Pallino opens in it, as the phone does. */
export function lastSpace(): SpaceId | null {
	try {
		return (localStorage.getItem(LAST_SPACE) as SpaceId | null) || null;
	} catch {
		return null;
	}
}

export function rememberPlace(section: Section, space: SpaceId | null) {
	try {
		localStorage.setItem(LAST_SECTION, section);
		if (space) localStorage.setItem(LAST_SPACE, space);
		else localStorage.removeItem(LAST_SPACE);
	} catch {
		// not kept: Pallino opens on Tasks
	}
}

/** What is read of an address: the page's own, which can't be written, or one being made. */
interface Address {
	searchParams: Pick<URLSearchParams, 'get' | 'has'>;
}

interface PageAddress extends Address {
	pathname: string;
}

export function scopeFrom(url: Address): Scope {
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

/** What of [url]'s page stays when the space or the project changes: the days of Tasks; the archive, the templates of Notes. */
export function keptView(url: PageAddress): Record<string, string | null> {
	const p = url.searchParams;
	const section = sectionOf(url.pathname);
	if (section === 'tasks') return { when: p.get('when') };
	if (section === 'notes') return { archived: p.get('archived'), templates: p.get('templates') };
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
