import { NOTE_PREVIEW_CHARS, type NoteHeader } from '$lib/data/notes/Note';
import { bookmarkNotes, readBookmark, type BookmarkPreview } from './bookmarks';
import { calloutTitle, quoteLine } from './callouts';
import { closingFence, parseBlocks, type Block, type BlockKind, type ColumnAlign } from './markdownBlocks';
import { inlineSegments, type References, type Seg } from './markdownInline';
import { isTagLine } from './NoteLanguage';
import { noteReferences } from './markdownBlocks';

/** A block ready to draw: its line's pieces already read (in the worker, for a long note). */
export interface DrawnBlock {
	kind: BlockKind;
	line: number;
	level: number;
	done: boolean;
	marker: string;
	imageWidth?: number;
	segs: Seg[];
	/** A quote's or callout's lines, each read; a code block's or formula's text as it is. */
	lines?: Seg[][];
	raw?: string;
	table?: { header: Seg[][]; rows: Seg[][][]; aligns: ColumnAlign[] };
	callout?: { kind: string; title: string; fold: '+' | '-' | null };
	/** A callout's title, read: the one written, or its kind's name. */
	title?: Seg[];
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
	if (b.imageWidth) out.imageWidth = b.imageWidth;
	// a task: its id, and the title its line keeps for where the task isn't
	if (b.kind === 'Task') {
		out.marker = b.task ?? '';
		out.raw = b.text;
	}
	if (b.kind === 'Quote') out.lines = b.text === '' ? [] : b.text.split('\n').map((l) => inlineSegments(quoteLine(l), refs));
	if (b.callout) {
		out.callout = b.callout;
		out.title = inlineSegments(calloutTitle(b.callout), refs);
	}
	if (b.table) {
		out.table = {
			header: b.table.header.map((c) => inlineSegments(c, refs)),
			rows: b.table.rows.map((r) => r.map((c) => inlineSegments(c, refs))),
			aligns: b.table.aligns
		};
	}
	return out;
}

/**
 * A note's text read into blocks: what the markdown worker sends for a long note. Plain blocks are cheap to send
 * and to receive; the page draws a block's pieces (its styles, links, tags) only when the block comes into view. A
 * block of very long text comes drawn already, so even that never weighs on the page.
 */
export interface ParsedNote {
	blocks: ParsedBlock[];
	links: [string, string][];
	footnotes: [string, number][];
}

export type ParsedBlock = Block & { drawn?: DrawnBlock };

/** Beyond this many characters a block's pieces are read in the worker too. */
const LONG_BLOCK = 2000;

export function parseNote(body: string): ParsedNote {
	const refs = noteReferences(body);
	const blocks: ParsedBlock[] = parseBlocks(body).map((b) => (b.text.length > LONG_BLOCK ? { ...b, drawn: draw(b, refs) } : b));
	return { blocks, links: [...refs.links], footnotes: [...refs.footnotes] };
}

/**
 * The start of a long text, read at once for the first screen while the worker reads the rest: up to [chars], cut
 * at the end of a line. The worker's blocks then take their place, with the same line numbers.
 */
export function parseHead(body: string, chars = 2000): ParsedNote {
	if (body.length <= chars) return parseNote(body);
	const cut = body.lastIndexOf('\n', chars);
	return parseNote(body.slice(0, cut > 0 ? cut : chars));
}

export function referencesOf(p: ParsedNote): References {
	return { links: new Map(p.links), footnotes: new Map(p.footnotes) };
}

const drawnBlocks = new WeakMap<Block, DrawnBlock>();

/** A block's pieces, read the first time it is drawn and kept with it. */
export function drawBlock(b: ParsedBlock, refs: References): DrawnBlock {
	if (b.drawn) return b.drawn;
	let d = drawnBlocks.get(b);
	if (!d) {
		d = draw(b, refs);
		drawnBlocks.set(b, d);
	}
	return d;
}

/** The first lines of a note, for its card: only the start of the text is read, however long it is. */
export interface CardPreview {
	blocks: DrawnBlock[];
	bookmark: BookmarkPreview | null;
	tags: string[];
}

/** A header carries one character more than this: the card knows when the text goes on. */
const CARD_CHARS = NOTE_PREVIEW_CHARS - 1;
const CARD_BLOCKS = 6;

/**
 * The cards already read, by header: a header is a new object only when its note changes, so a card drawn again (the
 * list coming back from a note, a row scrolled into view) doesn't read its text again.
 */
const cards = new WeakMap<NoteHeader, CardPreview>();

export function cardPreview(note: NoteHeader): CardPreview {
	let card = cards.get(note);
	if (!card) {
		card = readCard(note);
		cards.set(note, card);
	}
	return card;
}

function readCard(note: NoteHeader): CardPreview {
	const bookmark = note.type === 'bookmark' ? readBookmark(note.preview) : null;
	const text = bookmark ? bookmarkNotes(note.preview) : note.preview;
	let head = text.length > CARD_CHARS ? text.slice(0, CARD_CHARS) : text;
	if (head.length < text.length && head.includes('\n')) head = head.slice(0, head.lastIndexOf('\n'));
	const lines = head.split('\n');
	// a code block the cut goes through is code here too; half a diagram isn't one to draw, and says no language
	const fence = head.length < text.length ? closingFence(head) : null;
	const read = parseBlocks(fence ? `${head}\n${fence}` : head);
	if (fence) read[read.length - 1].marker = '';
	const blocks = read
		// no title over the text (since the phone's 0.20): its first heading leads, as it is written
		.filter((b) => !(b.kind === 'Paragraph' && isTagLine(lines[b.line] ?? '')))
		.slice(0, CARD_BLOCKS)
		.map((b) => draw(b, { links: new Map(), footnotes: new Map() }));
	return { blocks, bookmark, tags: note.tags };
}
