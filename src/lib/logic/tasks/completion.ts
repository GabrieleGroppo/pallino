import type { TaskId } from '$lib/data/ids';
import type { Task } from '$lib/data/tasks/Task';
import type { LocalDate } from '$lib/logic/time';
import { withTaskCore } from '../add/activeCore.svelte';
import { childrenOf, descendantsOf, indexChildren } from './tasks';

/**
 * Completing one occurrence: a plain task is done; a habit stays open with the same id at its next date, its
 * statistics counted, its one-off reminders dropped, and its plain subtasks open again, moved with it. Returns the
 * tasks that change (none for one done already).
 */
export function completeOccurrence(tasks: Task[], id: TaskId, today: LocalDate, tree = false): Task[] {
	const root = tasks.find(t => t.id === id);
	if (!root) return [];
	if (!tree && !root.recurrence) return root.done ? [] : [{ ...root, done: true, started: false }];

	// Visit children first. A repeating parent reopens its ordinary children for the next cycle.
	const byParent = tree ? indexChildren(tasks) : null;
	const targets = byParent ? descendantsOf(tasks, id, byParent).reverse() : [];
	targets.push(root);

	return withTaskCore(({ recurrence }) => {
		const changed = new Map<TaskId, Task>();
		for (const t of targets) {
			if (t.done) continue;
			if (!t.recurrence) {
				changed.set(t.id, { ...t, done: true, started: false });
				continue;
			}
			const plan = recurrence.complete(t.recurrence, t.day ?? today, today, t.habit);
			changed.set(t.id, {
				...reopen(t, plan.day),
				recurrence: { ...t.recurrence, anchorDay: plan.anchorDay },
				habit: plan.habit
			});
			const children = byParent ? byParent.get(t.id) ?? [] : childrenOf(tasks, t.id);
			for (const child of children) {
				plan.resetChild(child.day, child.recurrence != null, date => changed.set(child.id, reopen(child, date)));
			}
		}
		return [...changed.values()];
	});
}

function reopen(t: Task, day: LocalDate | null): Task {
	return { ...t, day, done: false, started: false, reminders: t.reminders.filter(r => r.kind === 'before') };
}
