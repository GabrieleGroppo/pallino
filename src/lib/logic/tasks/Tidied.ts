import type { ProjectId, SpaceId } from '$lib/data/ids';
import { sameProjectName } from '$lib/data/projects/Project';
import { DEFAULT_DAY_PARTS, type DayParts } from '$lib/data/settings/AppSettings';
import { sameSpaceName } from '$lib/data/spaces/Space';
import type { NewTask } from '$lib/data/tasks/Task';
import { dayOfMoment, weekdayName, type LocalDate, type LocalDateTime, type LocalTime } from '$lib/logic/time';
import { parseTask } from '$lib/logic/add/activeCore.svelte';
import type { ParsedTask } from '$lib/logic/add/TaskCore';
import { dateWordFor, formatTime, prioMarks, projectKey, type TaskMark } from './TaskLanguage';
import { timeOf } from './reminders';
import type { TaskReading } from './TaskTidyProtocol';

/*
 * What Tidy made of a task (logic/tasks/Tidied.kt and TidiedText.kt on the Android branch that brings it): the rules'
 * reading and the AI's, where they disagree, what the task becomes, and the AI's reading written back in Add's words.
 */

/** What the rules of Add and the AI can read differently in a task, and where they put it. */
export type TaskField = 'Day' | 'Time' | 'Deadline' | 'DeadlineTime' | 'Priority' | 'Location' | 'Space' | 'Project';

/**
 * A task as written on Add ([written]), read by the rules ([rules]) and by the AI ([ai]). Where the two agree, the AI
 * only gives the task its title as an action. Where they don't, one of them wins as a whole: the AI ([applyTo] with
 * aiWins), or the rules, which leave the task as written. Never half of each, so a title without the words of a date
 * can't end up on a task without that date.
 */
export class Tidied {
	readonly disagreements: TaskField[];

	constructor(
		readonly written: string,
		readonly rules: TaskReading,
		readonly ai: TaskReading,
		/** The space [ai] puts the task in, by name; null where it has none to put it in. */
		readonly aiSpace: SpaceId | null = null,
		/** The project [ai] puts the task in, in [aiSpace]; null for none, or a new one. */
		readonly aiProject: ProjectId | null = null
	) {
		const d: TaskField[] = [];
		if (rules.day !== ai.day) d.push('Day');
		if (rules.time !== ai.time) d.push('Time');
		if (rules.deadline !== ai.deadline) d.push('Deadline');
		if (rules.deadlineTime !== ai.deadlineTime) d.push('DeadlineTime');
		if (rules.priority !== ai.priority) d.push('Priority');
		if (place(rules.location) !== place(ai.location)) d.push('Location');
		const sameSpace = same(rules.space, ai.space, sameSpaceName);
		if (!sameSpace && aiSpace != null) d.push('Space');
		// a project is of its space: another space is another project, even of the same name
		if (!same(rules.project, ai.project, sameProjectName) || (d.includes('Space') && (rules.project != null || ai.project != null))) d.push('Project');
		this.disagreements = d;
	}

	/** The AI words the task otherwise than the rules left it. */
	get retitled(): boolean {
		return this.ai.title !== this.rules.title;
	}

	/** Whether [applyTo] puts the task in the AI's space or project: then the "&project" written isn't where it goes. */
	movesProject(aiWins: boolean): boolean {
		return aiWins && (this.disagreements.includes('Space') || this.disagreements.includes('Project'));
	}

	/** Whether [applyTo] changes a task the rules read. */
	changes(aiWins: boolean): boolean {
		return this.disagreements.length === 0 ? this.retitled : aiWins;
	}

	/**
	 * [task] (what the rules read, saved or about to be) tidied: its title the AI's, and where they disagree the AI's
	 * reading when [aiWins]; then it keeps [written] as its source, shown on its page. Otherwise [task] as it is.
	 */
	applyTo<T extends NewTask>(task: T, aiWins: boolean): T {
		if (!this.changes(aiWins)) return task;
		const ai = this.ai;
		const t: T = { ...task, title: ai.title, source: this.written };
		if (this.disagreements.length === 0) return t;
		for (const field of this.disagreements) {
			switch (field) {
				case 'Day':
					t.day = ai.day;
					break;
				case 'Time':
					t.time = ai.time == null ? '' : taskTime(ai.time);
					break;
				case 'Deadline':
					t.deadline = ai.deadline;
					break;
				case 'DeadlineTime':
					t.deadlineTime = ai.deadlineTime == null ? '' : taskTime(ai.deadlineTime);
					break;
				case 'Priority':
					t.prio = ai.priority ?? NO_PRIORITY;
					break;
				case 'Location':
					t.location = ai.location ?? '';
					break;
				case 'Space':
					// its project goes with it: the AI's in that space, or none
					t.space = this.aiSpace ?? t.space;
					t.projectId = this.aiProject;
					break;
				case 'Project':
					t.projectId = this.aiProject;
					break;
			}
		}
		// a deadline's time goes with its deadline
		if (t.deadline == null) t.deadlineTime = '';
		return t;
	}

