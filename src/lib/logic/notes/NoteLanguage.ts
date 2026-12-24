import { capTags } from '$lib/data/tasks/Task';
import type { Note } from '$lib/data/notes/Note';
import { PROJECT_RE } from '$lib/logic/tasks/TaskLanguage';
import { parseBlocks, proseLines, replaceInProse, type Block, type BlockKind } from './markdownBlocks';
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
 * stays as it was, and so does one [apart] from the text: a project the note is in too (noteProjects.ts).
 */
export function writtenTags(had: string[], title: string, body: string, apart: (tag: string) => boolean = () => false): string[] {
	const written = noteTags(`${title} ${body}`);
	const keys = new Set(written.map((t) => t.toLowerCase()));
	return capTags([...had.filter((t) => !tagWordRe.test(t) || keys.has(t.toLowerCase()) || apart(t)), ...written]);
}

/**
 * [note] with its tags written in it, where they are read and changed. Older versions took the #tags out of the text
 * and kept them apart: the ones its title and text don't mention go back, on a last line of its text, but those that
 * stay [apart] from it.
 */
export function withTagsWritten<N extends Pick<Note, 'title' | 'body' | 'tags'>>(note: N, apart: (tag: string) => boolean = () => false): N {
	const written = new Set(noteTags(`${note.title} ${note.body}`).map((t) => t.toLowerCase()));
	const missing = note.tags.filter((t) => tagWordRe.test(t) && !written.has(t.toLowerCase()) && !apart(t));
	if (missing.length === 0) return note;
	const line = missing.map((t) => `#${t}`).join(' ');
	return { ...note, body: note.body.trim() === '' ? line : `${note.body.trimEnd()}\n\n${line}` };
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

/** The title a note takes when none is written: the first line of its text (a template's too). */
export function autoTitle(body: string): string {
	// asked again and again for the same text (each screen that shows the note, each change): read once
	const known = titleCache.get(body);
	if (known !== undefined) return known;
	const title = noteTitleFrom(body);
	if (titleCache.size >= 64) titleCache.delete(titleCache.keys().next().value!);
	titleCache.set(body, title);
	return title;
}

const titleCache = new Map<string, string>();

/**
 * The title of an "# H1" on the note's first non-empty line, or null when the note doesn't start with an H1.
 * While a note starts with an H1, its title always matches that heading.
 */
export function leadingH1Title(body: string): string | null {
	// asked at every key: the rest of the note isn't looked at
	const at = body.search(/\S/);
	if (at < 0) return null;
	const end = body.indexOf('\n', at);
	const firstLine = body.slice(body.lastIndexOf('\n', at) + 1, end < 0 ? undefined : end);
	if (!/^ {0,3}#\s+\S/.test(firstLine)) return null;
	const blocks = parseBlocks(stripProjects(stripTags(firstLine)));
	const first = blocks[0];
	if (first?.kind !== 'H1') return null;
	const w = trimEndChars(plainText(first.text).replace(/\s+/gu, ' '), TITLE_TRIM);
	return w.trim() === '' ? null : w;
}

/**
 * The title a note named [title], with the text [before], takes as its text becomes [body]: the leading H1 of [body],
 * unless the note was renamed away from the H1 it had (a name chosen over the heading stays); null when [body] starts
 * with no H1, or the name stays.
 */
export function followedH1(title: string, before: string, body: string): string | null {
	const h1 = leadingH1Title(body);
	if (h1 == null) return null;
	const was = leadingH1Title(before);
	return was == null || title.trim() === was ? h1 : null;
}

/** Whether [note]'s title is the one its text gives it: such a title follows the text. */
export function hasAutoTitle(note: Pick<Note, 'title' | 'body'>): boolean {
	return note.title === autoTitle(note.body);
}

/**
 * The line of the "# heading" the title is taken from, or null: shown as the title, the note's page and card don't
 * show it again under it.
 */
export function titleHeadingLine(note: Pick<Note, 'title' | 'body'>): number | null {
	if (!hasAutoTitle(note)) return null;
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
 * The tags a note is listed under: its own, and the #tags written in it (Note.filterTags on Android). A note settled
 * here has them all among its own; one from a backup may not yet, and gets them when it is restored.
 */
export function filterTags(note: Pick<Note, 'title' | 'body' | 'tags'>): string[] {
	const seen = new Set<string>();
	return [...note.tags, ...noteTags(`${note.title} ${note.body}`)].filter((t) => {
		const k = t.toLowerCase();
		if (seen.has(k)) return false;
		seen.add(k);
		return true;
	});
}
