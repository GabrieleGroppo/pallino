import type { TaskId } from '$lib/data/ids';
import type { Task, TaskStatus } from '$lib/data/tasks/Task';
import { atTime, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { timeOf } from './reminders';

/* Ports of logic/tasks/Status.kt and logic/tasks/TaskTree.kt. */

/** When a task starts: its day at its time. null without a day or without a time (those start only by hand). */
export function startsAt(t: Task): LocalDateTime | null {
	if (t.day == null) return null;
	const time = timeOf(t.time);
	return time == null ? null : atTime(t.day, time);
}

/** Done; in progress when started by hand or its day and time have come; otherwise to do. */
export function statusAt(t: Task, now: LocalDateTime): TaskStatus {
	if (t.done) return 'Done';
	const s = startsAt(t);
	return t.started || (s != null && s <= now) ? 'InProgress' : 'Todo';
}

/** Open with its day before [today]: overdue. A task without a date never is. */
export function isOverdue(t: Task, today: LocalDate): boolean {
	return !t.done && t.day != null && t.day < today;
}

/** Direct subtasks of [id], in list order. */
export function childrenOf(tasks: Task[], id: TaskId): Task[] {
	return tasks.filter((t) => t.parentId === id);
}

/** Group once for completion and its Undo snapshot, even for thousands of siblings. */
export function indexChildren(tasks: Task[]): Map<TaskId, Task[]> {
	const index = new Map<TaskId, Task[]>();
	for (const t of tasks) {
		if (t.parentId == null) continue;
		const children = index.get(t.parentId);
		if (children) children.push(t);
		else index.set(t.parentId, [t]);
	}
	return index;
}

/** Every task below [id] in breadth-first order, safe against loops in old data. */
export function descendantsOf(tasks: Task[], id: TaskId, index = indexChildren(tasks)): Task[] {
	const out: Task[] = [];
	const seen = new Set<TaskId>([id]);
	function append(parent: TaskId) {
		for (const child of index.get(parent) ?? []) {
			if (seen.has(child.id)) continue;
			seen.add(child.id);
			out.push(child);
		}
	}
	append(id);
	for (const t of out) append(t.id);
	return out;
}

/** [done, total] of the subtasks of every task that has some, in one pass. */
export function progressById(tasks: Task[]): Map<TaskId, [number, number]> {
	const out = new Map<TaskId, [number, number]>();
	for (const t of tasks) {
		if (t.parentId == null) continue;
		const p = out.get(t.parentId) ?? [0, 0];
		out.set(t.parentId, [p[0] + (t.done ? 1 : 0), p[1] + 1]);
	}
	return out;
}

/** Whether [id] can take subtasks: only top-level tasks can. */
export function canHaveSubtasks(tasks: Task[], id: TaskId): boolean {
	return tasks.find((t) => t.id === id)?.parentId == null;
}

/** Tasks that [childId] could be put under: top-level, open, in its space, not itself. Empty if it has subtasks. */
export function parentCandidates(tasks: Task[], childId: TaskId): Task[] {
	const child = tasks.find((t) => t.id === childId);
	if (!child || childrenOf(tasks, childId).length > 0) return [];
	return tasks.filter((t) => t.id !== childId && t.parentId == null && t.space === child.space && !t.done);
}

/**
 * Planned for [day] (null: no date), as a right click plans it: a habit's rule takes the new day as its own, and a task
 * put off to a later day is no longer in progress. Its time stays, as in the editor.
 */
export function plannedOn(t: Task, day: LocalDate | null, today: LocalDate): Task {
	return {
		...t,
		day,
		recurrence: t.recurrence ? { ...t.recurrence, anchorDay: null } : null,
		started: day != null && day > today ? false : t.started
	};
}

/** Moved to tomorrow: the day after its own, or after today when it was overdue or had no date. */
export function movedToTomorrow(t: Task, today: LocalDate): Task {
	return {
		...t,
		day: Math.max(t.day ?? today, today) + 1,
		recurrence: t.recurrence ? { ...t.recurrence, anchorDay: null } : null,
		started: false
	};
}
