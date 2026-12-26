import type { TaskId } from '$lib/data/ids';
import { ME, type Task } from '$lib/data/tasks/Task';
import { mentionOf } from '$lib/logic/pool/people';
import { firstDay, inTime } from '$lib/logic/pool/order';
import type { Pool, PoolPlace, PoolTag } from '$lib/logic/pool/Pool';
import type { TaskGrouping } from '$lib/logic/pool/sections';
import { plainDayWord } from '$lib/logic/pool/taskLine';
import { prioName } from '$lib/logic/tasks/TaskFilters';
import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
import { plannedOn, statusAt } from '$lib/logic/tasks/tasks';
import { dateLabel, mondayOf, type LocalDate, type LocalDateTime } from '$lib/logic/time';

/** What the columns of the board are: how far on a task is, or what the list can be divided by. */
export type BoardGroup = 'status' | TaskGrouping;

export interface BoardColumn {
	key: string;
	label: string;
	/** Beside its name: a day's date. */
	sub: string;
	/** Its tasks, in the order of their cards. */
	tasks: Task[];
	/** What a task written for it starts from ("tomorrow", "#thesis"); null where it can't be written. */
	write: string | null;
	/** [t] put in it, or null when it can't be: 'complete' for the column of the completed ones. */
	put: (t: Task) => Task | 'complete' | null;
}

export interface BoardInputs {
	group: BoardGroup;
	/** The tasks that pass the filters. */
	pool: Pool;
	place: PoolPlace;
	today: LocalDate;
	now: LocalDateTime;
}

const NO_PROJECT = '#';
const YOU = '@';

/** The column [t] is in, for [group]. */
function columnOf(group: BoardGroup, t: Task, { pool, today, now }: BoardInputs): string {
	switch (group) {
		case 'status':
			return statusAt(t, now);
		case 'priority':
			return `!${t.prio >= 1 && t.prio <= 3 ? t.prio : 4}`;
		case 'project':
			return `#${pool.keyOf(t) ?? ''}`;
		case 'person':
			return `@${t.who === ME ? '' : t.who}`;
		case 'day': {
			const day = firstDay(t);
			const sunday = mondayOf(today) + 6;
			if (day == null) return 'noDate';
			if (day < today) return 'overdue';
			if (day === today) return 'today';
			if (day === today + 1) return 'tomorrow';
			return day <= sunday ? 'thisWeek' : day <= sunday + 7 ? 'nextWeek' : 'later';
		}
	}
}

type Column = Omit<BoardColumn, 'tasks'>;

/** The columns of [group] in their order; those shown only with a task in them are of a key in [present]. */
function columnsOf(input: BoardInputs, present: Map<string, unknown>): Column[] {
	const { group, pool, place, today } = input;
	const column = (key: string, label: string, write: string | null, change: ((t: Task) => Task | null) | null, sub = ''): Column => ({
		key,
		label,
		sub,
		write,
		// where a task goes is worked out again: one whose hour has come is in progress, whatever is done to it
		put: (t) => {
			const moved = columnOf(group, t, input) === key ? null : (change?.(t) ?? null);
			return moved && columnOf(group, moved, input) === key ? moved : null;
		}
	});
	switch (group) {
		case 'status':
			return [
				column('Todo', 'To do', '', (t) => ({ ...t, done: false, started: false })),
				column('InProgress', 'In progress', null, (t) => ({ ...t, done: false, started: true })),
				{ key: 'Done', label: 'Done', sub: '', write: null, put: (t) => (t.done ? null : 'complete') }
			];
		case 'priority':
			return [1, 2, 3, 4].map((p) => column(`!${p}`, prioName(p), prioMarks(p), (t) => ({ ...t, prio: p })));
		case 'day': {
			const nextWeek = mondayOf(today) + 7;
			// a Monday, always
			const from = (day: LocalDate) => `from ${dateLabel(day).replace(/^\S+ /, '')}`;
			const on = (key: string, label: string, day: LocalDate | null, sub = '') =>
				column(key, label, day == null ? '' : plainDayWord(day, today), (t) => (day == null && t.recurrence ? null : plannedOn(t, day, today)), sub);
			const all = [
				column('overdue', 'Overdue', null, null),
				on('today', 'Today', today, dateLabel(today)),
				on('tomorrow', 'Tomorrow', today + 1, dateLabel(today + 1)),
				column('thisWeek', 'This week', null, null),
				on('nextWeek', 'Next week', nextWeek > today + 1 ? nextWeek : nextWeek + 1, from(nextWeek)),
				on('later', 'Later', nextWeek + 7, from(nextWeek + 7)),
				on('noDate', 'No date', null)
			];
			// nothing can be put in the past, or on one of several days: a column only when something is there
			return all.filter((c) => (c.key !== 'overdue' && c.key !== 'thisWeek') || present.has(c.key));
		}
		case 'project': {
			const of = (tag: PoolTag) =>
				column(`#${tag.key}`, `#${tag.slug}`, `#${tag.slug}`, (t) => {
					const project = tag.projects.find((p) => p.space === t.space);
					return project ? { ...t, projectId: project.id } : null;
				});
			return [column(NO_PROJECT, 'No project', '', (t) => ({ ...t, projectId: null })), ...pool.tagsIn(place).map(of)];
		}
		case 'person': {
			const names: string[] = [];
			for (const s of pool.spaces) {
				if (place.space != null && s.id !== place.space) continue;
				for (const p of s.people) if (!names.includes(p.name)) names.push(p.name);
			}
			// somebody no longer among them still has tasks
			const gone = [...present.keys()].map((k) => k.slice(1)).filter((n) => n !== '' && !names.includes(n));
			return [
				column(YOU, 'You', '', (t) => ({ ...t, who: ME })),
				...names.map((n) => column(`@${n}`, n, `@${mentionOf(n, names)}`, (t) => (pool.space(t.space)?.people.some((p) => p.name === n) ? { ...t, who: n } : null))),
				...gone.map((n) => column(`@${n}`, n, null, null))
			];
		}
	}
}

/** The columns of [group] with the tasks of the place in them; what is done is only in the column of what is done. */
export function taskBoard(input: BoardInputs): BoardColumn[] {
	const { group, pool, place } = input;
	const keyed = new Map<string, Task[]>();
	for (const t of pool.tasksIn(place)) {
		if (t.done && group !== 'status') continue;
		const key = columnOf(group, t, input);
		const list = keyed.get(key);
		if (list) list.push(t);
		else keyed.set(key, [t]);
	}
	return columnsOf(input, keyed).map((c) => {
		const tasks = inTime(keyed.get(c.key) ?? []);
		// what was done last, first
		return { ...c, tasks: c.key === 'Done' ? tasks.reverse() : tasks };
	});
}

/** Whether [id] is on the board. */
export const onBoard = (columns: BoardColumn[], id: TaskId): boolean => columns.some((c) => c.tasks.some((t) => t.id === id));
