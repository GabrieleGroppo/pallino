import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { noteFrom, noteJson, projectFrom, projectJson, spaceFrom, spaceJson, taskFrom, taskJson } from '$lib/data/transfer/Backup';
import { isoDateTime, parseIsoDateTime, type LocalDateTime } from '$lib/logic/time';

/* The trash (data/Trash.kt): what was deleted in the last 30 days, kept as TrashCodec's JSON so a backup carries it. */

export const TRASH_DAYS = 30;

export type LinkField = 'Parent' | 'Note' | 'Project';

/** A link that a deletion changed on something that stayed; putting the deleted thing back sets it to [before]. */
export interface Relink {
	field: LinkField;
	before: string;
	after: string | null;
	taskId: TaskId | null;
	noteId: NoteId | null;
}

export interface Trashed {
	id: number;
	at: LocalDateTime;
	label: string;
	tasks: Task[];
	taskIndex: number;
	notes: Note[];
	noteIndex: number;
	projects: Project[];
	projectIndex: number;
	space: Space | null;
	relinks: Relink[];
	spaceNames: Record<SpaceId, string>;
}

export function trashedJson(e: Trashed): Record<string, unknown> {
	return {
		version: 2,
		id: e.id,
		at: isoDateTime(e.at),
		label: e.label,
		spaceNames: Object.entries(e.spaceNames).map(([id, name]) => ({ id, name })),
		tasks: e.tasks.map((t) => taskJson(t)),
		taskIndex: e.taskIndex,
		notes: e.notes.map(noteJson),
		noteIndex: e.noteIndex,
		projects: e.projects.map(projectJson),
		projectIndex: e.projectIndex,
		space: e.space ? spaceJson(e.space) : null,
		relinks: e.relinks.map((r) => ({ field: r.field, before: r.before, after: r.after, task: r.taskId, note: r.noteId }))
	};
}

/** null for an entry that can't be read (it is then left out). */
export function readTrashed(o: Record<string, unknown>): Trashed | null {
	try {
		const list = (key: string) => (Array.isArray(o[key]) ? (o[key] as Record<string, unknown>[]) : []);
		const at = parseIsoDateTime(o.at as string);
		if (typeof o.id !== 'number' || at == null || typeof o.label !== 'string') return null;
		return {
			id: o.id,
			at,
			label: o.label,
			spaceNames: Object.fromEntries(list('spaceNames').map((x) => [x.id as SpaceId, String(x.name)])),
			tasks: list('tasks').map((t) => taskFrom(t)),
			taskIndex: typeof o.taskIndex === 'number' ? o.taskIndex : 0,
			notes: list('notes').map(noteFrom),
			noteIndex: typeof o.noteIndex === 'number' ? o.noteIndex : 0,
			projects: list('projects').map(projectFrom),
			projectIndex: typeof o.projectIndex === 'number' ? o.projectIndex : 0,
			space: o.space && typeof o.space === 'object' ? spaceFrom(o.space as Record<string, unknown>) : null,
			relinks: list('relinks').map((r) => ({
				field: r.field as LinkField,
				before: String(r.before),
				after: typeof r.after === 'string' ? r.after : null,
				taskId: typeof r.task === 'string' ? (r.task as TaskId) : null,
				noteId: typeof r.note === 'string' ? (r.note as NoteId) : null
			}))
		};
	} catch {
		return null;
	}
}
