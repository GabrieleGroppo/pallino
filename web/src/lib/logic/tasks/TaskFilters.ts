import { ME, type Task, type TaskStatus } from '$lib/data/tasks/Task';
import { atTime, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { prioLabel } from './TaskLanguage';
import { statusAt } from './tasks';

/* Port of logic/TaskFilters.kt. */

/** [TaskFilters.prio] for the tasks without a priority: a task's own "none". */
export const NO_PRIORITY = 4;

/** When a task is, for the filters of Tasks, seen from a given day. */
export type DayFilter = 'Any' | 'Overdue' | 'Today' | 'Week' | 'Deadline' | 'NoDate';

export const DAY_FILTER_LABELS: Record<DayFilter, string> = {
	Any: 'Any',
	Overdue: 'Overdue',
	Today: 'Today',
	Week: 'Next 7 days',
	Deadline: 'With a deadline',
	NoDate: 'No date'
};

function dayFilterMatches(f: DayFilter, t: Task, today: LocalDate): boolean {
	switch (f) {
		case 'Any':
			return true;
		case 'Overdue':
			return !t.done && ((t.day != null && t.day < today) || (t.deadline != null && t.deadline < today));
		case 'Today':
			return t.day === today || t.deadline === today;
		case 'Week': {
			const within = (d: LocalDate | null) => d != null && d - today >= 0 && d - today <= 6;
			return within(t.day) || within(t.deadline);
		}
		case 'Deadline':
			return t.deadline != null;
		case 'NoDate':
			return t.day == null;
	}
}

/** The filters of Tasks, beyond the space and the project shown: each one is "any" until it is chosen. */
export interface TaskFilters {
	/** 1 (urgent) to 3, [NO_PRIORITY], or 0 for any. */
	prio: number;
	/** Who the task is for: [ME], a person, "" for nobody, or null for anyone. */
	who: string | null;
	day: DayFilter;
	/** To do or in progress, or null for any. */
	status: Exclude<TaskStatus, 'Done'> | null;
}

export const NO_TASK_FILTERS: TaskFilters = { prio: 0, who: null, day: 'Any', status: null };

export function taskMatches(f: TaskFilters, t: Task, today: LocalDate, now: LocalDateTime = atTime(today, 0)): boolean {
	return (
		(f.prio === 0 || t.prio === f.prio) &&
		(f.who == null || t.who === f.who) &&
		dayFilterMatches(f.day, t, today) &&
		(f.status == null || statusAt(t, now) === f.status)
	);
}

/** Whether a filter is on. */
export const anyTaskFilter = (f: TaskFilters): boolean => !sameTaskFilters(f, NO_TASK_FILTERS);

export const sameTaskFilters = (a: TaskFilters, b: TaskFilters): boolean => a.prio === b.prio && a.who === b.who && a.day === b.day && a.status === b.status;

export const STATUS_FILTERS = [
	{ value: 'Todo', label: 'To do' },
	{ value: 'InProgress', label: 'In progress' }
] as const;

/** A priority as the filters and the board name it. */
export const prioName = (priority: number) => (priority >= NO_PRIORITY ? 'No priority' : prioLabel(priority));

export const whoName = (who: string) => (who === ME ? 'Me' : who || 'Nobody');

/** What the filters could be called, from what they let through: "Overdue · !!! Urgent". */
export function suggestedName(f: TaskFilters): string {
	return [
		f.day === 'Any' ? '' : DAY_FILTER_LABELS[f.day],
		f.prio === 0 ? '' : prioName(f.prio),
		STATUS_FILTERS.find((s) => s.value === f.status)?.label ?? '',
		f.who == null ? '' : whoName(f.who)
	]
		.filter(Boolean)
		.join(' · ');
}
