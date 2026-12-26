import { dayOfMoment, isoDate, isoDateTime, type LocalDateTime } from '$lib/logic/time';

/** The dates a note takes after "@", by name, as on the phone (ui/NoteShortcuts.kt, logic/notes/TemplateDates.kt). */
export const DATE_SHORTCUTS = ['date', 'datetime'] as const;
export type DateShortcut = (typeof DATE_SHORTCUTS)[number];

/** How a note writes a day ("2026-11-05") or a day and a time ("2026-11-05 14:30"), as "@date" and "@datetime" do. */
export function noteDate(shortcut: DateShortcut, now: LocalDateTime): string {
	return shortcut === 'date' ? isoDate(dayOfMoment(now)) : isoDateTime(now).replace('T', ' ');
}

// "@" and what follows it, at the cursor, at the start of a line or after a space
const SHORTCUT_TOKEN = /(?:^|(?<=\s))@([\p{L}\p{N}_-]*)$/u;

/**
 * The dates for what is written before the cursor on its line ([before]): "@" and the start of a name. [start] is
 * where the "@" is in [before]; null when the cursor isn't after one, or no date has that name.
 */
export function dateShortcuts(before: string): { start: number; choices: DateShortcut[] } | null {
	const m = SHORTCUT_TOKEN.exec(before);
	if (!m) return null;
	const choices = DATE_SHORTCUTS.filter((d) => d.startsWith(m[1].toLowerCase()));
	return choices.length === 0 ? null : { start: m.index, choices };
}
