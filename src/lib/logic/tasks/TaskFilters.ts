import { ME, type Task, type TaskStatus } from '$lib/data/tasks/Task';
import { atTime, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { statusAt } from './tasks';

/* Port of logic/TaskFilters.kt. */

/** [TaskFilters.project] for the tasks without a project. */
export const NO_PROJECT = '';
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

export function dayFilterMatches(f: DayFilter, t: Task, today: LocalDate): boolean {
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

/**
 * The filters of Tasks, beyond the space it is showing: each one is "any" by default, but completed tasks are hidden
 * until they are asked for. A subtask is shown or not on its own, like any task.
 */
export interface TaskFilters {
	/** A project's id, [NO_PROJECT] for the tasks without one, or null for any. */
	project: string | null;
	/** 1 (urgent) to 3, [NO_PRIORITY], or 0 for any. */
	prio: number;
	/** Who the task is for: [ME], a person, "" for nobody, or null for anyone. */
	who: string | null;
	day: DayFilter;
	/** To do or in progress, or null for any; completed tasks are [hideDone]'s. */
	status: Exclude<TaskStatus, 'Done'> | null;
	hideDone: boolean;
}

export const NO_TASK_FILTERS: TaskFilters = { project: null, prio: 0, who: null, day: 'Any', status: null, hideDone: true };

export function taskMatches(f: TaskFilters, t: Task, today: LocalDate, now: LocalDateTime = atTime(today, 0)): boolean {
	return (
		(f.project == null || (t.projectId ?? NO_PROJECT) === f.project) &&
		(f.prio === 0 || t.prio === f.prio) &&
		(f.who == null || t.who === f.who) &&
		dayFilterMatches(f.day, t, today) &&
		(f.status == null || statusAt(t, now) === f.status) &&
		(!f.hideDone || !t.done)
	);
}

/** Whether a filter is changed from how they start. */
export function anyTaskFilter(f: TaskFilters): boolean {
	return (
		f.project !== NO_TASK_FILTERS.project ||
		f.prio !== NO_TASK_FILTERS.prio ||
		f.who !== NO_TASK_FILTERS.who ||
		f.day !== NO_TASK_FILTERS.day ||
		f.status !== NO_TASK_FILTERS.status ||
		f.hideDone !== NO_TASK_FILTERS.hideDone
	);
}

/** The filters for another space: a project or a person belong to the space they were picked in. */
export function filtersForOtherSpace(f: TaskFilters, toAll = false): TaskFilters {
	return {
		...f,
		project: f.project === NO_PROJECT && !toAll ? f.project : null,
		who: f.who == null || f.who === ME || f.who === '' ? f.who : null
	};
}

/** The filters as saved in the settings, with Android's keys. */
export function taskFiltersToRows(f: TaskFilters): Record<string, string> {
	return {
		tasksProject: f.project == null ? '\u0000any' : f.project,
		tasksPrio: String(f.prio),
		tasksWho: f.who == null ? '\u0000any' : f.who,
		tasksDay: f.day,
		tasksStatus: f.status ?? '',
		tasksHideDone: String(f.hideDone)
	};
}

export function taskFiltersFromRows(rows: Record<string, string>): TaskFilters {
	const choice = (v: string | undefined) => (v == null || v === '\u0000any' ? null : v);
	const prio = Number(rows.tasksPrio);
	const day = rows.tasksDay as DayFilter;
	const status = rows.tasksStatus;
	return {
		project: choice(rows.tasksProject),
		prio: Number.isInteger(prio) && prio >= 0 && prio <= NO_PRIORITY ? prio : 0,
		who: choice(rows.tasksWho),
		day: day in DAY_FILTER_LABELS ? day : 'Any',
		status: status === 'Todo' || status === 'InProgress' ? status : null,
		hideDone: rows.tasksHideDone !== 'false'
	};
}
