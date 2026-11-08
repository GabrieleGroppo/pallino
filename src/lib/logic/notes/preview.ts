import type { Note } from '$lib/data/notes/Note';
import { bookmarkNotes, readBookmark, type BookmarkPreview } from './bookmarks';
import { parseBlocks, type Block, type BlockKind, type ColumnAlign } from './markdownBlocks';
import { inlineSegments, type References, type Seg } from './markdownInline';
import { isTagLine, titleHeadingLine } from './NoteLanguage';
import { noteReferences } from './markdownBlocks';

/** A block ready to draw: its line's pieces already read (in the worker, for a long note). */
export interface DrawnBlock {
	kind: BlockKind;
	line: number;
	level: number;
	done: boolean;
	marker: string;
	segs: Seg[];
	/** A quote's or callout's lines, each read; a code block's or formula's text as it is. */
	lines?: Seg[][];
	raw?: string;
	table?: { header: Seg[][]; rows: Seg[][][]; aligns: ColumnAlign[] };
	callout?: { kind: string; title: string; fold: '+' | '-' | null };
}

function draw(b: Block, refs: References): DrawnBlock {
	const out: DrawnBlock = {
		kind: b.kind,
		line: b.line,
		level: b.level ?? 0,
		done: b.done ?? false,
		marker: b.marker ?? '',
		segs: b.kind === 'Code' || b.kind === 'Math' || b.kind === 'Table' || b.kind === 'Quote' ? [] : inlineSegments(b.text, refs)
	};
	if (b.kind === 'Code' || b.kind === 'Math') out.raw = b.text;
	if (b.kind === 'Quote') out.lines = b.text === '' ? [] : b.text.split('\n').map((l) => inlineSegments(l, refs));
	if (b.callout) out.callout = b.callout;
	if (b.table) {
		out.table = {
			header: b.table.header.map((c) => inlineSegments(c, refs)),
			rows: b.table.rows.map((r) => r.map((c) => inlineSegments(c, refs))),
			aligns: b.table.aligns
		};
	}
	return out;
}

/** Every block of [body], read for drawing (what the markdown worker does for long notes). */
export function drawBlocks(body: string, skipLine: number | null = null): DrawnBlock[] {
	const refs = noteReferences(body);
	return parseBlocks(body)
		.filter((b) => b.line !== skipLine)
		.map((b) => draw(b, refs));
}

/** The first lines of a note, for its card: only the start of the text is read, however long it is. */
export interface CardPreview {
	blocks: DrawnBlock[];
	bookmark: BookmarkPreview | null;
	tags: string[];
}

const CARD_CHARS = 700;
const CARD_BLOCKS = 6;

export function cardPreview(note: Note): CardPreview {
	const bookmark = note.type === 'bookmark' ? readBookmark(note.body) : null;
	const text = bookmark ? bookmarkNotes(note.body) : note.body;
	let head = text.length > CARD_CHARS ? text.slice(0, CARD_CHARS) : text;
	if (head.length < text.length && head.includes('\n')) head = head.slice(0, head.lastIndexOf('\n'));
	const skip = bookmark ? null : titleHeadingLine({ ...note, body: head });
	const lines = head.split('\n');
	const blocks = parseBlocks(head)
		.filter((b) => b.line !== skip && !(b.kind === 'Paragraph' && isTagLine(lines[b.line] ?? '')))
		.slice(0, CARD_BLOCKS)
		.map((b) => draw(b, { links: new Map(), footnotes: new Map() }));
	return { blocks, bookmark, tags: note.tags };
}
