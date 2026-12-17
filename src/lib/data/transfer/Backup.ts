import type { NoteId, PlaceId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import { noteTypeOf, type Note } from '$lib/data/notes/Note';
import type { Place } from '$lib/data/places/Place';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { MAX_DURATION_MINUTES, type Reminder, type Task } from '$lib/data/tasks/Task';
import { readHabit } from '$lib/data/local/codecs';
import { readTrashed, trashedJson, type Trashed } from '$lib/data/trash/Trash';
import { readRecurrence, recurrenceJson } from '$lib/logic/tasks/recurrence';
import { decodeReminder, encodeReminder } from '$lib/logic/tasks/reminders';
import { isoDate, type LocalDate } from '$lib/logic/time';

/*
 * A full backup as JSON (data/Backup.kt), the file both apps write and read: every space, task, note, project, place
 * and preference, with their ids. Days are epoch days, or days from the day of import with relativeDates (the demo).
 * Version 8; files from version 5 on are read here. Older ones (tasks by number, spaces by position) are read by the
 * phone, which can then write a new backup.
 */

const FORMAT = 'pallino-backup';
export const BACKUP_VERSION = 8;

export interface BackupContents {
	tasks: Task[];
	notes: Note[];
	/** null for a file without preferences (the demo): importing it keeps this computer's. */
	settings: Record<string, string> | null;
	exportedAt: string;
	spaces: Space[];
	projects: Project[];
	places: Place[];
	trash: Trashed[];
}

export class BackupError extends Error {}

export function taskJson(t: Task, base = 0): Record<string, unknown> {
	const o: Record<string, unknown> = {
		id: t.id,
		space: t.space,
		title: t.title,
		desc: t.desc,
		due: t.day == null ? null : t.day - base,
		time: t.time,
		deadline: t.deadline == null ? null : t.deadline - base,
		deadlineTime: t.deadlineTime,
		prio: t.prio
	};
	if (t.durationMinutes != null) o.durationMinutes = t.durationMinutes;
	Object.assign(o, { tags: t.tags, who: t.who, location: t.location, done: t.done });
	if (t.started) o.started = true;
	Object.assign(o, {
		noteId: t.noteId,
		parentId: t.parentId,
		projectId: t.projectId,
		reminders: t.reminders.map(encodeReminder),
		recurrence: t.recurrence ? recurrenceJson(t.recurrence) : null,
		habit: {
			total: t.habit.total,
			streak: t.habit.streak,
			best: t.habit.best,
			lastCompleted: t.habit.lastCompleted == null ? null : isoDate(t.habit.lastCompleted),
			lastScheduled: t.habit.lastScheduled == null ? null : isoDate(t.habit.lastScheduled)
		}
	});
	if (t.source) o.source = t.source;
	return o;
}

const s = (v: unknown, fallback = '') => (typeof v === 'string' ? v : fallback);
const strings = (v: unknown) => (Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []);
const orNull = <T extends string>(v: unknown) => (typeof v === 'string' ? (v as T) : null);
const day = (v: unknown, base: number): LocalDate | null => (typeof v === 'number' ? base + Math.floor(v) : null);

export function taskFrom(o: Record<string, unknown>, base = 0): Task {
	if (typeof o.id !== 'string' || typeof o.space !== 'string' || typeof o.title !== 'string') throw new BackupError('A task without id, space or title');
	const minutes = typeof o.durationMinutes === 'number' ? o.durationMinutes : 0;
	return {
		id: o.id as TaskId,
		space: o.space as SpaceId,
		title: o.title,
		desc: s(o.desc),
		day: day(o.due, base),
		time: s(o.time),
		deadline: day(o.deadline, base),
		deadlineTime: s(o.deadlineTime),
		prio: typeof o.prio === 'number' ? o.prio : 4,
		durationMinutes: minutes >= 1 && minutes <= MAX_DURATION_MINUTES ? minutes : null,
		tags: strings(o.tags),
		who: s(o.who),
		location: s(o.location),
		done: o.done === true,
		started: o.started === true,
		noteId: orNull<NoteId>(o.noteId),
		parentId: orNull<TaskId>(o.parentId),
		projectId: orNull<ProjectId>(o.projectId),
		reminders: strings(o.reminders)
			.map(decodeReminder)
			.filter((r): r is Reminder => r != null),
		recurrence: readRecurrence(o.recurrence),
		habit: readHabit(o.habit),
		source: s(o.source)
	};
}

export function spaceJson(sp: Space): Record<string, unknown> {
	return { id: sp.id, name: sp.name, palette: sp.palette, prompt: sp.prompt, people: sp.people.map((p) => ({ name: p.name, role: p.role })) };
}

export function spaceFrom(o: Record<string, unknown>): Space {
	if (typeof o.name !== 'string') throw new BackupError('A space without a name');
	return {
		id: (typeof o.id === 'string' && o.id !== '' ? o.id : crypto.randomUUID()) as SpaceId,
		name: o.name,
		palette: typeof o.palette === 'number' ? o.palette : 0,
		prompt: s(o.prompt),
		people: (Array.isArray(o.people) ? o.people : [])
			.filter((p): p is Record<string, unknown> => p != null && typeof p === 'object' && typeof (p as Record<string, unknown>).name === 'string')
			.map((p) => ({ name: p.name as string, role: s(p.role) }))
	};
}

export function noteJson(n: Note): Record<string, unknown> {
	const o: Record<string, unknown> = {
		id: n.id,
		space: n.space,
		title: n.title,
		body: n.body,
		pinned: n.pinned,
		tags: n.tags,
		projectId: n.projectId,
		type: n.type,
		archived: n.archived
	};
	if (n.createdAt) o.createdAt = n.createdAt;
	return o;
}

export function noteFrom(o: Record<string, unknown>): Note {
	if (typeof o.id !== 'string' || typeof o.space !== 'string' || typeof o.title !== 'string' || typeof o.body !== 'string') {
		throw new BackupError('A note without id, space, title or text');
	}
	const created = typeof o.createdAt === 'string' && !Number.isNaN(Date.parse(o.createdAt)) ? o.createdAt : null;
	return {
		id: o.id as NoteId,
		space: o.space as SpaceId,
		title: o.title,
		body: o.body,
		pinned: o.pinned === true,
		tags: strings(o.tags),
		projectId: orNull<ProjectId>(o.projectId),
		type: noteTypeOf(s(o.type)),
		archived: o.archived === true,
		createdAt: created
	};
}

/** The icon only when there is one: an earlier version reads the rest as before. */
export function projectJson(p: Project): Record<string, unknown> {
	return { id: p.id, space: p.space, name: p.name, ...(p.icon ? { icon: p.icon } : {}) };
}

export function projectFrom(o: Record<string, unknown>): Project {
	if (typeof o.id !== 'string' || typeof o.space !== 'string' || typeof o.name !== 'string') throw new BackupError('A project without id, space or name');
	return { id: o.id as ProjectId, space: o.space as SpaceId, name: o.name, icon: typeof o.icon === 'string' ? o.icon : '' };
}

export function isBackup(text: string): boolean {
	if (!text.trimStart().startsWith('{')) return false;
	try {
		return (JSON.parse(text) as Record<string, unknown>).format === FORMAT;
	} catch {
		return false;
	}
}

export interface BackupData {
	spaces: Space[];
	projects: Project[];
	places: Place[];
	tasks: Task[];
	notes: Note[];
	settings: Record<string, string> | null;
	trash?: Trashed[];
}

/** The backup's text; with [relativeDates] days count from [today] (as the demo is written). */
export function writeBackup(data: BackupData, options: { relativeDates?: boolean; today: LocalDate }): string {
	const base = options.relativeDates ? options.today : 0;
	const root: Record<string, unknown> = { format: FORMAT, version: BACKUP_VERSION, exportedAt: new Date().toISOString() };
	if (options.relativeDates) root.relativeDates = true;
	if (data.settings) root.settings = data.settings;
	root.spaces = data.spaces.map(spaceJson);
	root.projects = data.projects.map(projectJson);
	root.places = data.places.map((p) => ({ id: p.id, name: p.name }));
	root.tasks = data.tasks.map((t) => taskJson(t, base));
	root.notes = data.notes.map(noteJson);
	if (data.trash && data.trash.length > 0) root.trash = data.trash.map(trashedJson);
	return JSON.stringify(root, null, 2);
}

export function readBackup(text: string, today: LocalDate): BackupContents {
	let root: Record<string, unknown>;
	try {
		root = JSON.parse(text);
	} catch {
		throw new BackupError('This file is not a Pallino backup');
	}
	if (root?.format !== FORMAT) throw new BackupError('This file is not a Pallino backup');
	const version = typeof root.version === 'number' ? root.version : 1;
	if (version < 5) throw new BackupError('This backup is from before Pallino 0.10: restore it on the phone, then make a new backup there');
	const base = root.relativeDates === true ? today : 0;
	const objects = (key: string) => (Array.isArray(root[key]) ? (root[key] as unknown[]) : []).filter((x): x is Record<string, unknown> => x != null && typeof x === 'object');
	const settings =
		root.settings && typeof root.settings === 'object'
			? Object.fromEntries(Object.entries(root.settings as Record<string, unknown>).filter(([, v]) => typeof v === 'string')) as Record<string, string>
			: null;
	return {
		tasks: objects('tasks').map((o) => taskFrom(o, base)),
		notes: objects('notes').map(noteFrom),
		settings,
		exportedAt: s(root.exportedAt),
		spaces: objects('spaces').map(spaceFrom),
		projects: objects('projects').map(projectFrom),
		places: objects('places')
			.filter((p) => typeof p.id === 'string' && typeof p.name === 'string')
			.map((p) => ({ id: p.id as PlaceId, name: p.name as string })),
		trash: objects('trash')
			.map(readTrashed)
			.filter((t): t is Trashed => t != null)
	};
}
