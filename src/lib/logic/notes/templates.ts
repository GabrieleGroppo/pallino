import { dayOfMoment, isoDate, isoDateTime, type LocalDateTime } from '$lib/logic/time';

/*
 * Templates, as on the phone: logic/notes/TemplateDates.kt, the shortcuts of ui/NoteShortcuts.kt and insertBlock of
 * logic/notes/NoteInserts.kt. A template is a note of its own kind whose text is copied into a new note ("Use
 * template") or put where one writes, by "@" and its title ("@weekly-review").
 */

/** The dates a note takes after "@", by name; no template can have these names. */
export const NOTE_DATE_SHORTCUTS = ['date', 'datetime'] as const;
export type DateShortcut = (typeof NOTE_DATE_SHORTCUTS)[number];

/** How a note writes a day ("2026-11-05") or a day and a time ("2026-11-05 14:30"), as "@date" and "@datetime" do. */
export function noteDate(shortcut: DateShortcut, now: LocalDateTime): string {
	return shortcut === 'date' ? isoDate(dayOfMoment(now)) : isoDateTime(now).replace('T', ' ');
}

// "@date" and "@datetime" as words of their own: not "@dates", "@date-night" or "x@date"
const DATE_SHORTCUT_WRITTEN = /(?<![\p{L}\p{N}_@-])@(datetime|date)(?![\p{L}\p{N}_-])/giu;

/**
 * A template's [text] as a note takes it at [now]: every "@date" and "@datetime" written in it becomes that day, or
 * that day and time, as if the shortcut had been picked while writing.
 */
export function fillTemplateDates(text: string, now: LocalDateTime): string {
	return text.replace(DATE_SHORTCUT_WRITTEN, (_m, name: string) => noteDate(name.toLowerCase() as DateShortcut, now));
}

/** A template's title as its shortcut: "Weekly review" is "@weekly-review". */
export function templateShortcut(title: string): string {
	return title
		.trim()
		.toLowerCase()
		.replace(/[^\p{L}\p{N}_-]+/gu, '-')
		.replace(/^-+|-+$/g, '');
}

// "@" and what follows it, at the cursor, at the start of a line or after a space
const SHORTCUT_TOKEN = /(?:^|(?<=\s))@([\p{L}\p{N}_-]*)$/u;

/** What a template offers to the shortcuts: its title, its space, and whether it has a text to put. */
export interface TemplateChoice {
	id: string;
	title: string;
	space: string;
	hasText: boolean;
}

/** A shortcut that can be picked: what it shows, and either the text it puts or the template whose text it puts. */
export type ShortcutChoice = { label: string; date: DateShortcut } | { label: string; template: string };

/**
 * The shortcuts for what is written before the cursor on its line ([before]): "@" and the start of a name. [start] is
 * where the "@" is in [before]; null when the cursor isn't after one, or nothing has that name.
 */
export function noteShortcuts(before: string, templates: TemplateChoice[], spaceName: (space: string) => string | undefined): { start: number; choices: ShortcutChoice[] } | null {
	const m = SHORTCUT_TOKEN.exec(before);
	if (!m) return null;
	const part = m[1].toLowerCase();
	const choices: ShortcutChoice[] = NOTE_DATE_SHORTCUTS.filter((d) => d.startsWith(part)).map((d) => ({ label: `@${d}`, date: d }));
	const named = templates
		.filter((t) => t.hasText)
		.map((t) => [templateShortcut(t.title), t] as const)
		.filter(([name]) => name !== '' && !(NOTE_DATE_SHORTCUTS as readonly string[]).includes(name) && name.startsWith(part));
	for (const [name, t] of named) {
		// two of the same name say which space they are in
		const where = named.filter(([other]) => other === name).length > 1 ? spaceName(t.space) : undefined;
		choices.push({ label: `@${name} · ${t.title}${where ? ` · ${where}` : ''}`, template: t.id });
	}
	return choices.length === 0 ? null : { start: m.index, choices };
}

/** [block] (a template's Markdown) in place of [start]..[end] of [text], on a line of its own after some text. */
export function insertBlock(text: string, start: number, end: number, block: string): { text: string; cursor: number } {
	const s = Math.max(0, Math.min(start, text.length));
	const e = Math.max(s, Math.min(end, text.length));
	const insert = s > 0 && text[s - 1] !== '\n' ? `\n${block}` : block;
	return { text: text.slice(0, s) + insert + text.slice(e), cursor: s + insert.length };
}
