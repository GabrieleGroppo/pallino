import { NOTE_PREVIEW_CHARS, type NoteHeader } from '$lib/data/notes/Note';
import { closingFence, noteReferences, parseBlocks, type Block, type BlockKind } from './markdownBlocks';
import { inlineSegments, NO_REFERENCES, type References, type Seg } from './markdownInline';
import { isTagLine } from './NoteLanguage';

/** A block ready to draw: its line's pieces already read. */
export interface DrawnBlock {
	kind: BlockKind;
	line: number;
	level: number;
	done: boolean;
	marker: string;
	imageWidth?: number;
	/** A quote right under another, at another depth. */
	joined?: boolean;
	segs: Seg[];
	/** A quote's lines, each read. */
	lines?: Seg[][];
	/** A code block's text as it is; the title a task's line keeps. */
	raw?: string;
}

function draw(b: Block, refs: References): DrawnBlock {
	const out: DrawnBlock = {
		kind: b.kind,
		line: b.line,
		level: b.level ?? 0,
		done: b.done ?? false,
		marker: b.marker ?? '',
		segs: b.kind === 'Code' || b.kind === 'Quote' ? [] : inlineSegments(b.text, refs)
	};
	if (b.kind === 'Code') out.raw = b.text;
	if (b.imageWidth) out.imageWidth = b.imageWidth;
	if (b.joined) out.joined = true;
	// a task: its id, and the title its line keeps for where the task isn't
	if (b.kind === 'Task') {
		out.marker = b.task ?? '';
		out.raw = b.text;
	}
	if (b.kind === 'Quote') out.lines = b.text.split('\n').map((l) => inlineSegments(l, refs));
	return out;
}

/** The blocks of a note's whole text, ready to draw: what is printed. */
export function drawnNote(body: string): DrawnBlock[] {
	const refs = noteReferences(body);
	return parseBlocks(body).map((b) => draw(b, refs));
}

/** The first lines of a note, for its card: only the start of the text is read, however long it is. */
export interface CardPreview {
	blocks: DrawnBlock[];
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
	const text = note.preview;
	let head = text.length > CARD_CHARS ? text.slice(0, CARD_CHARS) : text;
	if (head.length < text.length && head.includes('\n')) head = head.slice(0, head.lastIndexOf('\n'));
	const lines = head.split('\n');
	// a code block the cut goes through is code here too
	const fence = head.length < text.length ? closingFence(head) : null;
	const read = parseBlocks(fence ? `${head}\n${fence}` : head);
	const blocks = read
		// no title over the text (since the phone's 0.20): its first heading leads, as it is written
		.filter((b) => !(b.kind === 'Paragraph' && isTagLine(lines[b.line] ?? '')))
		.slice(0, CARD_BLOCKS)
		.map((b) => draw(b, NO_REFERENCES));
	return { blocks, tags: note.tags };
}
