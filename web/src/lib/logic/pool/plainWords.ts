import { isValidDate } from '$lib/logic/time';

/* Port of logic/pool/PlainWords.kt. */

/** A stretch of a text written another way: [start, end) of it, and what stands there instead, before the spaces. */
export interface Reworded {
	start: number;
	end: number;
	short: string;
}

/** January to December: in English, in Italian and their short forms, but "set" ("3 set" is three sets). */
const MONTHS = [
	['january', 'gennaio', 'jan', 'gen'],
	['february', 'febbraio', 'feb'],
	['march', 'marzo', 'mar'],
	['april', 'aprile', 'apr'],
	['may', 'maggio', 'mag'],
	['june', 'giugno', 'jun', 'giu'],
	['july', 'luglio', 'jul', 'lug'],
	['august', 'agosto', 'aug', 'ago'],
	['september', 'settembre', 'sept', 'sep'],
	['october', 'ottobre', 'oct', 'ott'],
	['november', 'novembre', 'nov'],
	['december', 'dicembre', 'dec', 'dic']
];

const START = '(?<![\\p{L}\\p{N}/:.#&@~])';
const END = '(?![\\p{L}\\p{N}])';
const NAMES = MONTHS.flat()
	.sort((a, b) => b.length - a.length)
	.join('|');
const ENGLISH = MONTHS.map((m) => m[0]).join('|');
const DAY_MONTH = new RegExp(`${START}(?:(?:on|il)\\s+|l['’])?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th|°)?\\s+(?:of\\s+|di\\s+)?(${NAMES})(?:\\s+(\\d{4}))?${END}`, 'giu');
const MONTH_DAY = new RegExp(`${START}(?:on\\s+)?(${ENGLISH})\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?${END}(?!:\\d)`, 'giu');

/** "at 18" at the end, or before what can follow an hour: "look at 3 houses" has none. */
const AT_HOUR = new RegExp(
	`(?<![\\p{L}\\p{N}])at\\s(\\d{1,2})(?=\\s*(?:$|[,;.!#&@~]|(?:with|for|on|in|at|and|today|tonight|tomorrow|mon|tue|wed|thu|fri|sat|sun)(?:[a-z]*)${END}))`,
	'giu'
);

function date(m: RegExpMatchArray, day: string, month: string, year: string | undefined): Reworded | null {
	const at = MONTHS.findIndex((names) => names.includes(month.toLowerCase())) + 1;
	// a day that exists: 2024 is a leap year, as with no year 29 February is fine
	if (!isValidDate(year ? Number(year) : 2024, at, Number(day))) return null;
	return { start: m.index!, end: m.index! + m[0].length, short: `${Number(day)}/${at}${year ? `/${year}` : ''}` };
}

/**
 * The ways people write a day or an hour that the shared reading doesn't know ("5 gennaio", "January 5th", "il 3 marzo
 * 2027", "at 18"), written as it does ("5/1", "3/3/2027", "18:00"). What is written instead is never longer, and spaces
 * fill the rest: every letter after it keeps its place.
 */
export function plainWords(text: string): { text: string; words: Reworded[] } {
	const found: Reworded[] = [];
	const add = (r: Reworded | null) => r && found.push(r);
	for (const m of text.matchAll(DAY_MONTH)) add(date(m, m[1], m[2], m[3]));
	for (const m of text.matchAll(MONTH_DAY)) add(date(m, m[2], m[1], m[3]));
	for (const m of text.matchAll(AT_HOUR)) {
		const hour = Number(m[1]);
		const [start, end] = [m.index, m.index + m[0].length];
		// from 1 to 6, the afternoon, as "alle 5": nobody plans a task at five in the morning
		if (hour >= 1 && hour <= 6) add({ start, end, short: `${hour}pm` });
		else if (hour >= 7 && hour <= 23) add({ start, end, short: `${hour}:00` });
	}
	found.sort((a, b) => a.start - b.start);
	let out = text;
	const words: Reworded[] = [];
	for (const r of found) {
		const room = r.end - r.start;
		if (r.short.length > room || words.some((k) => k.end > r.start)) continue;
		words.push(r);
		out = out.slice(0, r.start) + r.short.padEnd(room) + out.slice(r.end);
	}
	return { text: out, words };
}
