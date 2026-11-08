import { dateOf, dayOfWeek, isValidDate, partsOf, plusYears, type LocalDate } from '$lib/logic/time';

/*
 * The words every part of the task language shares (days, word edges), apart so that the parsers of repeats and
 * reminders and TaskParse can all use them without importing one another.
 */

/** The day words: English and Italian, weekdays in full or short. */
export const DW =
	'today|tonight|tomorrow|next week|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?' +
	'|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima' +
	'|luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica';

/** Word edges that know accented letters ("venerdì"): \b only knows a-z. */
export const WB = '(?<![\\p{L}\\p{N}])';
export const WE = '(?![\\p{L}\\p{N}])';

export function cap(s: string): string {
	return s.charAt(0).toUpperCase() + s.slice(1);
}

const DOWS: Record<string, number> = {
	mon: 1, lun: 1, tue: 2, mar: 2, wed: 3, mer: 3, thu: 4, gio: 4, fri: 5, ven: 5, sat: 6, sab: 6, sun: 7, dom: 7
};

/** Days from [today] for a date word ("tomorrow", "fri", "3/11", "domani", "venerdì"). */
export function dayOffset(word: string, today: LocalDate): number {
	const w = word.toLowerCase().trim();
	if (['today', 'tonight', 'oggi', 'stasera', 'stanotte'].includes(w)) return 0;
	if (w === 'tomorrow' || w === 'domani') return 1;
	if (w === 'dopodomani') return 2;
	if (w === 'next week' || w.endsWith('settimana')) return 7;
	const dm = /^(\d{1,2})\/(\d{1,2})$/u.exec(w);
	if (dm) {
		const d = Number(dm[1]);
		const mo = Number(dm[2]);
		const { year } = partsOf(today);
		// a day that doesn't exist ("31/2") is none: today, as java.time's refusal reads there
		if (!isValidDate(year, mo, d)) return 0;
		let date = dateOf(year, mo, d);
		if (date < today) date = plusYears(date, 1);
		return date - today;
	}
	const dow = DOWS[w.slice(0, 3)];
	if (dow == null) return 0;
	return (dow - dayOfWeek(today) + 7) % 7;
}
