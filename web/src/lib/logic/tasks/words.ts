import { dateOf, dayOfWeek, isValidDate, partsOf, type LocalDate } from '$lib/logic/time';

/*
 * The day words Add writes back (dateWordFor) and reads to show a day: "tomorrow", "fri", "3/11", "31/12/2026",
 * "domani". Reading them in a task's text is the shared core's (logic/core).
 */

const NEXT_WORD = /^next\s+|^(?:il\s+|la\s+)?prossim[oa]\s+|\s+prossim[oa]$/u;

const DAY_MONTH = /^(\d{1,2})\/(\d{1,2})(?:\/(\d{4}))?$/u;
const SPACES = /\s+/gu;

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
