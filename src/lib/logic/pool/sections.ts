import type { SpaceId } from '$lib/data/ids';
import type { Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import { mondayOf, partsOf, type LocalDate } from '$lib/logic/time';
import { firstDay, inTime } from './order';
import { EVERYWHERE, type Pool, type PoolPlace, type PoolTag } from './Pool';

/* Port of logic/pool/PoolSection.kt, PoolGroup.kt, PoolStats.kt and data/settings/TaskGrouping.kt. */

/** What the list of every task is divided by; the key it is saved under is Android's. */
export type TaskGrouping = 'day' | 'project' | 'priority' | 'person';

export const TASK_GROUPINGS: TaskGrouping[] = ['day', 'project', 'priority', 'person'];

/** The one saved as [key]; never chosen, or one unknown here, the usual one. */
export function readGrouping(key: string | undefined): TaskGrouping {
	return TASK_GROUPINGS.find((g) => g === key) ?? 'day';
}

/** When the tasks of a section are, in the order the list shows them. */
export type PoolTime = 'overdue' | 'today' | 'tomorrow' | 'thisWeek' | 'nextWeek' | 'month' | 'noDate' | 'done';

const TIMES: PoolTime[] = ['overdue', 'today', 'tomorrow', 'thisWeek', 'nextWeek', 'month', 'noDate', 'done'];

/** What the tasks of a section have in common. */
export type PoolGroup =
	/** One stretch of time; [month] (year × 12 + month - 1) for the ones further than next week. What is done is one too. */
	| { by: 'when'; time: PoolTime; month: number | null }
	/** A project; null for the tasks that are in none. */
	| { by: 'project'; tag: PoolTag | null }
	/** 1 is the most urgent; 4 is none. */
	| { by: 'priority'; priority: number }
	/** The tasks of [person]; null for the user's. */
	| { by: 'person'; person: string | null };

export interface PoolSection {
	key: string;
	group: PoolGroup;
	tasks: Task[];
}

export const isDone = (s: PoolSection) => s.group.by === 'when' && s.group.time === 'done';

export const monthOf = (day: LocalDate): number => {
	const { year, month } = partsOf(day);
	return year * 12 + month - 1;
};

function keyOf(g: PoolGroup): string {
	switch (g.by) {
		case 'when':
			return g.time + (g.month ?? '');
		case 'project':
			return `#${g.tag?.key ?? ''}`;
		case 'priority':
			return `!${g.priority}`;
		case 'person':
			return `@${g.person ?? ''}`;
	}
}

const DONE: PoolGroup = { by: 'when', time: 'done', month: null };

/** [tasks] by their group, which those with the same [value] have in common: worked out once for each. */
function grouped<V>(tasks: Task[], value: (t: Task) => V, groupOf: (v: V) => PoolGroup): PoolSection[] {
	const byValue = new Map<V, PoolSection>();
	const out = new Map<string, PoolSection>();
	for (const t of tasks) {
		const v = value(t);
		let s = byValue.get(v);
		if (!s) {
			const group = groupOf(v);
			const key = keyOf(group);
			s = out.get(key) ?? { key, group, tasks: [] };
			out.set(key, s);
			byValue.set(v, s);
		}
		s.tasks.push(t);
	}
	return [...out.values()];
}

const withDone = (sections: PoolSection[], done: Task[]): PoolSection[] =>
	done.length === 0 ? sections : [...sections, { key: keyOf(DONE), group: DONE, tasks: done }];

/**
 * [tasks] by when they are, all in one list: the first of a task's day and its deadline says where it goes, so nothing due
 * is left out for having no day. Weeks end on Sunday.
 */
export function poolSections(tasks: Task[], today: LocalDate): PoolSection[] {
	return whenSections(
		inTime(tasks.filter((t) => !t.done)),
		tasks.filter((t) => t.done),
		today
	);
}

/** [toDo], which is in time already, by when it is; then what is [done]. */
function whenSections(toDo: Task[], done: Task[], today: LocalDate): PoolSection[] {
	const sunday = mondayOf(today) + 6;
	const when = (time: PoolTime, month: number | null = null): PoolGroup => ({ by: 'when', time, month });
	const at = (day: LocalDate | null): PoolGroup => {
		if (day == null) return when('noDate');
		if (day < today) return when('overdue');
		if (day === today) return when('today');
		if (day === today + 1) return when('tomorrow');
		if (day <= sunday) return when('thisWeek');
		if (day <= sunday + 7) return when('nextWeek');
		return when('month', monthOf(day));
	};
	const place = (g: PoolGroup) => (g.by === 'when' ? TIMES.indexOf(g.time) * 1e6 + (g.month ?? 0) : 0);
	return withDone(
		grouped(toDo, firstDay, at).sort((a, b) => place(a.group) - place(b.group)),
		done
	);
}

/** What the tasks of [place] can be divided by: by project where there is one to choose, by person where there are others. */
export function groupingsIn(pool: Pool, place: PoolPlace): TaskGrouping[] {
	return TASK_GROUPINGS.filter((by) => {
		if (by === 'project') return place.tag == null && pool.tagsIn(place).length > 0;
		if (by === 'person') return pool.spaces.some((s) => s.people.length > 0 && (place.space == null || s.id === place.space));
		return true;
	});
}

/**
 * The tasks of [place] divided by [grouping], all of them whatever it is, each section by when its tasks are: the projects
 * with most to do first, the most urgent first, the user's before the others'. What has none of it, and what is done, last.
 */
export function sectionsIn(pool: Pool, place: PoolPlace, grouping: TaskGrouping, today: LocalDate): PoolSection[] {
	const toDo = pool.toDoIn(place);
	const done = pool.doneIn(place);
	if (grouping === 'day') return whenSections(toDo, done, today);
	const order = new Map(pool.tagsIn(place).map((t, i) => [t.key, i]));
	const sections =
		grouping === 'project'
			? grouped(toDo, (t) => pool.keyOf(t), (key) => ({ by: 'project', tag: pool.tag(key) }))
			: grouping === 'person'
				? grouped(toDo, (t) => t.who, (who) => ({ by: 'person', person: who === '' || who === ME ? null : who }))
				: grouped(toDo, (t) => t.prio, (priority) => ({ by: 'priority', priority }));
	/** What has none of it goes last, the user before the others, priorities in their order. */
	const rank = (g: PoolGroup) => (g.by === 'priority' ? g.priority : g.by === 'project' ? Number(g.tag == null) : Number(g.by === 'person' && g.person != null));
	const rankAmong = (g: PoolGroup) => (g.by === 'project' && g.tag ? (order.get(g.tag.key) ?? 0) : 0);
	const person = (g: PoolGroup) => (g.by === 'person' ? (g.person ?? '') : '');
	sections.sort(
		(a, b) => rank(a.group) - rank(b.group) || b.tasks.length - a.tasks.length || rankAmong(a.group) - rankAmong(b.group) || person(a.group).localeCompare(person(b.group))
	);
	return withDone(sections, done);
}

/** How much of a [space]'s work is done. */
export interface SpaceShare {
	space: Space;
	done: number;
	all: number;
}

/** The pool in numbers, as its list counts them: a subtask is part of its task. */
export interface PoolStats {
	today: number;
	overdue: number;
	toDo: number;
	done: number;
	/** The spaces with tasks, in their order. */
	spaces: SpaceShare[];
}

export const NO_STATS: PoolStats = { today: 0, overdue: 0, toDo: 0, done: 0, spaces: [] };

/** What is in [place] in numbers. */
export function statsIn(pool: Pool, today: LocalDate, place: PoolPlace = EVERYWHERE): PoolStats {
	const stats: PoolStats = { ...NO_STATS };
	const shares = new Map<SpaceId, SpaceShare>();
	const count = (t: Task) => {
		let s = shares.get(t.space);
		if (!s) {
			const space = pool.space(t.space);
			if (!space) return;
			shares.set(t.space, (s = { space, done: 0, all: 0 }));
		}
		s.all++;
		if (t.done) s.done++;
	};
	const [toDo, done] = [pool.toDoIn(place), pool.doneIn(place)];
	for (const t of toDo) {
		count(t);
		const day = firstDay(t);
		if (day != null && day < today) stats.overdue++;
		else if (day === today) stats.today++;
	}
	done.forEach(count);
	stats.toDo = toDo.length;
	stats.done = done.length;
	stats.spaces = pool.spaces.flatMap((s) => shares.get(s.id) ?? []);
	return stats;
}
