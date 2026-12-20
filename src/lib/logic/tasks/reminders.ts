import type { TaskId } from '$lib/data/ids';
import type { Reminder, Task } from '$lib/data/tasks/Task';
import type { ReminderCore } from '$lib/logic/core/TaskCore';
import {
	clockLabel,
	dateLabel,
	dayOfMoment,
	isoDateTime,
	parseIsoDateTime,
	timeOfDay,
	timeOfMoment,
	type LocalDate,
	type LocalDateTime,
	type LocalTime
} from '$lib/logic/time';
import { durationLabel } from './durations';

/*
 * Reminders as the app keeps and shows them (logic/Reminders.kt). When they go off, and when a deadline has gone by,
 * is the shared core's (logic/core, TaskCore.reminders); so is reading ";tomorrow morning" on Add.
 */

/** The evening of a reminder ("This evening" is offered until then). */
const EVENING: LocalTime = timeOfDay(19);

/** "5:00 PM" (a task's time) → 17:00; null for what isn't a time. */
export function timeOf(label: string): LocalTime | null {
	if (label === '') return null;
	// a list reads the same few labels thousands of times
	const known = timeCache.get(label);
	if (known !== undefined) return known;
	const t = readTime(label);
	if (timeCache.size > 2000) timeCache.clear();
	timeCache.set(label, t);
	return t;
}

const timeCache = new Map<string, LocalTime | null>();

function readTime(label: string): LocalTime | null {
	const m = /^(\d{1,2}):(\d{2})\s*(AM|PM)$/iu.exec(label.trim());
	if (!m) return null;
	const h12 = Number(m[1]) % 12;
	const minute = Number(m[2]);
	if (minute > 59) return null;
	return timeOfDay(m[3].toUpperCase() === 'PM' ? h12 + 12 : h12, minute);
}

/** "Tomorrow, 9:00 AM", "Fri 30 Oct, 6:00 PM", "30 min before", "At its time". */
export function reminderLabel(r: Reminder, today: LocalDate): string {
	if (r.kind === 'before') return r.minutes === 0 ? 'At its time' : `${durationLabel(r.minutes)} before`;
	const day = dayOfMoment(r.time);
	const d = day - today;
	const dayText = d === 0 ? 'Today' : d === 1 ? 'Tomorrow' : dateLabel(day);
	return `${dayText}, ${clockLabel(timeOfMoment(r.time))}`;
}

/** How a reminder is saved, in the database and in backups: "at 2026-10-27T09:00", "before 30". */
export function encodeReminder(r: Reminder): string {
	return r.kind === 'at' ? `at ${isoDateTime(r.time)}` : `before ${r.minutes}`;
}

export function decodeReminder(s: string): Reminder | null {
	const t = s.trim();
	const space = t.indexOf(' ');
	if (space < 0) return null;
	const kind = t.slice(0, space);
	const value = t.slice(space + 1);
	if (kind === 'at') {
		const time = parseIsoDateTime(value);
		return time == null ? null : { kind: 'at', time };
	}
	if (kind === 'before' && /^\d+$/.test(value)) return { kind: 'before', minutes: Number(value) };
	return null;
}

/** Something to go off: a task's reminder. */
export interface Alarm {
	taskId: TaskId;
	at: LocalDateTime;
}

/** Local reminders in stable order. No dependency on tab state in this module shared with the worker. */
export function alarms(tasks: Task[], lead: number | null, core: ReminderCore): Alarm[] {
	const out: Alarm[] = [];
	for (const t of tasks) {
		if (!t.reminders.length && (lead == null || !t.time || t.day == null)) continue;
		for (const at of core.times(t, lead)) out.push({ taskId: t.id, at });
	}
	return out.sort((a, b) => a.at - b.at);
}

/** What the reminder field offers after ";" (a label, and what to write), filtered by what is typed. */
export function reminderSuggestions(typed: string, hasDate: boolean, now: LocalTime): { label: string; token: string }[] {
	const all: { label: string; token: string }[] = [];
	if (hasDate) {
		all.push({ label: '10 min before', token: '10m' }, { label: '1 h before', token: '1h' }, { label: '1 day before', token: '1d' });
	}
	if (now < EVENING) all.push({ label: 'This evening', token: 'evening' });
	all.push({ label: 'Tomorrow morning', token: 'tomorrow morning' }, { label: 'Tomorrow evening', token: 'tomorrow evening' });
	if (typed === '') return all;
	const t = typed.toLowerCase();
	return all.filter((s) => s.token.startsWith(t) || s.label.toLowerCase().split(' ').some((w) => w.startsWith(t)));
}
