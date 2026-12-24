import { newNoteId, newPlaceId, newProjectId, newSpaceId, newTaskId, type NoteId, type ProjectId, type SpaceId, type TaskId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Place } from '$lib/data/places/Place';
import { sameProjectName, type Project } from '$lib/data/projects/Project';
import { PALETTE_COUNT, freeSpaceName, personKey, sameSpaceName, type Space } from '$lib/data/spaces/Space';
import { availablePalette } from '$lib/data/spaces/spacePalettes';
import { ME, type Task } from '$lib/data/tasks/Task';
import type { BackupContents } from './Backup';

/*
 * A backup added to what is here (the app's DataEditor.importBackup, Profile → Import): nothing here is changed or
 * deleted. Its spaces and projects join the ones with the same name (a space takes the people it doesn't have, and the
 * backup's prompt if it has none), its places the known ones; tasks get new ids, and a note whose id another note has
 * gets a new one. What is already here as in the backup is not added again (a note with the same id and content, a task
 * the same in all but its id), so importing a file twice adds nothing; a note changed since comes in as a copy. A start
 * with nothing in it (only the Personal space it begins with) takes the backup's spaces in their order. The preferences
 * stay, unless there is no user yet (the welcome): then they come with the backup.
 *
 * Restoring (replacing everything) is another thing: SqliteTransferRepository.restoreBackup, for the automatic backups.
 */

export interface Here {
	spaces: Space[];
	projects: Project[];
	places: Place[];
	tasks: Task[];
	notes: Note[];
	trash: number;
	/** Whether there is a user yet: without one (the welcome) the backup's preferences come too. */
	hasUser: boolean;
	/** Whether the space a new start has is on a Pallino Cloud account: then it stays, so the account doesn't lose it. */
	startOnAccount: boolean;
}

export interface ImportPlan {
	/** The space a new start has, given up for the backup's (null: kept). */
	dropSpace: SpaceId | null;
	/** Every space as it is after: the ones here changed (people, prompt) and the new ones, in their order. */
	spaces: Space[];
	projects: Project[];
	places: Place[];
	/** New, in the backup's order: they go above what is here. */
	notes: Note[];
	tasks: Task[];
	settings: Record<string, string> | null;
}

/** [v] as JSON with its keys sorted: the same content whatever order a reader made its fields in. */
function canonical(v: unknown): string {
	if (Array.isArray(v)) return `[${v.map(canonical).join(',')}]`;
	if (v && typeof v === 'object')
		return `{${Object.keys(v as object)
			.sort()
			.map((k) => `${JSON.stringify(k)}:${canonical((v as Record<string, unknown>)[k])}`)
			.join(',')}}`;
	return JSON.stringify(v ?? null);
}
const sameNote = (a: Note, b: Note) => canonical({ ...a, createdAt: null }) === canonical({ ...b, createdAt: null });
/** A task's content without its id, to find the same task here. */
const taskKey = (t: Task) => canonical({ ...t, id: '' });

