import { capTags } from '$lib/data/tasks/Task';
import type { Note, NoteType } from '$lib/data/notes/Note';
import { PROJECT_RE } from '$lib/logic/tasks/TaskLanguage';
import { bookmarkNotes, readBookmark } from './bookmarks';
import { parseBlocks, proseLines, replaceInProse, numberedLineRe, todoLineRe, type Block, type BlockKind } from './markdownBlocks';
import { inlinePlainText } from './markdownInline';

/* Port of logic/NoteLanguage.kt and logic/notes/NoteTitle.kt (the parts the computer uses). */

/** A #tag: letters, digits, "_" and "-" after a "#" that doesn't follow a word, a "#", "&" or "/". */
const TAG = '(?<![\\w#&/])#[\\p{L}\\p{N}_-]+';
const tagRe = new RegExp(TAG, 'gu');
const tagOnlyLineRe = new RegExp(`^\\s*(${TAG}\\s*)+$`, 'u');

/** Plain text of a line for a title: no Markdown marks, a link's words. */
export function plainText(s: string): string {
	return inlinePlainText(s).trim();
}

/** "#thesis #research" → [thesis, research]; "# Heading" is not a tag. */
export function noteTags(text: string): string[] {
	const seen = new Set<string>();
	const out: string[] = [];
	for (const m of proseLines(text, '#').join('\n').matchAll(tagRe)) {
		const t = m[0].slice(1);
		const k = t.toLowerCase();
		if (!seen.has(k)) {
			seen.add(k);
			out.push(t);
		}
	}
	return out;
}

const tagWordRe = /^[\p{L}\p{N}_-]+$/u;

/**
 * A note's tags are the #tags written in its title and text: the ones it [had] that are still written keep their
 * place, then the others in the order they are written, while there is room. A tag that can't be written as a #tag
 * stays as it was.
 */
export function writtenTags(had: string[], title: string, body: string): string[] {
	const written = noteTags(`${title} ${body}`);
	const keys = new Set(written.map((t) => t.toLowerCase()));
	return capTags([...had.filter((t) => !tagWordRe.test(t) || keys.has(t.toLowerCase())), ...written]);
}

/** The first &project written in a note ("&thesis"), as typed. */
export function noteProjectToken(text: string): string | null {
	return new RegExp(PROJECT_RE, 'u').exec(proseLines(text, '&').join('\n'))?.[1] ?? null;
}

function tidy(line: string): string {
	const indent = /^[ \t]*/.exec(line)![0];
	return indent + line.slice(indent.length).replace(/[ \t]{2,}/g, ' ').trimEnd();
}

/** The text with its &project words taken out, once the note has moved into the project. */
export function stripProjects(text: string): string {
	const was = text.split('\n');
	const now = replaceInProse(text, new RegExp(PROJECT_RE, 'gu'), () => '').split('\n');
	return was
		.map((w, i) => (now[i] === w ? w : tidy(now[i])))
		.join('\n')
		.trim();
}

/** A line made only of tags, which cards show as chips instead of text. */
export function isTagLine(line: string): boolean {
	return tagOnlyLineRe.test(line);
}

const emptyItemRe = /^\s*[-*+]( \[[ xX]\])?\s*$/u;

/** The text with its #tags taken out, for a title taken from it. */
export function stripTags(text: string): string {
	const was = text.split('\n');
	const without = replaceInProse(text, tagRe, () => '').split('\n');
	const out: string[] = [];
	was.forEach((l, i) => {
		if (isTagLine(l)) return;
		const s = tidy(without[i]);
		if (s !== l.trimEnd() && emptyItemRe.test(s)) return;
		out.push(s);
	});
	return out.join('\n').replace(/\n{3,}/g, '\n\n').trim();
}

export { noteStats, type NoteStats } from './noteStats';

/** Flips "- [ ]" ↔ "- [x]" on one line of the body. */
export function toggleTodoLine(body: string, line: number): string {
	const ls = body.split('\n');
	if (line < 0 || line >= ls.length) return body;
	const m = /\[( |x|X)\]/u.exec(ls[line]);
	if (!m) return body;
	ls[line] = ls[line].slice(0, m.index) + (m[1] === ' ' ? '[x]' : '[ ]') + ls[line].slice(m.index + 3);
	return ls.join('\n');
}

/** How long a title taken from the note's text can be. */
export const TITLE_CHARS = 25;
const TITLE_TRIM = ',;:.- ';

function trimEndChars(s: string, chars: string): string {
	let e = s.length;
	while (e > 0 && chars.includes(s[e - 1])) e--;
	return s.slice(0, e);
}

/** [s] as it is if it fits in [TITLE_CHARS]; otherwise up to the last word that fits, and "…". */
export function shortTitle(s: string): string {
	if (s.length <= TITLE_CHARS) return s;
	const space = s.lastIndexOf(' ', TITLE_CHARS);
	const head = space > 0 ? s.slice(0, space) : s.slice(0, TITLE_CHARS);
	return trimEndChars(head, TITLE_TRIM) + '…';
}

