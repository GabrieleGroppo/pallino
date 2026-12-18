import type { HabitProgress, Recurrence, RepeatUnit, Task } from '$lib/data/tasks/Task';
import { dayOfWeek, partsOf, plusMonths, plusYears, withDayOfMonth, type LocalDate } from '$lib/logic/time';
import { WB, WE, dayOffset } from './words';

/* Port of data/Recurrence.kt and logic/RecurrenceLanguage.kt. */

const UNIT_LABEL: Record<RepeatUnit, string> = { Day: 'day', Week: 'week', Month: 'month', Year: 'year', Weekday: 'weekday' };

export function recurrence(unit: RepeatUnit, interval = 1, fromCompletion = false, anchorDay: number | null = null): Recurrence {
	if (!Number.isInteger(interval) || interval < 1 || interval > 999) throw new RangeError('interval must be 1..999');
	if (anchorDay != null && (!Number.isInteger(anchorDay) || anchorDay < 1 || anchorDay > 31)) throw new RangeError('anchorDay must be 1..31');
	if (unit === 'Weekday' && interval !== 1) throw new RangeError('weekdays repeat every day');
	return { unit, interval, fromCompletion, anchorDay };
}

/** "Every day", "Every 2 weeks", "Every weekday after completion". */
export function recurrenceLabel(r: Recurrence): string {
	const base =
		r.unit === 'Weekday'
			? 'Every weekday'
			: 'Every ' + (r.interval === 1 ? '' : `${r.interval} `) + UNIT_LABEL[r.unit] + (r.interval === 1 ? '' : 's');
	return base + (r.fromCompletion ? ' after completion' : '');
}

function weekdayOnOrAfter(date: LocalDate): LocalDate {
	const dow = dayOfWeek(date);
	return dow === 6 ? date + 2 : dow === 7 ? date + 1 : date;
}

/** First scheduled day, today unless the rule only allows weekdays. */
export function firstOccurrence(r: Recurrence, today: LocalDate): LocalDate {
	return r.unit === 'Weekday' ? weekdayOnOrAfter(today) : today;
}

function monthsBetween(a: LocalDate, b: LocalDate): number {
	const pa = partsOf(a);
	const pb = partsOf(b);
	return (pb.year - pa.year) * 12 + (pb.month - pa.month);
}

/** Strictly after completion for a fixed schedule; missed dates are skipped without creating tasks. */
export function nextOccurrence(r: Recurrence, scheduled: LocalDate, completed: LocalDate): LocalDate {
	if (r.unit === 'Weekday') return weekdayOnOrAfter(Math.max(scheduled, completed) + 1);
	const base = r.fromCompletion ? completed : scheduled;
	const anchor = r.fromCompletion ? partsOf(completed).dayOfMonth : (r.anchorDay ?? partsOf(scheduled).dayOfMonth);
	const at = (n: number): LocalDate => {
		switch (r.unit) {
			case 'Day':
				return base + n * r.interval;
			case 'Week':
				return base + n * r.interval * 7;
			case 'Month':
				return withDayOfMonth(plusMonths(base, n * r.interval), anchor);
			default:
				return withDayOfMonth(plusYears(base, n * r.interval), anchor);
		}
	};
	let elapsed: number;
	switch (r.unit) {
		case 'Day':
			elapsed = completed - base;
			break;
		case 'Week':
			elapsed = Math.trunc((completed - base) / 7);
			break;
		case 'Month':
			elapsed = monthsBetween(base, completed);
			break;
		default:
			elapsed = partsOf(completed).year - partsOf(base).year;
	}
	let n = Math.max(1, Math.trunc(elapsed / r.interval));
	let next = at(n);
	while (next <= completed) next = at(++n);
	return next;
}

/** The statistics after completing an occurrence scheduled on [scheduled], on [today]. */
export function habitCompleted(h: HabitProgress, rule: Recurrence, scheduled: LocalDate, today: LocalDate): HabitProgress {
	const consecutive =
		h.lastScheduled != null &&
		h.lastCompleted != null &&
		nextOccurrence(rule, h.lastScheduled, h.lastCompleted) === scheduled &&
		today <= scheduled;
	const streak = consecutive ? Math.min(h.streak + 1, 2_147_483_647) : 1;
	return { total: Math.min(h.total + 1, 2_147_483_647), streak, best: Math.max(h.best, streak), lastCompleted: today, lastScheduled: scheduled };
}

/** No streak while the current occurrence is overdue; its best and total are never lost. */
export function currentStreak(t: Task, today: LocalDate): number {
	return t.day != null && t.day < today && !t.done ? 0 : t.habit.streak;
}

export interface OccurrencePlan {
	day: LocalDate;
	anchorDay: number;
	habit: HabitProgress;
	resetChild(day: LocalDate | null, recurring: boolean, reopen: (date: LocalDate | null) => void): void;
}