export function planImport(here: Here, b: BackupContents, ids = { space: newSpaceId, project: newProjectId, place: newPlaceId, note: newNoteId, task: newTaskId }): ImportPlan {
	const s0 = here.spaces[0];
	const empty =
		here.tasks.length === 0 &&
		here.notes.length === 0 &&
		here.projects.length === 0 &&
		here.trash === 0 &&
		here.spaces.length === 1 &&
		s0.name === 'Personal' &&
		s0.prompt.trim() === '' &&
		s0.people.length === 0 &&
		!here.startOnAccount;
	const spaces: Space[] = empty ? [] : here.spaces.map((s) => ({ ...s, people: [...s.people] }));
	// a space for every task, note and project, as when a backup replaces everything
	const theirs = [...b.spaces];
	for (const id of [...new Set([...b.tasks.map((t) => t.space), ...b.notes.map((n) => n.space), ...b.projects.map((p) => p.space)])]) {
		if (!theirs.some((s) => s.id === id)) theirs.push({ id, name: `Space ${theirs.length + 1}`, palette: theirs.length % PALETTE_COUNT, prompt: '', people: [] });
	}
	const joinSpace = (s: Space): SpaceId => {
		const i = spaces.findIndex((x) => sameSpaceName(x.name, s.name));
		if (i < 0) {
			const id = spaces.some((x) => x.id === s.id) || here.spaces.some((x) => x.id === s.id) ? ids.space() : s.id;
			spaces.push({ ...s, id, palette: availablePalette(spaces, s.palette), name: freeSpaceName(s.name.trim() || `Space ${spaces.length + 1}`, spaces.map((x) => x.name)) });
			return id;
		}
		const x = spaces[i];
		const people = s.people.filter((p) => !x.people.some((q) => personKey(q.name) === personKey(p.name)));
		spaces[i] = { ...x, prompt: x.prompt.trim() === '' ? s.prompt : x.prompt, people: [...x.people, ...people] };
		return x.id;
	};
	const spaceOf = new Map(theirs.map((s) => [s.id, joinSpace(s)]));
	if (spaces.length === 0) spaces.push(s0);

	const projects = [...here.projects];
	const newProjects: Project[] = [];
	const projectOf = new Map<ProjectId, ProjectId>();
	for (const p of b.projects) {
		const space = spaceOf.get(p.space)!;
		const found =
			projects.find((x) => x.id === p.id && x.space === space) ?? projects.find((x) => x.space === space && sameProjectName(x.name, p.name));
		if (found) projectOf.set(p.id, found.id);
		else {
			const made: Project = { id: projects.some((x) => x.id === p.id) ? ids.project() : p.id, space, name: p.name.trim(), icon: p.icon };
			projects.push(made);
			newProjects.push(made);
			projectOf.set(p.id, made.id);
		}
	}
	const places: Place[] = [];
	for (const p of b.places) {
		if ([...here.places, ...places].some((x) => x.name.toLowerCase() === p.name.toLowerCase())) continue;
		places.push({ ...p, id: [...here.places, ...places].some((x) => x.id === p.id) ? ids.place() : p.id });
	}

	const noteOf = new Map<NoteId, NoteId>();
	const notesHere = new Map(here.notes.map((x) => [x.id, x]));
	const newNoteIds = new Set<string>();
	const newNotes: Note[] = [];
	for (const n of b.notes) {
		const m: Note = { ...n, space: spaceOf.get(n.space)!, projectId: n.projectId ? (projectOf.get(n.projectId) ?? null) : null };
		const found = notesHere.get(n.id);
		// the same note, whether or not one of the two knows when it was made (older backups don't)
		if (found && sameNote(found, m)) noteOf.set(n.id, n.id);
		else {
			const id = !found && !newNoteIds.has(n.id) ? n.id : ids.note();
			newNoteIds.add(id);
			newNotes.push({ ...m, id });
			noteOf.set(n.id, id);
		}
	}

	const byId = new Map(b.tasks.map((t) => [t.id, t]));
	const depth = (t: Task) => {
		let d = 0;
		let x: Task | undefined = t;
		while (x?.parentId && d < b.tasks.length) {
			x = byId.get(x.parentId);
			d++;
		}
		return d;
	};
	const taskOf = new Map<TaskId, TaskId>();
	const added = new Map<TaskId, Task>();
	// the tasks here by their content, each matched once
	const hereByKey = new Map<string, Task[]>();
	for (const t of here.tasks) {
		const k = taskKey(t);
		hereByKey.set(k, [...(hereByKey.get(k) ?? []), t]);
	}
	// parents first, so that their subtasks know their new id
	for (const t of [...b.tasks].sort((a, c) => depth(a) - depth(c))) {
		const m: Task = {
			...t,
			space: spaceOf.get(t.space)!,
			projectId: t.projectId ? (projectOf.get(t.projectId) ?? null) : null,
			noteId: t.noteId ? (noteOf.get(t.noteId) ?? null) : null,
			parentId: t.parentId ? (taskOf.get(t.parentId) ?? null) : null
		};
		const found = hereByKey.get(taskKey(m))?.shift();
		if (found) {
			taskOf.set(t.id, found.id);
		} else {
			const made = { ...m, id: ids.task() };
			added.set(t.id, made);
			taskOf.set(t.id, made.id);
		}
	}
	// two levels: a subtask of a subtask goes under the top one
	const all = new Map([...here.tasks, ...added.values()].map((t) => [t.id as string, t]));
	for (const [k, t] of added) {
		let parent = t.parentId ? all.get(t.parentId) : undefined;
		while (parent?.parentId) parent = all.get(parent.parentId);
		if (parent && parent.id !== t.parentId) added.set(k, { ...t, parentId: parent.id });
	}
	const tasks = b.tasks.flatMap((t) => (added.has(t.id) ? [added.get(t.id)!] : []));
	// who the tasks are for are people of their spaces
	for (const t of tasks) {
		if (t.who === '' || t.who === ME) continue;
		const i = spaces.findIndex((s) => s.id === t.space);
		if (i >= 0 && !spaces[i].people.some((p) => personKey(p.name) === personKey(t.who)))
			spaces[i] = { ...spaces[i], people: [...spaces[i].people, { name: t.who, role: '' }] };
	}
	return {
		dropSpace: empty && !spaces.includes(s0) ? s0.id : null,
		spaces,
		projects: newProjects,
		places,
		notes: newNotes,
		tasks,
		settings: here.hasUser ? null : b.settings
	};
}
