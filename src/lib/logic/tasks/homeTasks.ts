import type { Task } from '$lib/data/tasks/Task';
import type { LocalDate } from '$lib/logic/time';
import { dayFilterMatches } from './TaskFilters';
import { timeOf } from './reminders';

/** The tasks of Home (ui/home/HomeViewModel.kt): each open one once, in the first of these it is in. */
export interface HomeTasks {
	today: Task[];
	overdue: Task[];
	/** The six days after today. */
	next: Task[];
}

/** The first of a task's day and its deadline; null without either. */
export function firstDay(t: Task): LocalDate | null {
	return t.day == null ? t.deadline : t.deadline == null ? t.day : Math.min(t.day, t.deadline);
}

/** Those with a time first, by it; then by priority. */
function inTheDay(a: Task, b: Task): number {
	return (timeOf(a.time) ?? Infinity) === (timeOf(b.time) ?? Infinity) ? a.prio - b.prio : (timeOf(a.time) ?? Infinity) - (timeOf(b.time) ?? Infinity);
}

export function homeTasks(tasks: Task[], today: LocalDate): HomeTasks {
	const out: HomeTasks = { today: [], overdue: [], next: [] };
	for (const t of tasks) {
		if (t.done) continue;
		// with today's when it is due today, though its day has gone
		if (dayFilterMatches('Today', t, today)) out.today.push(t);
		else if (dayFilterMatches('Overdue', t, today)) out.overdue.push(t);
		else if (dayFilterMatches('Week', t, today)) out.next.push(t);
	}
	const day = (t: Task) => firstDay(t) ?? 0;
	out.today.sort(inTheDay);
	out.overdue.sort((a, b) => day(a) - day(b) || a.prio - b.prio);
	out.next.sort((a, b) => day(a) - day(b) || inTheDay(a, b));
	return out;
}
