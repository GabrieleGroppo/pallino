import { partsOf, type LocalDate } from '$lib/logic/time';
import { cap, dayOffset } from './words';

/*
 * The words of the task language the screens need around what the shared core reads (core/dist, logic/core): the
 * names of priorities, how a project is written after &, the token being typed at the cursor, and the day and time
 * words Add writes back. The reading itself is the core's (TaskCore.parse).
 */

const PRIO_NAMES: Record<number, string> = { 1: 'Urgent', 2: 'High', 3: 'Medium', 4: 'None' };

/** "&project": not inside a word ("R&D"), and not an HTML entity ("&amp;"). */
export const PROJECT_RE = '(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)';

const re = (source: string, flags = '') => new RegExp(source, 'u' + flags);

/** What a stretch of a task's text is read as (TaskMark.kt): Add shows each in its colour as it is typed. */
export type TaskMark = 'Day' | 'Time' | 'Priority' | 'Tag' | 'Project' | 'Person' | 'Duration' | 'Deadline' | 'Reminder' | 'Repeat';

export { dayOffset };

/** 1 → "!!!", 2 → "!!", 3 → "!", 4 (none) → "". */
export function prioMarks(p: number): string {
	return p >= 1 && p <= 3 ? '!'.repeat(4 - p) : '';
}

/** "!!! Urgent", or "No priority". */
export function prioLabel(p: number): string {
	return p >= 1 && p <= 3 ? `${prioMarks(p)} ${PRIO_NAMES[p]}` : 'No priority';
}

/** "Charity dinner", "&charity-dinner" and "CharityDinner" are the same project. */
export function projectKey(name: string): string {
	return name.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
}

/** "Charity dinner" → "Charity-dinner", to write after &. */
export function projectSlug(name: string): string {
	return name.trim().replace(/\s+/gu, '-');
}

/** A project name from what was typed after &: "charity-dinner" → "Charity dinner". */
export function projectNameFrom(token: string): string {
	return cap(token.replace(/[-_]/g, ' ').trim());
}

/** An & word being typed right before the cursor: what follows & so far, or null. */
export function projectTokenAtCursor(text: string, cursor: number): string | null {
	return re('(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}_-]*)$').exec(text.slice(0, Math.max(0, Math.min(cursor, text.length))))?.[1] ?? null;
}

/** An @ word being typed right before the cursor: what follows @ so far, or null. */
export function personTokenAtCursor(text: string, cursor: number): string | null {
	return re('(?<!\\S)@([\\p{L}\\p{N}_]*)$').exec(text.slice(0, Math.max(0, Math.min(cursor, text.length))))?.[1] ?? null;
}

/** The word to write for [day]: "today", "tomorrow", or "5/12", which [dayOffset] reads back. */
export function dateWordFor(day: LocalDate, today: LocalDate): string {
	if (day === today) return 'today';
	if (day === today + 1) return 'tomorrow';
	const { year, month, dayOfMonth } = partsOf(day);
	const short = `${dayOfMonth}/${month}`;
	return today + dayOffset(short, today) === day ? short : `${short}/${year}`;
}

/** "5pm" → "5:00 PM", "17:30" → "5:30 PM". */
export function formatTime(raw: string): string {
	const m = /^(\d{1,2})(?::(\d{2}))?\s?(am|pm)?$/u.exec(raw.trim().toLowerCase());
	if (!m) return raw;
	let h = Number(m[1]);
	const min = m[2] || '00';
	const suffix = m[3] || (h >= 12 ? 'pm' : 'am');
	if (h > 12) h -= 12;
	if (h === 0) h = 12;
	return `${h}:${min} ${suffix.toUpperCase()}`;
}

