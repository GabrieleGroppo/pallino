import { projectIconName } from '$lib/ui/projects/projectIcons';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { dayLabel } from '$lib/logic/dates';
import { dateLabel, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { statusAt } from '$lib/logic/tasks/tasks';

/** A line of the task list: a day's header, or a task (a subtask one step in). */
export type TaskListRow =
	| { kind: 'header'; key: string; label: string; sub: string; first: boolean }
	| {
			kind: 'task';
			key: string;
			task: Task;
			level: number;
			space: Space;
			/** In "all spaces": the space's name next to it. */
			showSpace: boolean;
			projectName: string | null;
			/** The icon of its project's (Icon.svelte's name), with [projectName]. */
			projectIcon: string;
			/** Its subtasks' [done, total], when it has some. */
			progress: [number, number] | null;
			expanded: boolean;
			/** A subtask shown on its own: its parent's title. */
			parentTitle: string | null;
			/** A subtask on another day than its parent's group. */
			showDay: boolean;
			inProgress: boolean;
	  };

export interface RowInputs {
	visible: Task[];
	all: Task[];
	spaces: Map<SpaceId, Space>;
	projectNames: Map<ProjectId, string>;
	/** The projects' icons' keys, by id: those without one aren't there. */
	projectIcons?: Map<ProjectId, string>;
	/** The space shown, or null for all of them. */
	space: SpaceId | null;
	/** A project picked: its name isn't repeated on each task. */
	projectPicked: boolean;
	expanded: Set<TaskId>;
	today: LocalDate;
	now: LocalDateTime;
}

interface TaskIndex {
	byId: Map<TaskId, Task>;
	progress: Map<TaskId, [number, number]>;
}

/** What doesn't change with the filters, read once per list of tasks (a new list comes after every change). */
const indexes = new WeakMap<Task[], TaskIndex>();

function indexOf(all: Task[]): TaskIndex {
	let index = indexes.get(all);
	if (index) return index;
	const byId = new Map<TaskId, Task>();
	const progress = new Map<TaskId, [number, number]>();
	for (const t of all) {
		byId.set(t.id, t);
		if (t.parentId == null) continue;
		const p = progress.get(t.parentId);
		if (p) {
			p[0] += t.done ? 1 : 0;
			p[1]++;
		} else progress.set(t.parentId, [t.done ? 1 : 0, 1]);
	}
	index = { byId, progress };
	indexes.set(all, index);
	return index;
}

/**
 * The list as the phone shows it (ui/tasks/TasksScreen.kt): tasks with no date first, as the Inbox (the nearest
 * deadline at the top), then by day; subtasks indented under their parent, when it is open; a subtask whose parent
 * is filtered out at the top level.
 */
export function taskRows(input: RowInputs): TaskListRow[] {
	const { visible, all, spaces, projectNames, projectIcons, space, projectPicked, expanded, today, now } = input;
	const { byId, progress } = indexOf(all);
	const visibleIds = new Set(visible.map((t) => t.id));
	const children = new Map<TaskId, Task[]>();
	for (const t of visible) {
		if (t.parentId != null && visibleIds.has(t.parentId)) {
			const list = children.get(t.parentId) ?? [];
			list.push(t);
			children.set(t.parentId, list);
		}
	}
	const roots = visible.filter((t) => t.parentId == null || !visibleIds.has(t.parentId));
	const groups = new Map<LocalDate | null, Task[]>();
	for (const t of roots) {
		const list = groups.get(t.day) ?? [];
		list.push(t);
		groups.set(t.day, list);
	}
	const days = [...groups.keys()].sort((a, b) => (a == null ? -1 : b == null ? 1 : a - b));
	const out: TaskListRow[] = [];
	for (const day of days) {
		let list = groups.get(day)!;
		if (day == null) list = [...list].sort((a, b) => (a.deadline == null ? 1 : 0) - (b.deadline == null ? 1 : 0) || (a.deadline ?? 0) - (b.deadline ?? 0));
		out.push({
			kind: 'header',
			key: `h${day ?? 'inbox'}`,
			label: day == null ? 'Inbox' : dayLabel(day, today),
			sub: day == null ? 'no date' : day - today <= 1 ? dateLabel(day) : '',
			first: out.length === 0
		});
		const add = (t: Task, level: number, seen: Set<TaskId>) => {
			if (seen.has(t.id)) return;
			seen.add(t.id);
			const sp = spaces.get(t.space);
			if (!sp) return;
			const parent = level > 0 ? byId.get(t.parentId!) : undefined;
			const isOpen = expanded.has(t.id);
			out.push({
				kind: 'task',
				key: t.id,
				task: t,
				level,
				space: sp,
				showSpace: space == null && parent?.space !== t.space,
				projectName: !projectPicked && t.projectId && (parent == null || parent.projectId !== t.projectId) ? (projectNames.get(t.projectId) ?? null) : null,
				projectIcon: projectIconName(t.projectId ? projectIcons?.get(t.projectId) : null),
				progress: progress.get(t.id) ?? null,
				expanded: isOpen,
				parentTitle: level === 0 && t.parentId ? (byId.get(t.parentId)?.title ?? null) : null,
				showDay: level > 0 && t.day !== day && t.day != null,
				inProgress: statusAt(t, now) === 'InProgress'
			});
			if (isOpen) for (const c of children.get(t.id) ?? []) add(c, level + 1, seen);
		};
		const seen = new Set<TaskId>();
		for (const t of list) add(t, 0, seen);
	}
	return out;
}