const NOT_TITLES = new Set<BlockKind>(['Code', 'Math', 'Table', 'Footnote']);

/**
 * Where a long note's title comes from: the line of its first "# heading" outside code blocks, or else its first
 * words. A title never depends on what comes after, so a note of 150 KB, or a line of 50 KB, costs what its start
 * costs, at every key.
 */
interface TitleRegion {
	/** The first heading's line, and its number; null without one at the start. */
	heading: string | null;
	line: number | null;
	/** The start of the text, for a title from the first words. */
	head: string;
}

/** How far into a long note its title's heading is looked for (Android reads it all; a heading this far down is rare). */
const REGION_LINES = 2000;
/** How much of a long text without a heading gives its first words: more than a title ever takes. */
const HEAD_CHARS = 1500;

function titleRegion(body: string): TitleRegion {
	const lines = body.split('\n', REGION_LINES);
	let fence: string | null = null;
	for (let i = 0; i < lines.length; i++) {
		const l = lines[i];
		const f = /^[ \t]*(`{3,}|~{3,})/.exec(l);
		if (f) {
			if (fence == null) fence = f[1];
			else if (l.trim().startsWith(fence)) fence = null;
			continue;
		}
		if (fence == null && /^ {0,3}#\s+\S/.test(l)) return { heading: l.slice(0, HEAD_CHARS), line: i, head: '' };
	}
	const head = body.length <= 20_000 ? body : lines.slice(0, 200).join('\n').slice(0, HEAD_CHARS);
	return { heading: null, line: null, head };
}

function titleFromText(text: string): string {
	const blocks = parseBlocks(stripProjects(stripTags(text))).filter((b) => !NOT_TITLES.has(b.kind));
	const words = (b: Block) => {
		const w = trimEndChars(plainText(b.text).replace(/\s+/gu, ' '), TITLE_TRIM);
		return w.trim() === '' ? null : w;
	};
	for (const b of blocks) if (b.kind === 'H1') {
		const w = words(b);
		if (w) return w;
	}
	for (const b of blocks) {
		const w = words(b);
		if (w) return shortTitle(w);
	}
	return 'New note';
}

/**
 * A title for a note whose title was left empty: its first "# heading", whole; without one, its first line
 * shortened. Either without Markdown, #tags or &project; "New note" when there is no text.
 */
export function noteTitleFrom(body: string): string {
	if (body.length <= 4000) return titleFromText(body);
	const r = titleRegion(body);
	if (r.heading != null) {
		const t = titleFromText(r.heading);
		// a heading of only #tags gives no title: the start of the text does
		if (t !== 'New note') return t;
		return titleFromText(body.split('\n', 200).join('\n').slice(0, HEAD_CHARS));
	}
	return titleFromText(r.head);
}

// ---------- lists ----------

/** A list's items are all ticks ("- [ ] milk"), all dots ("- milk") or all numbered ("1. milk"). */
export type ListStyle = 'Checks' | 'Bullets' | 'Numbers';

export const LIST_STYLES: ListStyle[] = ['Checks', 'Bullets', 'Numbers'];

export interface ListItem {
	text: string;
	done: boolean;
	level: number;
}

/** A list's style, read from its text: ticks if any item has one, and for an empty list; numbers if its first has one. */
export function listStyle(body: string): ListStyle {
	if (body.trim() === '') return 'Checks';
	const lines = body.split('\n');
	if (lines.some((l) => todoLineRe.test(l))) return 'Checks';
	const first = lines.find((l) => l.trim() !== '');
	return first != null && numberedLineRe.test(first) ? 'Numbers' : 'Bullets';
}

/** A list's text as items: every line is one, without its Markdown mark; the first can't be indented. */
export function listItems(body: string): ListItem[] {
	return parseBlocks(body, true).map((b, i) => ({ text: b.text.trim(), done: b.done ?? false, level: i === 0 ? 0 : (b.level ?? 0) }));
}

/**
 * Items back to the list's text, in its [style]: "- [ ] milk", "- milk" or "1. milk", two spaces before an indented
 * one (three under a number, as Markdown has it).
 */
export function listBody(items: ListItem[], style: ListStyle): string {
	const kept = items.filter((it) => it.text.trim() !== '');
	const levels = kept.map((it, i) => (i === 0 ? 0 : Math.min(1, Math.max(0, it.level))));
	const numbers = listNumbers(levels);
	return kept
		.map((it, i) => {
			const mark =
				style === 'Checks' ? '  '.repeat(levels[i]) + `- [${it.done ? 'x' : ' '}] ` : style === 'Bullets' ? '  '.repeat(levels[i]) + '- ' : '   '.repeat(levels[i]) + `${numbers[i]}. `;
			return mark + it.text.trim();
		})
		.join('\n');
}

/** The number each item of a numbered list shows, by its level: 1, 2, 3… and again from 1 under each item. */
export function listNumbers(levels: number[]): number[] {
	let top = 0;
	let under = 0;
	return levels.map((level) => {
		if (level === 0) {
			under = 0;
			return ++top;
		}
		return ++under;
	});
}

/** [body] written again in [style]: the same items, with their ticks kept when the style has them. */
export function restyleList(body: string, style: ListStyle): string {
	return listBody(listItems(body), style);
}

function groups(items: ListItem[]): ListItem[][] {
	const out: ListItem[][] = [];
	for (const it of items) {
		if (it.level === 0 || out.length === 0) out.push([it]);
		else out[out.length - 1].push(it);
	}
	return out;
}

/** A list with its ticked items at the bottom, each in the order it had. */
export function sinkDone(body: string): string {
	const sorted = groups(listItems(body))
		.map((g) => [g[0], ...g.slice(1).filter((x) => !x.done), ...g.slice(1).filter((x) => x.done)])
		.sort((a, b) => Number(a[0].done) - Number(b[0].done));
	return listBody(sorted.flat(), listStyle(body));
}

/** A title for a list left without one: its top items, separated by commas, shortened like any title. */
export function listTitleFrom(body: string): string {
	const names = listItems(stripProjects(stripTags(body)))
		.filter((i) => i.level === 0)
		.map((i) => plainText(i.text))
		.filter((t) => t.trim() !== '');
	return names.length === 0 ? 'New list' : shortTitle(names.join(', '));
}

/** The title a note takes when none is written: a list's items, a bookmark's page, or the first line of a text. */
export function autoTitle(type: NoteType, body: string): string {
	// asked again and again for the same text (each screen that shows the note, each change): read once
	const cache = titleCache[type];
	const known = cache.get(body);
	if (known !== undefined) return known;
	const title = type === 'list' ? listTitleFrom(body) : type === 'bookmark' ? (readBookmark(body)?.title ?? 'New bookmark') : noteTitleFrom(body);
	if (cache.size >= 64) cache.delete(cache.keys().next().value!);
	cache.set(body, title);
	return title;
}

const titleCache: Record<NoteType, Map<string, string>> = { note: new Map(), list: new Map(), template: new Map(), bookmark: new Map() };

/** Whether [note]'s title is the one its text gives it: such a title follows the text. */
export function hasAutoTitle(note: Pick<Note, 'title' | 'type' | 'body'>): boolean {
	return note.title === autoTitle(note.type, note.body);
}

/**
 * [note] as a note when it is a list (type list, made when Notes had lists of their own; NoteTitle.kt listAsNote): its
 * items as they are, under its title as a "# heading", which the note's name then follows. A title taken from the
 * items adds no heading: the name is taken from the text, as any note's. Anything else is left as it is.
 */
export function listAsNote<T extends Pick<Note, 'title' | 'type' | 'body'>>(note: T): T {
	if (note.type !== 'list') return note;
	const title = note.title.trim();
	const heading = title !== '' && !hasAutoTitle(note);
	const body = heading ? [`# ${title}`, note.body.replace(/^\n+|\n+$/g, '')].filter((s) => s.trim() !== '').join('\n\n') : note.body;
	return { ...note, type: 'note', body, title: autoTitle('note', body) };
}

/**
 * The line of the "# heading" the title is taken from, or null: shown as the title, the note's page and card don't
 * show it again under it.
 */
export function titleHeadingLine(note: Pick<Note, 'title' | 'type' | 'body'>): number | null {
	if (note.type === 'list' || !hasAutoTitle(note)) return null;
	if (note.body.length > 4000) {
		// only the first heading can be the one a title comes from
		const r = titleRegion(note.body);
		if (r.heading == null || r.line == null) return null;
		const h = parseBlocks(r.heading)[0];
		return h?.kind === 'H1' && noteTitleFrom('# ' + h.text) === note.title ? r.line : null;
	}
	return parseBlocks(note.body).find((b) => b.kind === 'H1' && noteTitleFrom('# ' + b.text) === note.title)?.line ?? null;
}

/**
 * Where a note's #tags and &project are written: its title and text; a bookmark's in its notes under the site's
 * paragraph, and in its title only when the user wrote one (NoteViewModel.commitNote on Android).
 */
export function writtenText(note: Pick<Note, 'title' | 'type' | 'body'>): { title: string; body: string } {
	const bookmark = note.type === 'bookmark' && readBookmark(note.body) != null;
	return {
		title: bookmark && hasAutoTitle(note) ? '' : note.title,
		body: bookmark ? bookmarkNotes(note.body) : note.body
	};
}

/**
 * The tags a note is listed under: its own, and the #tags written in it (Note.filterTags on Android). A note settled
 * here has them all among its own; one from a backup may not yet, and gets them when it is restored.
 */
export function filterTags(note: Pick<Note, 'title' | 'type' | 'body' | 'tags'>): string[] {
	const written = writtenText(note);
	const seen = new Set<string>();
	return [...note.tags, ...noteTags(`${written.title} ${written.body}`)].filter((t) => {
		const k = t.toLowerCase();
		if (seen.has(k)) return false;
		seen.add(k);
		return true;
	});
}
