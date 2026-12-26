import type { Recurrence, RepeatUnit } from '$lib/data/tasks/Task';
import { dayOfWeek, type LocalDate } from '$lib/logic/time';

/*
 * A repeat as the app keeps and shows it (data/Recurrence.kt). Its dates, streaks and the reading of "every monday"
 * are the shared core's (logic/core, TaskCore.recurrence and parse).
 */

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
