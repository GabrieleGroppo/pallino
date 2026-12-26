import type { Task } from '$lib/data/tasks/Task';
import { timeOf } from '$lib/logic/tasks/reminders';
import type { LocalDate } from '$lib/logic/time';

/** The first of a task's day and its deadline: nothing due is left out for having no day. */
export function firstDay(t: Pick<Task, 'day' | 'deadline'>): LocalDate | null {
	if (t.day == null || t.deadline == null) return t.day ?? t.deadline;
	return Math.min(t.day, t.deadline);
}

/** A day after any, and an hour after any: where the tasks without one go. */
const NO_DAY = 999_999;
const NO_HOUR = 1441;

/** [tasks] by day, then the ones with an hour first, by hour, then the most urgent; else as they were. */
export function inTime(tasks: Task[]): Task[] {
	return tasks
		.map((t) => ({ t, at: ((firstDay(t) ?? NO_DAY) * (NO_HOUR + 1) + (timeOf(t.time || (t.day == null ? t.deadlineTime : '')) ?? NO_HOUR)) * 5 + t.prio }))
		.sort((a, b) => a.at - b.at)
		.map((x) => x.t);
}
