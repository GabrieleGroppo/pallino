import { MAX_DURATION_MINUTES } from '$lib/data/tasks/Task';

/*
 * How long a task takes, written after "~" ("about"): "~15m", "~30min", "~1h", "~1h30", "~1.5h", "~2 ore", "~45 min".
 * From a minute to a day. Port of logic/tasks/Durations.kt.
 */

const DURATION_BODY =
	'(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)' +
	'(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?' +
	'|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m)';

/** "~1h30" in a task: alone (a space or nothing around it), so "a~1h" is no duration. */
const DURATION_RE = `(?<!\\S)~(?:${DURATION_BODY})(?![\\p{L}\\p{N}])`;

function minutesOf(m: RegExpExecArray | RegExpMatchArray): number | null {
	const [, hours, tight, spaced, alone] = m;
	let minutes: number;
	if (alone) minutes = Number(alone);
	else {
		const h = Number((hours ?? '0').replace(',', '.'));
		const extra = Number(tight || spaced || 0);
		// "1.5h30" makes no sense, and minutes after the hours are less than an hour
		if (extra >= 60 || (extra > 0 && h % 1 !== 0)) return null;
		minutes = Math.round(h * 60) + extra;
	}
	return minutes >= 1 && minutes <= MAX_DURATION_MINUTES ? minutes : null;
}

/** The first duration written in [text] ("~1h30"): its minutes and where it is ([start, end)); null if none. */
export function findDuration(text: string): { minutes: number; start: number; end: number } | null {
	const re = new RegExp(DURATION_RE, 'giu');
	for (const m of text.matchAll(re)) {
		const minutes = minutesOf(m);
		if (minutes != null) return { minutes, start: m.index!, end: m.index! + m[0].length };
	}
	return null;
}

/** A duration typed on its own, without "~": "45m", "1h30", "2 ore"; with [bareMinutes] "45" is minutes too. */
export function parseDuration(text: string, bareMinutes = false): number | null {
	const t = text.trim();
	if (bareMinutes && /^\d+$/.test(t)) {
		const n = Number(t);
		return n >= 1 && n <= MAX_DURATION_MINUTES ? n : null;
	}
	const m = new RegExp(`^(?:${DURATION_BODY})$`, 'iu').exec(t);
	return m ? minutesOf(m) : null;
}

/** "10 min", "1 h 30 min", "2 days". */
export function durationLabel(minutes: number): string {
	if (minutes % (24 * 60) === 0) {
		const d = minutes / (24 * 60);
		return `${d} ${d === 1 ? 'day' : 'days'}`;
	}
	if (minutes >= 60) return `${Math.floor(minutes / 60)} h` + (minutes % 60 !== 0 ? ` ${minutes % 60} min` : '');
	return `${minutes} min`;
}

/** How "~" writes it: "15m", "1h", "1h30". */
export function durationToken(minutes: number): string {
	if (minutes < 60) return `${minutes}m`;
	if (minutes % 60 === 0) return `${minutes / 60}h`;
	return `${Math.floor(minutes / 60)}h${String(minutes % 60).padStart(2, '0')}`;
}

/** The usual durations, offered after "~": the ones that start with what is typed. */
export function durationSuggestions(typed: string): number[] {
	return [15, 30, 60, 120].filter((m) => typed === '' || durationToken(m).toLowerCase().startsWith(typed.toLowerCase()));
}
