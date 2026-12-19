import type { TaskId } from '$lib/data/ids';
import type { Reminder, Task } from '$lib/data/tasks/Task';
import {
	atTime,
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
import { isYours } from './people';
import { DW, NUMERIC_DAY, dayOffset, isDayWord } from './words';

/* Port of logic/Reminders.kt (the summaries stay on Android in v1: docs/WEB.md, phase 4). */

/** A reminder with a day and no time goes off in the morning; so does one relative to a task with no time. */
export const MORNING: LocalTime = timeOfDay(9);

/** The hours of "morning", "afternoon", "evening" and "night", and the same in Italian, in a reminder. */
export const DAY_PARTS: Record<string, LocalTime> = {
	morning: MORNING,
	afternoon: timeOfDay(15),
	evening: timeOfDay(19),
	night: timeOfDay(21),
	mattina: MORNING,
	pomeriggio: timeOfDay(15),
	sera: timeOfDay(19),
	notte: timeOfDay(21)
};

const PART = 'morning|afternoon|evening|night|mattina|pomeriggio|sera|notte';
const TIME = '\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?';
const AT = '(?:at|alle(?:\\s+ore)?|ore)\\s+';
const DATE = `${DW}|${NUMERIC_DAY}`;

/**
 * ";" and what follows, in lower-case text: a duration before the task ("30m", "1h", "2d"), or a day, a part of
 * the day and a time, each optional but not all. Group 1 is what follows ";".
 */
export const REMINDER_RE =
	`(?<!\\S);(\\d+\\s?(?:min|m|h|d)\\b|(?:(?:${DATE})(?:\\s+(?:${PART}))?(?:\\s+(?:${AT})?${TIME})?|(?:${PART})(?:\\s+(?:${AT})?${TIME})?|(?:${AT})?${TIME})(?![\\p{L}\\p{N}:]))`;

const WEEKDAY_PREFIXES = new Set(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun', 'lun', 'mar', 'mer', 'gio', 'ven', 'sab', 'dom']);

/**
 * The reminder that [expr] (what follows ";") stands for, at [now]. A day alone means its morning; a time or a part
 * of the day alone means the next one to come; a weekday already gone by this week means next week's.
 */
export function parseReminder(expr: string, now: LocalDateTime): Reminder | null {
	const e = expr.trim().toLowerCase();
	const rel = /^(\d+)\s?(min|m|h|d)$/u.exec(e);
	if (rel) {
		const unit = rel[2] === 'h' ? 60 : rel[2] === 'd' ? 24 * 60 : 1;
		const minutes = Number(rel[1]) * unit;
		// Android stores relative reminders in a signed Kotlin Int. Leave an overflow in the title.
		return minutes <= 2_147_483_647 ? { kind: 'before', minutes } : null;
	}
	const today = dayOfMoment(now);
	const dateWord = new RegExp(`^(?:${DW}|${NUMERIC_DAY})`, 'u').exec(e)?.[0] ?? null;
	// a day in figures that doesn't exist ("31/02") is no reminder
	if (dateWord != null && !isDayWord(dateWord)) return null;
	const rest = dateWord ? e.slice(dateWord.length) : e;
	const part = new RegExp(`\\b(${PART})\\b`, 'u').exec(rest)?.[0] ?? null;
	const italian = /\b(alle|ore)\b/u.test(rest);
	const left = rest.replace(new RegExp(`\\b(${PART}|at|alle|ore)\\b`, 'gu'), '').trim();
	let time: LocalTime | null = null;
	if (left !== '') {
		const m = /^(\d{1,2})(?:[:.](\d{2}))?\s?(am|pm)?$/u.exec(left);
		if (!m) return null;
		let h = Number(m[1]);
		const min = m[2] ? Number(m[2]) : 0;
		const ampm = m[3] ?? '';
		// with am or pm, an hour from 1 to 12: "13pm" is no time
		if (ampm !== '' && (h < 1 || h > 12)) return null;
		if (ampm === 'pm') {
			if (h < 12) h += 12;
		} else if (ampm === 'am') {
			if (h === 12) h = 0;
		} else if (part != null && part !== 'morning' && part !== 'mattina' && h < 12) h += 12;
		else if (italian && part == null && !m[2] && h >= 1 && h <= 6) h += 12;
		if (h > 23 || min > 59) return null;
		time = timeOfDay(h, min);
	}
	if (dateWord == null && part == null && time == null) return null;
	const at =
		time ??
		(part != null ? DAY_PARTS[part] : null) ??
		(dateWord === 'tonight' || dateWord === 'stanotte'
			? DAY_PARTS.night
			: dateWord === 'stasera'
				? DAY_PARTS.evening
				: MORNING);
	if (dateWord == null) {
		const first = atTime(today, at);
		return { kind: 'at', time: first > now ? first : first + 24 * 60 };
	}
	let moment = atTime(today + dayOffset(dateWord, today), at);
	if (WEEKDAY_PREFIXES.has(dateWord.slice(0, 3)) && moment <= now) moment += 7 * 24 * 60;
	return { kind: 'at', time: moment };
}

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

/** When a task is due: its day at its time, in the morning when it has no time; null when it has no day. */
export function taskMoment(t: Pick<Task, 'day' | 'time'>): LocalDateTime | null {
	return t.day == null ? null : atTime(t.day, timeOf(t.time) ?? MORNING);
}

/** When [r] goes off for [t]; null for one that counts back from a task with no date. */
export function reminderTime(r: Reminder, t: Pick<Task, 'day' | 'time'>): LocalDateTime | null {
	if (r.kind === 'at') return r.time;
	const m = taskMoment(t);
	return m == null ? null : m - r.minutes;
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

export interface ReminderCore {
	times(t: Pick<Task, 'day' | 'time' | 'who' | 'done' | 'reminders'>, lead: number | null): LocalDateTime[];
	deadlinePassed(t: Pick<Task, 'deadline' | 'deadlineTime'>, now: LocalDateTime): boolean;
}

export const webReminders: ReminderCore = {
	times(t, lead) {
		if (t.done || !isYours(t)) return [];
		const times = new Set<number>();
		for (const r of t.reminders) {
			const at = reminderTime(r, t);
			if (at != null) times.add(at);
		}
		if (lead != null && t.time !== '' && t.day != null) times.add(taskMoment(t)! - lead);
		return [...times].sort((a, b) => a - b);
	},
	deadlinePassed(t, now) {
		if (t.deadline == null) return false;
		const time = timeOf(t.deadlineTime);
		return time == null ? dayOfMoment(now) > t.deadline : now > atTime(t.deadline, time);
	}
};

/** Local reminders in stable order. No dependency on tab state in this module shared with the worker. */
export function alarms(tasks: Task[], lead: number | null, core: ReminderCore = webReminders): Alarm[] {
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
	if (now < DAY_PARTS.evening) all.push({ label: 'This evening', token: 'evening' });
	all.push({ label: 'Tomorrow morning', token: 'tomorrow morning' }, { label: 'Tomorrow evening', token: 'tomorrow evening' });
	if (typed === '') return all;
	const t = typed.toLowerCase();
	return all.filter((s) => s.token.startsWith(t) || s.label.toLowerCase().split(' ').some((w) => w.startsWith(t)));
}
