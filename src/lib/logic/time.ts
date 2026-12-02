/*
 * Dates as Pallino keeps them: local, never with a zone (a task is "tomorrow at 10", wherever the computer is).
 * What java.time gives the app on Android is here as plain numbers, cheap to compare and to send to the worker:
 *
 * - a day (LocalDate) is an epoch day, days since 1970-01-01, as Room stores `due_day`;
 * - a time of day (LocalTime) is minutes since midnight;
 * - a moment (LocalDateTime) is epoch minutes in local time: day * 1440 + minutes.
 *
 * Until the shared Kotlin logic is compiled to JavaScript (docs/WEB.md, phase 1), this is the port that the rest of
 * `logic/` builds on.
 */

export type LocalDate = number;
export type LocalTime = number;
export type LocalDateTime = number;

export const MINUTES_PER_DAY = 24 * 60;

const MS_PER_DAY = 86_400_000;
const DAY_NAMES = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
const DAY_NAMES_FULL = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const MONTH_NAMES_FULL = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

/** The epoch day of a calendar date; [month] from 1 to 12. */
export function dateOf(year: number, month: number, day: number): LocalDate {
	return Math.floor(Date.UTC(year, month - 1, day) / MS_PER_DAY);
}

/** Whether [year]-[month]-[day] exists ("31/2" doesn't). */
export function isValidDate(year: number, month: number, day: number): boolean {
	return month >= 1 && month <= 12 && day >= 1 && day <= lengthOfMonth(year, month);
}

/** Year, month (1-12) and day of the month of [day]. */
export function partsOf(day: LocalDate): { year: number; month: number; dayOfMonth: number } {
	const d = new Date(day * MS_PER_DAY);
	return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, dayOfMonth: d.getUTCDate() };
}

/** 1 Monday … 7 Sunday, as java.time's DayOfWeek.value. 1970-01-01 was a Thursday. */
export function dayOfWeek(day: LocalDate): number {
	return ((((day + 3) % 7) + 7) % 7) + 1;
}

/** The Monday of [day]'s week: the week goes from Monday to Sunday (Dates.kt mondayOf). */
export function mondayOf(day: LocalDate): LocalDate {
	return day - (dayOfWeek(day) - 1);
}

export function lengthOfMonth(year: number, month: number): number {
	return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

/** [day] plus [n] months, on the same day of the month or the last one of a shorter month (31 Jan + 1 → 28 Feb). */
export function plusMonths(day: LocalDate, n: number): LocalDate {
	const { year, month, dayOfMonth } = partsOf(day);
	const total = year * 12 + (month - 1) + n;
	const y = Math.floor(total / 12);
	const m = (total % 12) + 1;
	return dateOf(y, m, Math.min(dayOfMonth, lengthOfMonth(y, m)));
}

export function plusYears(day: LocalDate, n: number): LocalDate {
	return plusMonths(day, n * 12);
}

/** [day] moved to day [dayOfMonth] of its month, or the last one if the month is shorter. */
export function withDayOfMonth(day: LocalDate, dayOfMonth: number): LocalDate {
	const { year, month } = partsOf(day);
	return dateOf(year, month, Math.min(dayOfMonth, lengthOfMonth(year, month)));
}

/** "2026-11-04", as java.time writes a LocalDate. */
export function isoDate(day: LocalDate): string {
	const { year, month, dayOfMonth } = partsOf(day);
	return `${String(year).padStart(4, '0')}-${pad2(month)}-${pad2(dayOfMonth)}`;
}

/** A LocalDate written as "2026-11-04", or null. */
export function parseIsoDate(s: string | null | undefined): LocalDate | null {
	const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec((s ?? '').trim());
	if (!m) return null;
	const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
	return isValidDate(y, mo, d) ? dateOf(y, mo, d) : null;
}

/** "10:00", as java.time writes a LocalTime with whole minutes. */
export function isoTime(t: LocalTime): string {
	return `${pad2(Math.floor(t / 60))}:${pad2(t % 60)}`;
}

/** A LocalTime written as "10:00" (or "10:00:30", whose seconds are left out), or null. */
export function parseIsoTime(s: string | null | undefined): LocalTime | null {
	const m = /^(\d{2}):(\d{2})(?::\d{2}(?:\.\d+)?)?$/.exec((s ?? '').trim());
	if (!m) return null;
	const h = Number(m[1]);
	const min = Number(m[2]);
	return h < 24 && min < 60 ? h * 60 + min : null;
}

export function timeOfDay(hour: number, minute = 0): LocalTime {
	return hour * 60 + minute;
}

export function atTime(day: LocalDate, time: LocalTime): LocalDateTime {
	return day * MINUTES_PER_DAY + time;
}

export function dayOfMoment(m: LocalDateTime): LocalDate {
	return Math.floor(m / MINUTES_PER_DAY);
}

export function timeOfMoment(m: LocalDateTime): LocalTime {
	return ((m % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY;
}

/** "2026-10-27T09:00", as java.time writes a LocalDateTime with whole minutes. */
export function isoDateTime(m: LocalDateTime): string {
	return `${isoDate(dayOfMoment(m))}T${isoTime(timeOfMoment(m))}`;
}

/** "2026-10-27T09:00" (seconds, if any, are dropped), or null. */
export function parseIsoDateTime(s: string | null | undefined): LocalDateTime | null {
	const [d, t] = (s ?? '').trim().split('T');
	const day = parseIsoDate(d);
	const time = parseIsoTime(t);
	return day == null || time == null ? null : atTime(day, time);
}

/** The local day and time of a JavaScript date, in the computer's zone. */
export function localDateOf(date: Date): LocalDate {
	return dateOf(date.getFullYear(), date.getMonth() + 1, date.getDate());
}

export function localDateTimeOf(date: Date): LocalDateTime {
	return atTime(localDateOf(date), date.getHours() * 60 + date.getMinutes());
}

/** The JavaScript date of a local moment, in the computer's zone. */
export function dateOfMoment(m: LocalDateTime): Date {
	const { year, month, dayOfMonth } = partsOf(dayOfMoment(m));
	const t = timeOfMoment(m);
	return new Date(year, month - 1, dayOfMonth, Math.floor(t / 60), t % 60);
}

/** "Wed", "Wednesday". */
export function weekdayName(day: LocalDate, full = false): string {
	return (full ? DAY_NAMES_FULL : DAY_NAMES)[dayOfWeek(day) - 1];
}

/** "Nov", "November". */
export function monthName(month: number, full = false): string {
	return (full ? MONTH_NAMES_FULL : MONTH_NAMES)[month - 1];
}

/** "Wed 4 Nov". */
export function dateLabel(day: LocalDate): string {
	const { month, dayOfMonth } = partsOf(day);
	return `${weekdayName(day)} ${dayOfMonth} ${monthName(month)}`;
}

/** "4 Nov 2025". */
export function yearDateLabel(day: LocalDate): string {
	const { year, month, dayOfMonth } = partsOf(day);
	return `${dayOfMonth} ${monthName(month)} ${year}`;
}

/** "2:07 PM". */
export function clockLabel(t: LocalTime): string {
	const h = Math.floor(t / 60);
	const h12 = h % 12 === 0 ? 12 : h % 12;
	return `${h12}:${pad2(t % 60)} ${h < 12 ? 'AM' : 'PM'}`;
}

export function pad2(n: number): string {
	return String(n).padStart(2, '0');
}
