import { dateOf, dayOfWeek, isValidDate, partsOf, type LocalDate } from '$lib/logic/time';

/*
 * The words every part of the task language shares (days, word edges), apart so that the parsers of repeats and
 * reminders and TaskParse can all use them without importing one another.
 */

const WEEKDAY_EN = 'mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?';
const WEEKDAY_IT = 'luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica';

/**
 * The day words: English and Italian, weekdays in full or short. "next monday", "lunedì prossimo" and "il prossimo
 * lunedì" come before the weekday alone, so the whole of them is the day: never today, the one after it ([dayOffset]).
 */
export const DW =
	`today|tonight|tomorrow|next week|next\\s+(?:${WEEKDAY_EN})` +
	`|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:${WEEKDAY_IT})|(?:${WEEKDAY_IT})\\s+prossim[oa]` +
	`|${WEEKDAY_EN}|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima` +
	`|${WEEKDAY_IT}`;

const NEXT_WORD = /^next\s+|^(?:il\s+|la\s+)?prossim[oa]\s+|\s+prossim[oa]$/u;

/** Word edges that know accented letters ("venerdì"): \b only knows a-z. */
export const WB = '(?<![\\p{L}\\p{N}])';
export const WE = '(?![\\p{L}\\p{N}])';

/**
 * A day written in figures, day first: "3/11", "31/12/2026". Not inside a longer one ("12/31/2026" isn't "31/20");
 * [isDayWord] says whether it exists.
 */
export const NUMERIC_DAY = '(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/])';

const DAY_MONTH = /^(\d{1,2})\/(\d{1,2})(?:\/(\d{4}))?$/u;
const SPACES = /\s+/gu;

/** Whether a day word is a day: one written in figures must exist ("31/02", "12/31/2026" don't); the others always do. */
export function isDayWord(word: string): boolean {
	const m = DAY_MONTH.exec(word.trim());
	if (!m) return true;
	// without its year, a leap year: 29/2 is a day
	return isValidDate(m[3] ? Number(m[3]) : 2024, Number(m[2]), Number(m[1]));
}

export function cap(s: string): string {
	return s.charAt(0).toUpperCase() + s.slice(1);
}

const DOWS: Record<string, number> = {
	mon: 1, lun: 1, tue: 2, mar: 2, wed: 3, mer: 3, thu: 4, gio: 4, fri: 5, ven: 5, sat: 6, sab: 6, sun: 7, dom: 7
};

/**
 * Days from [today] for a date word ("tomorrow", "fri", "3/11", "31/12/2026", "domani", "venerdì"). A day and month
 * already gone this year is next year's; one with its year is that day, gone or not. A weekday is the next one to
 * come, today included; "next friday" is the next one after today.
 */
export function dayOffset(word: string, today: LocalDate): number {
	const w = word.toLowerCase().trim().replace(SPACES, ' ');
	if (['today', 'tonight', 'oggi', 'stasera', 'stanotte'].includes(w)) return 0;
	if (w === 'tomorrow' || w === 'domani') return 1;
	if (w === 'dopodomani') return 2;
	if (w === 'next week' || w.includes('settimana')) return 7;
	const dm = DAY_MONTH.exec(w);
	if (dm) {
		const d = Number(dm[1]);
		const mo = Number(dm[2]);
		const year = dm[3] ? Number(dm[3]) : null;
		if (year != null) return isValidDate(year, mo, d) ? dateOf(year, mo, d) - today : 0;
		// the first one from today on: this year's, or the next year that has it ("29/2"); none ("31/2"), today
		const y = partsOf(today).year;
		for (let at = y; at <= y + 4; at++) if (isValidDate(at, mo, d) && dateOf(at, mo, d) >= today) return dateOf(at, mo, d) - today;
		return 0;
	}
	// "next monday", "lunedì prossimo": the weekday after today, a week on when today is that day
	const next = NEXT_WORD.exec(w);
	const day = next ? (w.slice(0, next.index) + w.slice(next.index + next[0].length)).trim() : w;
	const dow = DOWS[day.slice(0, 3)];
	if (dow == null) return 0;
	const ahead = (dow - dayOfWeek(today) + 7) % 7;
	return next && ahead === 0 ? 7 : ahead;
}
