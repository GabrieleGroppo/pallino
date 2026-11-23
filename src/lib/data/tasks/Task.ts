import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { LocalDate, LocalDateTime } from '$lib/logic/time';

/** When to be reminded of a task: at a set moment, or some minutes before the task's own time. */
export type Reminder =
	/** At a moment ("tomorrow 9:00"), whatever the task's date. */
	| { kind: 'at'; time: LocalDateTime }
	/** [minutes] before the task (its day at its time, in the morning without one): it moves with the task. */
	| { kind: 'before'; minutes: number };

/** Calendar periods, or Monday to Friday. */
export type RepeatUnit = 'Day' | 'Week' | 'Month' | 'Year' | 'Weekday';

/** [fromCompletion] is Todoist's `every!`; otherwise the next date follows the scheduled date. */
export interface Recurrence {
	unit: RepeatUnit;
	/** 1 to 999; always 1 for Weekday. */
	interval: number;
	fromCompletion: boolean;
	/** Keeps the 31st (and February 29) after a shorter month. Filled in when the rule is saved. */
	anchorDay: number | null;
}

/** Bounded habit statistics: completing a habit never accumulates extra task rows. */
export interface HabitProgress {
	total: number;
	streak: number;
	best: number;
	lastCompleted: LocalDate | null;
	lastScheduled: LocalDate | null;
}

export const NO_HABIT: HabitProgress = { total: 0, streak: 0, best: 0, lastCompleted: null, lastScheduled: null };

export interface Task {
	id: TaskId;
	space: SpaceId;
	title: string;
	desc: string;
	/** The day it is planned for, or null when the task has no date (it sits in the Inbox). */
	day: LocalDate | null;
	/** "5:00 PM", or empty. */
	time: string;
	/** The day it must be done by, or null when there is no deadline. */
	deadline: LocalDate | null;
	/** The deadline's time, written like [time]; empty for any time that day. */
	deadlineTime: string;
	/** 1 (urgent) to 4 (none). */
	prio: number;
	/** How long it takes, from a minute to a day; null when nobody said. */
	durationMinutes: number | null;
	tags: string[];
	/** [ME] for you, a person's name, or empty for nobody. */
	who: string;
	location: string;
	done: boolean;
	/** Started by hand: in progress before its time, or without one. */
	started: boolean;
	/** The note this task belongs to. The link goes one way: the note's text knows nothing about it. */
	noteId: NoteId | null;
	/** The task this is a subtask of. Two levels only: a subtask has no subtasks. */
	parentId: TaskId | null;
	projectId: ProjectId | null;
	reminders: Reminder[];
	recurrence: Recurrence | null;
	habit: HabitProgress;
	/** The words of its note it was extracted from; empty when it wasn't extracted. */
	source: string;
}

/** How many open tasks a space has in a project (or none). */
export interface TaskCount {
	space: SpaceId;
	project: ProjectId | null;
	count: number;
}

/** What is needed to make a task: the store gives it its id. */
export type NewTask = Omit<Task, 'id'>;

/** Where a task is: to do, in progress, done (not saved as such). */
export type TaskStatus = 'Todo' | 'InProgress' | 'Done';

/** A task and its subtasks; subtasks can't have their own. */
export const MAX_TASK_LEVELS = 2;

/** The longest a task can take, in minutes: a day. */
export const MAX_DURATION_MINUTES = 24 * 60;

/** Tags of a task, note or list: three at most. */
export const MAX_TAGS = 3;

/** [Task.who] for a task assigned to you. */
export const ME = 'me';

/** [tags] without repeats (whatever the case), the first [MAX_TAGS] of them. */
export function capTags(tags: string[]): string[] {
	const seen = new Set<string>();
	const out: string[] = [];
	for (const t of tags) {
		const k = t.toLowerCase();
		if (seen.has(k)) continue;
		seen.add(k);
		out.push(t);
		if (out.length === MAX_TAGS) break;
	}
	return out;
}

export function emptyTask(space: SpaceId): NewTask {
	return {
		space,
		title: '',
		desc: '',
		day: null,
		time: '',
		deadline: null,
		deadlineTime: '',
		prio: 4,
		durationMinutes: null,
		tags: [],
		who: '',
		location: '',
		done: false,
		started: false,
		noteId: null,
		parentId: null,
		projectId: null,
		reminders: [],
		recurrence: null,
		habit: NO_HABIT,
		source: ''
	};
}