	/**
	 * The AI's reading written back in Add's words, to go in its field: the AI's title, the marks the rules read where
	 * the AI agrees, as they were written ("domani alle 7"), and Add's own for what it reads otherwise, as the bar's
	 * shortcuts write them ("tomorrow", "at 19:00", "by mon 17:00", "!!", "at Banca"). Tags, people, durations,
	 * reminders and repeats stay as written. Moved to another space or project, the "&project" written goes.
	 *
	 * Of the ways of putting the words, the first the rules read as the AI read the task is the one given (a time after a
	 * deadline would be the deadline's, so it goes before); if none is, the first all the same: the chips show what it is.
	 */
	textOnAdd(places: string[], now: LocalDateTime, dayParts: DayParts = DEFAULT_DAY_PARTS): string {
		const written = this.written;
		const ai = this.ai;
		const before = parseTask(written, places, now, dayParts);
		const today = dayOfMoment(now);
		const d = this.disagreements;
		const moved = this.movesProject(true);
		const dateChanged = d.includes('Day') || d.includes('Time');
		const deadlineChanged = d.includes('Deadline') || d.includes('DeadlineTime');

		// the marks written that stay, in their order; [redate]: the day and the time are both written again if either
		// changed, as "sera" can't stay without its "domani"
		const kept = (redate: boolean): string => {
			const goes = (mark: TaskMark): boolean => {
				switch (mark) {
					case 'Day':
						return redate ? dateChanged : d.includes('Day');
					case 'Time':
						return redate ? dateChanged : d.includes('Time');
					case 'Deadline':
						return deadlineChanged;
					case 'Priority':
						return d.includes('Priority');
					case 'Place':
						return d.includes('Location');
					case 'Project':
						return moved;
					default:
						return false;
				}
			};
			const keep: boolean[] = Array(written.length).fill(false);
			for (const m of before.marks) if (!goes(m.mark)) for (let i = m.start; i < m.end; i++) keep[i] = true;
			for (const m of before.marks) if (goes(m.mark)) for (let i = m.start; i < m.end; i++) keep[i] = false;
			return Array.from(written, (c, i) => (keep[i] ? c : ' '))
				.join('')
				.replace(/\s+/gu, ' ')
				.trim();
		};

		const fresh = (redate: boolean): string[] => {
			const out: string[] = [];
			if ((d.includes('Day') || (redate && dateChanged)) && ai.day != null) out.push(dayWord(ai.day, today));
			if ((d.includes('Time') || (redate && dateChanged)) && ai.time != null) out.push(`at ${timeWord(ai.time)}`);
			if (d.includes('Priority') && ai.priority != null && ai.priority >= 1 && ai.priority <= 3) out.push(prioMarks(ai.priority));
			if (d.includes('Location') && ai.location != null) out.push(`at ${ai.location}`);
			return out;
		};
		// a deadline last: a time after it would be its own
		const deadline =
			deadlineChanged && ai.deadline != null ? ['by', dayWord(ai.deadline, today), ...(ai.deadlineTime != null ? [timeWord(ai.deadlineTime)] : [])].join(' ') : null;

		const ways = [
			...new Set(
				[false, true].flatMap((redate) => {
					const k = kept(redate);
					const f = fresh(redate);
					return [[ai.title, k, ...f], [ai.title, ...f, k]].map((parts) =>
						[...parts, ...(deadline ? [deadline] : [])].filter((p) => p.trim() !== '').join(' ')
					);
				})
			)
		];
		return ways.find((w) => this.readsAsAi(w, before, places, now, dayParts, moved)) ?? ways[0];
	}

	/** Whether [text], read by the rules, is the task as the AI read it: what it reads, and what the rules alone do. */
	private readsAsAi(text: string, before: ParsedTask, places: string[], now: LocalDateTime, dayParts: DayParts, moved: boolean): boolean {
		const ai = this.ai;
		const parse = parseTask(text, places, now, dayParts);
		const task = parse.toTask('' as SpaceId);
		const was = before.toTask('' as SpaceId);
		const read = readingOf(task);
		const deadlineTime = ai.deadline != null ? ai.deadlineTime : null;
		const project = moved ? null : before.projectToken;
		const key = (p: string | null) => (p == null ? null : projectKey(p));
		const json = (v: unknown) => JSON.stringify(v);
		return (
			read.title === ai.title &&
			read.day === ai.day &&
			read.time === ai.time &&
			read.deadline === ai.deadline &&
			read.deadlineTime === deadlineTime &&
			read.priority === ai.priority &&
			place(read.location) === place(ai.location) &&
			key(parse.projectToken) === key(project) &&
			json(task.tags) === json(was.tags) &&
			task.who === was.who &&
			task.durationMinutes === was.durationMinutes &&
			json(task.reminders) === json(was.reminders) &&
			json(task.recurrence) === json(was.recurrence)
		);
	}
}

/** What the rules read in [task]: the reading the AI is given to check. */
export function readingOf(task: Pick<NewTask, 'title' | 'day' | 'time' | 'deadline' | 'deadlineTime' | 'prio' | 'location'>): TaskReading {
	return {
		title: task.title,
		day: task.day,
		time: timeOf(task.time),
		deadline: task.deadline,
		deadlineTime: timeOf(task.deadlineTime),
		priority: task.prio >= 1 && task.prio <= 3 ? task.prio : null,
		location: task.location.trim() === '' ? null : task.location,
		space: null,
		project: null
	};
}

const NO_PRIORITY = 4;

function place(name: string | null): string | null {
	const p = name?.trim().toLowerCase();
	return p ? p : null;
}

function same(a: string | null, b: string | null, sameName: (a: string, b: string) => boolean): boolean {
	return a == null || b == null ? a === b : sameName(a, b);
}

/** "17:30", a time as it is written for a task ("at 17:30", "by fri 17:30"). */
function timeWord(t: LocalTime): string {
	return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`;
}

/** "5:30 PM", as a task keeps its time. */
function taskTime(t: LocalTime): string {
	return formatTime(timeWord(t));
}

/** "today", "tomorrow", within the week its day ("mon"), as the bar's Date menu offers them; further on, "14/1". */
function dayWord(day: LocalDate, today: LocalDate): string {
	const n = day - today;
	return n >= 2 && n <= 6 ? weekdayName(day).toLowerCase() : dateWordFor(day, today);
}
