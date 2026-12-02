import type { Task } from '$lib/data/tasks/Task';
import { timeOf } from '$lib/logic/tasks/reminders';
import { dayOfMoment, timeOfMoment, type LocalDate, type LocalDateTime, type LocalTime } from '$lib/logic/time';

/* Port of logic/timeline/DayPlan.kt and TimelineItem.kt. */

/** Free time shorter than this between two tasks gets no line of its own. */
export const MIN_FREE_MINUTES = 15;

/**
 * [task] at [start], for [minutes] (null when it has no duration: a moment, not a block), until [end] (minutes of its day,
 * past midnight when it goes on to the next). [overlaps] when it starts before the task above has ended.
 */
export interface TimelineBlock {
	kind: 'block';
	task: Task;
	start: LocalTime;
	minutes: number | null;
	end: number;
	overlaps: boolean;
}

/** A line of a day's timeline, from the top of the day down: a task at its time, the free time after it, the time it is. */
export type TimelineItem =
	| TimelineBlock
	/** Nothing planned [from] a time [to] another: between two tasks, or before the next one when it is now. */
	| { kind: 'free'; from: LocalTime; to: LocalTime; minutes: number }
	/** The time it is, on today's timeline: between the task that has gone and the next one. */
	| { kind: 'now'; time: LocalTime };

/**
 * What there is to do on [day], every space together: [anytime], the tasks with no time, then the [timeline] from the
 * top of the day down.
 */
export interface DayPlan {
	day: LocalDate;
	anytime: Task[];
	timeline: TimelineItem[];
	blocks: TimelineBlock[];
	open: number;
	done: number;
	/** The minutes of the tasks that say how long they take, done ones too: the day as it was planned. */
	plannedMinutes: number;
	isEmpty: boolean;
}

/**
 * The plan of [day] out of [tasks], whatever their space, as it looks at [now].
 *
 * - The timeline has the tasks of that day with a time, the earliest first (the same time keeps their order), each
 *   for its duration; between two of them, the free time of [MIN_FREE_MINUTES] or more; on today, where the time it is
 *   falls. A task that starts before the one above has ended overlaps it.
 * - Anytime has the tasks of that day without a time. On today also the open tasks left on an earlier day (overdue)
 *   and those with no day whose deadline is today or has passed: they are to be done today too. The overdue ones come
 *   first, then those with a deadline, then the day's own, the most important first; done ones at the bottom.
 */
export function planDay(tasks: Task[], day: LocalDate, now: LocalDateTime): DayPlan {
	const today = dayOfMoment(now);
	const isToday = day === today;
	const timed: { task: Task; start: LocalTime }[] = [];
	const anytime: Task[] = [];
	for (const t of tasks) {
		if (t.day === day) {
			const start = timeOf(t.time);
			if (start != null) timed.push({ task: t, start });
			else anytime.push(t);
		} else if (!isToday || t.done) continue;
		else if (t.day != null ? t.day < today : t.deadline != null && t.deadline <= today) anytime.push(t);
	}
	const group = (t: Task) => (t.done ? 3 : t.day == null ? 1 : t.day < day ? 0 : 2);
	// as Kotlin's compareBy: what isn't there comes first
	const byDay = (a: LocalDate | null, b: LocalDate | null) => (a ?? -Infinity) === (b ?? -Infinity) ? 0 : (a ?? -Infinity) - (b ?? -Infinity);
	anytime.sort((a, b) => group(a) - group(b) || a.prio - b.prio || byDay(a.day, b.day) || byDay(a.deadline, b.deadline));
	timed.sort((a, b) => a.start - b.start);
	const blocks = timed.map(({ task, start }): TimelineBlock => {
		const minutes = task.durationMinutes != null && task.durationMinutes > 0 ? task.durationMinutes : null;
		return { kind: 'block', task, start, minutes, end: start + (minutes ?? 0), overlaps: false };
	});
	const timeline = timelineOf(blocks, isToday ? timeOfMoment(now) : null);
	const all = [...anytime, ...blocks.map((b) => b.task)];
	const done = all.filter((t) => t.done).length;
	return {
		day,
		anytime,
		timeline,
		blocks: timeline.filter((i): i is TimelineBlock => i.kind === 'block'),
		open: all.length - done,
		done,
		plannedMinutes: all.reduce((sum, t) => sum + (t.durationMinutes ?? 0), 0),
		isEmpty: all.length === 0
	};
}

/**
 * How many open tasks each day has that has some, as [planDay] counts them: a day's own, and today's also what was
 * left behind and what is due by today. The dots of the days to pick from (DayPlan.kt openByDay).
 */
export function openByDay(tasks: Task[], now: LocalDateTime): Map<LocalDate, number> {
	const open = new Map<LocalDate, number>();
	for (const t of tasks) if (!t.done && t.day != null) open.set(t.day, (open.get(t.day) ?? 0) + 1);
	const today = dayOfMoment(now);
	const todays = planDay(tasks, today, now).open;
	if (todays > 0) open.set(today, todays);
	else open.delete(today);
	return open;
}

/** [blocks] (by start) with the free time between them, overlaps marked, and [now] where it falls. */
function timelineOf(blocks: TimelineBlock[], now: LocalTime | null): TimelineItem[] {
	const items: TimelineItem[] = [];
	const free = (from: number, to: number) => {
		if (to - from >= MIN_FREE_MINUTES) items.push({ kind: 'free', from, to, minutes: to - from });
	};
	let nowPlaced = now == null;
	// where the tasks above end: the latest end so far, since a long one can outlast the next
	let cursor: number | null = null;
	for (const b of blocks) {
		if (!nowPlaced && now! < b.start && (cursor == null || now! >= cursor)) {
			// the time it is comes before this task, after the ones above: the free time left starts now
			items.push({ kind: 'now', time: now! });
			free(now!, b.start);
			nowPlaced = true;
		} else {
			// now inside a task above: that task is in progress, it needs no line
			if (!nowPlaced && now! < b.start) nowPlaced = true;
			if (cursor != null) free(cursor, b.start);
		}
		items.push({ ...b, overlaps: cursor != null && b.start < cursor });
		cursor = Math.max(cursor ?? 0, b.end);
	}
	// after the last task, once it is over
	if (!nowPlaced && cursor != null && now! >= cursor) items.push({ kind: 'now', time: now! });
	return items;
}