export interface RecurrenceCore {
	next: typeof nextOccurrence;
	currentStreak: typeof currentStreak;
	complete(rule: Recurrence, scheduled: LocalDate, today: LocalDate, previous: HabitProgress): OccurrencePlan;
}

export const webRecurrence: RecurrenceCore = {
	next: nextOccurrence,
	currentStreak,
	complete(rule, scheduled, today, previous) {
		const anchorDay = rule.anchorDay ?? partsOf(scheduled).dayOfMonth;
		const anchored = { ...rule, anchorDay };
		const day = nextOccurrence(anchored, scheduled, today);
		return {
			day, anchorDay,
			habit: habitCompleted(previous, anchored, scheduled, today),
			resetChild(date, recurring, reopen) {
				if (!recurring) reopen(date == null ? null : date + (day - scheduled));
			}
		};
	}
};

/** A recognised repeat phrase. Masked before dates are parsed, so `every Monday` is one token. */
export interface ParsedRecurrence {
	rule: Recurrence;
	/** Where it is in the text: [start, end). */
	start: number;
	end: number;
	weekday: string | null;
}

export function parsedFirst(p: ParsedRecurrence, today: LocalDate): LocalDate {
	return p.weekday != null ? today + dayOffset(p.weekday, today) : firstOccurrence(p.rule, today);
}

const WEEKDAY =
	'mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica';
const PERIODS =
	'weekdays?|working days?|giorn[oi] lavorativ[oi]|giorn[oi] ferial[ei]|days?|weeks?|months?|years?|giorn[oi]|settiman[ae]|mes[ei]|ann[oi]';
const REPEAT_RE = new RegExp(
	`${WB}(?:(every|ogni)(!)?\\s+(?:([1-9]\\d{0,2})\\s+)?(${PERIODS}|${WEEKDAY})|daily|weekly|monthly|yearly|quotidianamente|tutti i giorni)${WE}`,
	'iu'
);
const WEEKDAY_RE = new RegExp(`^(?:${WEEKDAY})$`, 'iu');

/** "every monday", "ogni 2 settimane", "every! 3 days", "daily"… or null. */
export function parseRecurrence(text: string): ParsedRecurrence | null {
	const m = REPEAT_RE.exec(text);
	if (!m) return null;
	const bang = m[2] ?? '';
	const token = (m[4] ?? '').toLowerCase() || m[0].toLowerCase();
	const interval = m[3] ? Number(m[3]) : 1;
	const isWeekday = WEEKDAY_RE.test(token);
	let unit: RepeatUnit;
	if (
		isWeekday ||
		(token.startsWith('week') && token !== 'weekdays' && token !== 'weekday') ||
		token.startsWith('settiman')
	)
		unit = 'Week';
	else if (token.startsWith('month') || token.startsWith('mes')) unit = 'Month';
	else if (token.startsWith('year') || token.startsWith('ann')) unit = 'Year';
	else if (
		['weekday', 'weekdays', 'working day', 'working days'].includes(token) ||
		token.includes('lavorativ') ||
		token.includes('ferial')
	)
		unit = 'Weekday';
	else unit = 'Day';
	if ((unit === 'Weekday' && interval !== 1) || (isWeekday && (interval !== 1 || bang !== ''))) return null;
	return {
		rule: { unit, interval, fromCompletion: bang !== '', anchorDay: null },
		start: m.index,
		end: m.index + m[0].length,
		weekday: isWeekday ? token : null
	};
}

/** The JSON shared by SQLite and backups; missing fields in older files mean an ordinary task. */
export function recurrenceJson(r: Recurrence): Record<string, unknown> {
	return { unit: r.unit, interval: r.interval, fromCompletion: r.fromCompletion, anchorDay: r.anchorDay };
}

export function readRecurrence(o: unknown): Recurrence | null {
	if (o == null || typeof o !== 'object') return null;
	const v = o as Record<string, unknown>;
	const unit = v.unit;
	if (unit !== 'Day' && unit !== 'Week' && unit !== 'Month' && unit !== 'Year' && unit !== 'Weekday') return null;
	try {
		return recurrence(
			unit,
			typeof v.interval === 'number' ? v.interval : 1,
			v.fromCompletion === true,
			typeof v.anchorDay === 'number' ? v.anchorDay : null
		);
	} catch {
		return null;
	}
}

export function encodeRecurrence(r: Recurrence | null): string | null {
	return r ? JSON.stringify(recurrenceJson(r)) : null;
}

export function decodeRecurrence(text: string | null | undefined): Recurrence | null {
	if (!text) return null;
	try {
		return readRecurrence(JSON.parse(text));
	} catch {
		return null;
	}
}
