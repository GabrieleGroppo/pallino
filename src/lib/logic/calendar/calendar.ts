import type { Task } from '$lib/data/tasks/Task';
import { withTaskCore } from '$lib/logic/add/activeCore.svelte';
import type { RecurrenceCore } from '$lib/logic/tasks/recurrence';
import { timeOf } from '$lib/logic/tasks/reminders';
import { MINUTES_PER_DAY, partsOf, type LocalDate, type LocalTime } from '$lib/logic/time';

/**
 * What the calendar shows on a day (Tasks' Calendar, on a computer): a task on its day; a day a task repeats on after
 * its own ([kind] 'repeat', drawn from the rule: the task itself is still on its day); the day a task is due by, when
 * that isn't its day ('deadline').
 */
export interface CalendarEntry {
	kind: 'task' | 'repeat' | 'deadline';
	task: Task;
	day: LocalDate;
	/** Its time on that day (a deadline's own), or null for the whole day. */
	time: LocalTime | null;
	/** How long it takes, for a task with a time; null when nobody said. */
	minutes: number | null;
	/** Due on that day too: a task whose deadline is its own day. */
	due: boolean;
	key: string;
}

/** Enough for a daily task over the six weeks of a month, and a bound for any rule. */
const MAX_REPEATS = 60;

/**
 * The entries of [tasks] from [from] to [to] (both included), day by day: those without a time first, then by their
 * time; open ones before done ones, the more urgent first. A rule that repeats from the day it is done has no days
 * ahead to show: the next one depends on when it is done.
 */
export function calendarEntries(tasks: readonly Task[], from: LocalDate, to: LocalDate): Map<LocalDate, CalendarEntry[]> {
	return withTaskCore(core => entriesFor(tasks, from, to, core.recurrence));
}

function entriesFor(tasks: readonly Task[], from: LocalDate, to: LocalDate, recurrence: RecurrenceCore) {
	const byDay = new Map<LocalDate, CalendarEntry[]>();
	const put = (e: CalendarEntry) => {
		const list = byDay.get(e.day);
		if (list) list.push(e);
		else byDay.set(e.day, [e]);
	};
	for (const t of tasks) {
		const time = timeOf(t.time);
		const minutes = time == null ? null : t.durationMinutes;
		if (t.day != null) {
			const due = t.deadline === t.day;
			if (t.day >= from && t.day <= to) put({ kind: 'task', task: t, day: t.day, time, minutes, due, key: `${t.id}` });
			const r = t.recurrence;
			if (r && !r.fromCompletion && !t.done && t.day < to) {
				// the day of the month it keeps, as the task's own (the 31st stays the 31st after a shorter month)
				const rule = r.anchorDay == null ? { ...r, anchorDay: partsOf(t.day).dayOfMonth } : r;
				let d = t.day;
				// Jump to the first visible date even for a habit last completed decades ago.
				for (let shown = 0; shown < MAX_REPEATS; shown++) {
					const next = recurrence.next(rule, d, Math.max(d, from - 1));
					if (next <= d || next > to) break;
					d = next;
					put({ kind: 'repeat', task: t, day: d, time, minutes, due: false, key: `${t.id}@${d}` });
				}
			}
		}
		if (t.deadline != null && t.deadline !== t.day && t.deadline >= from && t.deadline <= to) {
			put({ kind: 'deadline', task: t, day: t.deadline, time: timeOf(t.deadlineTime), minutes: null, due: true, key: `${t.id}!` });
		}
	}
	for (const list of byDay.values()) list.sort(byTime);
	return byDay;
}

function byTime(a: CalendarEntry, b: CalendarEntry): number {
	return (a.time ?? -1) - (b.time ?? -1) || Number(a.task.done) - Number(b.task.done) || a.task.prio - b.task.prio || a.task.title.localeCompare(b.task.title);
}

/** An entry with a time, where the week draws it: from [start] to [end], in column [col] of [cols] side by side. */
export interface PlacedEntry {
	entry: CalendarEntry;
	start: LocalTime;
	end: LocalTime;
	col: number;
	cols: number;
}

/**
 * The entries with a time of one day, laid out on the hours of the week: each as long as it takes, at least
 * [shortest] minutes so that its title can be read; those that meet share the width, side by side, each in the first
 * column free when it starts.
 */
export function layoutDay(entries: readonly CalendarEntry[], shortest = 30): PlacedEntry[] {
	const timed = entries
		.filter((e) => e.time != null)
		.map((e) => ({ entry: e, start: e.time!, end: Math.min(MINUTES_PER_DAY, e.time! + Math.max(shortest, e.minutes ?? 0)) }))
		.sort((a, b) => a.start - b.start || b.end - a.end);
	const placed: PlacedEntry[] = [];
	let group: PlacedEntry[] = [];
	let ends: LocalTime[] = [];
	let groupEnd = -1;
	const close = () => {
		for (const p of group) p.cols = ends.length;
		group = [];
		ends = [];
	};
	for (const x of timed) {
		if (x.start >= groupEnd) close();
		let col = ends.findIndex((end) => end <= x.start);
		if (col < 0) col = ends.push(x.end) - 1;
		else ends[col] = x.end;
		const p: PlacedEntry = { ...x, col, cols: 1 };
		group.push(p);
		placed.push(p);
		groupEnd = Math.max(groupEnd, x.end);
	}
	close();
	return placed;
}
