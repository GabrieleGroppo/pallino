import { defaultKeymap, history, historyKeymap, isolateHistory, redo, undo } from '@codemirror/commands';
import { markdown, markdownKeymap, markdownLanguage } from '@codemirror/lang-markdown';
import { closeSearchPanel, openSearchPanel, search, searchKeymap } from '@codemirror/search';
import { Annotation, Compartment, EditorSelection, EditorState, Prec, Transaction, type Extension, type TransactionSpec } from '@codemirror/state';
import { EditorView, drawSelection, keymap, placeholder } from '@codemirror/view';
import { blockEdit, insertBlock, lineKind, linkEdit, marksAt, outOfQuote, toggleLines, toggleMark, type Block, type LineKind, type MakeBlock, type Mark, type TextEdit } from '$lib/logic/notes/format';
import { WRAP_MARKS, wrapSelection } from '$lib/logic/notes/wrapMarks';
import { emptyItemStart, isDoneLastLine } from '$lib/logic/notes/noteLists';
import { fencedLines } from '$lib/logic/notes/markdownBlocks';
import { blockLines } from '$lib/logic/notes/liveMarkdown';
import { pictureInList } from '$lib/logic/notes/pictureIndent';
import { textChanges } from '$lib/logic/notes/mergeText';
import { numberedItem, numberedList, renumbered, type NumberedItem } from '$lib/logic/notes/numberedLists';
import { editableList, indentPicture, isPictureSelection, live as liveLook, liveHandlers, type LiveHandlers } from './live';
import { moveHandle } from './moveHandle';
import type { ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
import { slashMenu, type SlashAction } from './slashMenu';
import { blockMenu, deletePicked } from './blockPick';
import { fenceAround, indentLines, lineInCode, lineInQuote, quoteAt, quoteMarks } from './indent';
import { steadyScroll } from './steady';
import { textOf } from './docText';

/*
 * The note editor: CodeMirror 6 draws only the lines in view, so a note of 150 KB types like a short one
 * (docs/WEB.md §2). Enter continues lists, to-dos and quotes, as on the phone (continueLists).
 * Loaded on demand, in its own chunk.
 */

const theme = EditorView.theme({
	'&': { color: 'inherit', backgroundColor: 'transparent', fontSize: 'var(--md-size, 17px)' },
	'&.cm-focused': { outline: 'none' },
	// as tall as the text: what is around it scrolls, the title with it (NotePane), and only the lines in view are drawn
	'.cm-scroller': { fontFamily: 'var(--note-font)', lineHeight: '1.55', overflow: 'visible' },
	// under the last line, the room of the bar that floats over the bottom of the note (NotePane, --foot)
	'.cm-content': { caretColor: 'currentColor', padding: '0 0 var(--foot, 96px)', minHeight: '60vh' },
	'.cm-cursor, .cm-dropCursor': { borderLeftColor: 'currentColor', borderLeftWidth: '2px' },
	// CodeMirror puts selections behind the text by default. A code block hides them there.
	'.cm-selectionLayer': { zIndex: '1 !important', pointerEvents: 'none' },
	'&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground, .cm-selectionBackground': {
		backgroundColor: 'rgba(77, 146, 242, 0.32) !important'
	},
	'.cm-placeholder': { color: 'inherit', opacity: '0.55' },
	// a little room between lines, as between the preview's blocks (a wrapped line keeps its own height); the lines of
	// code keep theirs, close together (live.ts)
	'.cm-line': { padding: '3px 0' },
	// Ctrl F: over the text, in the note's colours, staying in sight as the page scrolls
	'.cm-panels': { backgroundColor: 'var(--float, var(--ground, transparent))', color: 'inherit', borderRadius: '12px' },
	'.cm-panels-top': { borderBottom: '0', top: '0' },
	'.cm-panel.cm-search': { padding: '8px 36px 8px 10px', fontSize: '14px', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '6px' },
	'.cm-panel.cm-search br': { display: 'none' },
	'.cm-panel.cm-search input, .cm-panel.cm-search button': { font: 'inherit', fontSize: '13px', color: 'inherit', margin: '0' },
	'.cm-panel.cm-search .cm-textfield': {
		background: 'color-mix(in srgb, currentColor 10%, transparent)',
		border: '1px solid color-mix(in srgb, currentColor 25%, transparent)',
		borderRadius: '8px',
		padding: '4px 8px'
	},
	'.cm-panel.cm-search .cm-button': { background: 'color-mix(in srgb, currentColor 12%, transparent)', backgroundImage: 'none', border: '0', borderRadius: '8px', padding: '4px 10px' },
	'.cm-panel.cm-search label': { fontSize: '13px', display: 'inline-flex', alignItems: 'center', gap: '4px' },
	'.cm-panel.cm-search [name=close]': { color: 'inherit', fontSize: '20px', top: '6px', right: '8px' },
	'.cm-searchMatch': { backgroundColor: 'color-mix(in srgb, var(--highlight, #ffe07a) 45%, transparent)', borderRadius: '2px' },
	'.cm-searchMatch.cm-searchMatch-selected': { backgroundColor: 'var(--highlight, #ffe07a)', color: '#1b1b21' },
	// locked, what is found is only found: nothing to replace
	'&.cm-locked .cm-search [name=replace], &.cm-locked .cm-search [name=replaceAll]': { display: 'none' }
});

// Live draws a locked note itself. Only editing needs the Markdown parser and its typing commands.
// CodeMirror's readOnly facet also disables search-and-replace and undo, while explicit checklist
// actions and updates from the database can still dispatch a change.
const lock = new Compartment();
// Register Markdown commands once, below Live's block-specific keys.
const writing = markdown({ base: markdownLanguage, addKeymap: false, extensions: [{ remove: ['SetextHeading'] }] });
const lockOf = (editable: boolean): Extension => editable ? [writing, moveHandle] : [
	EditorState.readOnly.of(true), EditorView.editable.of(false), EditorView.editorAttributes.of({ class: 'cm-locked' })
];

/**
 * A mark typed over selected words goes around them (wrapMarks.ts): "*" on "word" makes "*word*", and "word" stays
 * selected, so a second "*" makes it bold. Each selection is wrapped line by line; a cursor with nothing selected
 * gets the character as usual.
 */
const wrapOnType = EditorView.inputHandler.of((view, _from, _to, text) => {
	const marks = WRAP_MARKS[text];
	const { state } = view;
	if (!marks || state.readOnly || state.selection.ranges.every((r) => r.empty)) return false;
	view.dispatch(
		state.changeByRange((range) => {
			// only the lines the selection is on are read, however long the note
			const at = state.doc.lineAt(range.from).from;
			const lines = state.doc.sliceString(at, state.doc.lineAt(range.to).to);
			const wrapped = range.empty ? null : wrapSelection(lines, range.from - at, range.to - at, marks[0], marks[1]);
			if (!wrapped) {
				return { changes: { from: range.from, to: range.to, insert: text }, range: EditorSelection.cursor(range.from + text.length) };
			}
			const start = range.from + wrapped.start;
			const end = range.from + wrapped.end;
			return {
				changes: { from: range.from, to: range.to, insert: wrapped.replacement },
				range: range.anchor <= range.head ? EditorSelection.range(start, end) : EditorSelection.range(end, start)
			};
		}),
		// each mark is a step of its own: Ctrl Z after "**" then "_" takes off the "_" only
		{ userEvent: 'input.type', scrollIntoView: true, annotations: isolateHistory.of('full') }
	);
	return true;
});

/** Lines pasted in a quote are all of the quote; in code, and out of a quote, they stay as they are. */
const quotePasted = EditorView.clipboardInputFilter.of((text, state) => {
	const quote = /[\r\n]/.test(text) && !fenceAround(state) ? quoteAt(state) : null;
	return quote ? text.replace(/\r?\n(?! {0,3}>)/g, `\n${quoteMarks(quote.marks)}`) : text;
});

/** The pictures among what is pasted or dropped. */
function picturesOf(data: DataTransfer | null): File[] {
	return [...(data?.files ?? [])].filter((f) => f.type.startsWith('image/'));
}

/** What the bar over the keyboard asks for (FormatBar.svelte): a mark, what starts the lines, a block, and the rest. */
export type FormatCommand =
	| { mark: Mark }
	| { line: LineKind }
	| { block: Block }
	/** Lines of their own; a [picture]'s goes under the item of a list the cursor is in. */
	| { insert: string; picture?: boolean }
	| { do: 'link' | 'list' | 'indent' | 'outdent' | 'undo' | 'redo' };

/** Where the cursor is, for the bar: what its line is, and the marks it is in. */
export interface FormatState {
	line: LineKind;
	marks: Mark[];
	/** The cursor is in a list its panel can order. */
	listTools?: boolean;
}

/** The lines the selection is on, from 1: one that ends at the start of a line doesn't take that line. */
function linesOver(state: EditorState) {
	const { from, to } = state.selection.main;
	return { first: state.doc.lineAt(from), last: state.doc.lineAt(to > from && to === state.doc.lineAt(to).from ? to - 1 : to) };
}

function formatState(view: EditorView): FormatState {
	const { doc, selection } = view.state;
	const { from, to } = selection.main;
	const line = doc.lineAt(from);
	// Avoid parsing a whole pasted blob on every keystroke.
	const marks = line.length > 4000 ? [] : marksAt(line.text, from - line.from, Math.min(to, line.to) - line.from);
	return { line: lineKind(line.length > 4000 ? line.text.slice(0, 40) : line.text), marks, listTools: !!editableList(view) };
}

/** Keep the selection (including its direction) or select the word directly under the pointer. */
function formatTarget(view: EditorView, mouse?: MouseEvent) {
	const { state } = view;
	if (state.readOnly || view.composing) return null;
	const sel = state.selection.main;
	const caret = mouse ? null : view.coordsAtPos(sel.head);
	const point = mouse ? { x: mouse.clientX, y: mouse.clientY } : caret && { x: caret.left, y: caret.bottom };
	if (!point) return null;
	const pos = mouse ? view.posAtCoords(point) : sel.head;
	if (pos == null) return null;
	if (sel.empty || pos < sel.from || pos > sel.to) {
		const word = state.wordAt(pos);
		if (!word) return null;
		// CodeMirror maps the empty space past a line to the end of its last word.
		if (mouse && (pos === word.from || pos === word.to)) {
			const edge = view.coordsForChar(pos === word.from ? pos : pos - 1);
			if (!edge || point.x < edge.left || point.x > edge.right || point.y < edge.top || point.y > edge.bottom) return null;
		}
		view.dispatch({ selection: word, userEvent: 'select.pointer' });
	} else if (isPictureSelection(state) || !state.sliceDoc(sel.from, sel.to).trim()) return null;
	view.focus();
	return point;
}

/** [command] done in [view], in one step that Ctrl Z takes back. Only the lines selected are read, however long the note. */
function format(view: EditorView, command: FormatCommand): boolean {
	if (view.state.readOnly) return false;
	if ('do' in command && (command.do === 'indent' || command.do === 'outdent') && indentPicture(view, command.do === 'indent')) return true;
	if (isPictureSelection(view.state) && !('insert' in command) && !('do' in command && (command.do === 'undo' || command.do === 'redo'))) return true;
	if ('do' in command) {
		if (command.do === 'list') {
			const list = editableList(view);
			if (!list) return false;
			view.state.facet(liveHandlers)?.list?.(list);
			return true;
		}
		if (command.do !== 'link') return { indent: () => indentLines(view, true), outdent: () => indentLines(view, false), undo, redo }[command.do](view);
	}
	view.dispatch(blockSpec(view.state, command));
	return true;
}

/** What [command] (a mark, a line, a block, or a link) changes in [state], where its selection is. */
function blockSpec(state: EditorState, command: FormatCommand): TransactionSpec {
	const { from, to } = state.selection.main;
	const { first, last } = linesOver(state);
	const text = state.doc.sliceString(first.from, last.to);
	const a = from - first.from;
	const b = Math.min(to, last.to) - first.from;
	let edit: TextEdit;
	if ('mark' in command) edit = toggleMark(text, a, b, command.mark);
	else if ('line' in command) {
		const blocks = command.line === 'quote' ? blockLines(state.doc.toString().split('\n')) : null;
		edit = toggleLines(text, a, b, command.line, (i) => blocks?.has(first.number - 1 + i) ?? false);
	}
	else if ('block' in command || 'insert' in command) {
		const before = first.number > 1 ? state.doc.line(first.number - 1).text : null;
		const after = last.number < state.doc.lines ? state.doc.line(last.number + 1).text : null;
		const quoted = (line: string) => line.length < 4000 && /^[ \t]{0,3}>/.test(line);
		const make: MakeBlock = (text, before, after) => ('block' in command ? blockEdit(text, before, after, command.block)
			: (command.picture && !quoted(first.text) && pictureInList(text, before, command.insert)) || insertBlock(text, before, after, command.insert));
		// a quote holds no blocks: it goes under it
		edit = quoted(first.text) ? outOfQuote(text, before, after, make) : make(text, before, after);
	} else edit = linkEdit(text, a, b);
	return {
		changes: { from: first.from + edit.from, to: first.from + edit.to, insert: edit.insert },
		selection: state.selection.main.anchor > state.selection.main.head
			? EditorSelection.range(first.from + edit.end, first.from + edit.start)
			: EditorSelection.range(first.from + edit.start, first.from + edit.end),
		scrollIntoView: true,
		userEvent: 'input',
		annotations: isolateHistory.of('full')
	};
}

/** A choice of "/" (slashMenu.ts): [from]..[to], the "/" and its words, goes, and the line becomes the block, in one step. */
const slashOnType = (actions: () => SlashAction[]) => slashMenu((view, choice, from, to) => {
	const { state } = view;
	const cut: TransactionSpec = { changes: { from, to }, selection: { anchor: from }, userEvent: 'input', annotations: isolateHistory.of('full') };
	if ('act' in choice) {
		view.dispatch(cut);
		choice.act();
		return;
	}
	if ('insert' in choice) {
		const words = choice.insert();
		view.dispatch({ ...cut, changes: { from, to, insert: words }, selection: { anchor: from + words.length }, scrollIntoView: true });
		return;
	}
	const { command } = choice;
	const without = state.update(cut).state;
	// what the line is already it stays: here a heading isn't taken off, as the bar's button does
	const same = 'line' in command && lineKind(without.doc.lineAt(from).text) === command.line;
	view.dispatch(same ? cut : state.update(cut, { ...blockSpec(without, command), sequential: true }));
}, actions);

// CodeMirror can turn a second empty item into a loose list. Exit it in one step instead,
// including a checkbox with no trailing space and a bullet directly under a paragraph.
function exitEmptyList(view: EditorView) {
	const { state } = view;
	const { main } = state.selection;
	if (state.readOnly || !main.empty || state.selection.ranges.length !== 1) return false;
	const line = state.doc.lineAt(main.head);
	const start = emptyItemStart(line.text);
	if (start == null || fencedLines(state.doc.toString(), true).has(line.number - 1)) return false;
	let from = line.from + start;
	// If this was the only item, remove the hidden checked-to-bottom setting with it.
	if (!start && line.number > 1) {
		const previous = state.doc.line(line.number - 1);
		if (isDoneLastLine(previous.text)) from = previous.from;
	}
	view.dispatch({
		changes: { from, to: line.to },
		selection: { anchor: from },
		scrollIntoView: true,
		userEvent: 'delete',
		annotations: isolateHistory.of('full')
	});
	return true;
}

const formatKeys = [
	{ key: 'Mod-b', run: (view: EditorView) => format(view, { mark: 'bold' }), preventDefault: true },
	{ key: 'Mod-i', run: (view: EditorView) => format(view, { mark: 'italic' }), preventDefault: true }
];

/** Moving a line up from the first one, or down from the last, does nothing: the browser would scroll the page away. */
const atTheEdge = ['Alt-ArrowUp', 'Alt-ArrowDown'].map((key) => ({ key, run: (view: EditorView) => !view.state.readOnly }));

/** How near its end, in pixels, CodeMirror takes a page to be at it; and the most room put under one (offTheEnd). */
const END = 4;
const MAX_ROOM = 40;

/** The one change that makes [current] into [next]: what differs between their common start and end; null if none. */
function difference(current: string, next: string): { from: number; to: number; insert: string } | null {
	if (current === next) return null;
	const most = Math.min(current.length, next.length);
	let start = 0;
	while (start < most && current.charCodeAt(start) === next.charCodeAt(start)) start++;
	let end = 0;
	while (end < most - start && current.charCodeAt(current.length - 1 - end) === next.charCodeAt(next.length - 1 - end)) end++;
	return { from: start, to: current.length - end, insert: next.slice(start, next.length - end) };
}

/** A change that comes from elsewhere (another tab, the sync): it is not something written here, to be saved. */
const fromElsewhere = Annotation.define<boolean>();

/**
 * The number a numbered list starts from after [tr]: the one just written on its first item, or the one it started
 * from before (its first item taken out, the next one is first and counts from there).
 */
function listStart(tr: Transaction, firstFrom: number, item: NumberedItem): number {
	// Dragging a different item to the head keeps this list's original starting number.
	if (tr.isUserEvent('move.note')) {
		let start = item.number;
		tr.changes.iterChangedRanges((fromA, _toA, fromB) => {
			if (firstFrom !== fromB) return;
			const head = numberedItem(tr.startState.doc.lineAt(fromA).text);
			if (head && head.lead === item.lead && head.delim === item.delim) start = head.number;
		});
		return start;
	}
	const from = firstFrom + item.from;
	const to = firstFrom + item.to;
	let written = false;
	tr.changes.iterChangedRanges((_fA, _tA, fB, tB) => {
		if (tB > fB ? tB > from && fB < to : fB > from && fB <= to) written = true;
	});
	if (written) return item.number;
	const old = tr.startState.doc;
	const line = old.lineAt(tr.changes.invertedDesc.mapPos(firstFrom, 1)).number - 1;
	const items = numberedList((i) => old.line(i + 1).text, old.lines, line);
	return items ? numberedItem(old.line(items[0] + 1).text)!.number : item.number;
}

/**
 * An item put in, taken out or moved, or a number written: the numbered list around it counts on from its first
 * (numberedLists.ts), in the same step for Ctrl Z. Words typed in an item change nothing, and nor does a change from
 * elsewhere (sync, another tab).
 */
const renumberLists = EditorState.transactionFilter.of((tr) => {
	if (!tr.docChanged || tr.annotation(fromElsewhere) || !(tr.isUserEvent('input') || tr.isUserEvent('delete') || tr.isUserEvent('move'))) return tr;
	const doc = tr.newDoc;
	const near = new Set<number>();
	tr.changes.iterChanges((fromA, toA, fromB, toB, inserted) => {
		const line = doc.lineAt(fromB);
		const item = numberedItem(line.text);
		const lines = inserted.lines > 1 || tr.startState.doc.sliceString(fromA, toA).includes('\n');
		if (!lines && !(item && fromB - line.from <= item.to + 1)) return;
		const last = doc.lineAt(toB).number;
		for (let n = Math.max(1, line.number - 1); n <= Math.min(doc.lines, last + 1); n++) near.add(n - 1);
	});
	if (near.size === 0) return tr;
	const text = (i: number) => doc.line(i + 1).text;
	const done = new Set<number>();
	const changes: { from: number; to: number; insert: string }[] = [];
	let fenced: Set<number> | null = null;
	for (const n of near) {
		if (done.has(n)) continue;
		const items = numberedList(text, doc.lines, n);
		if (!items || items.length === 0) continue;
		for (const i of items) done.add(i);
		fenced ??= fencedLines(doc.toString(), true);
		if (fenced.has(items[0])) continue;
		const first = doc.line(items[0] + 1);
		// in a quote a number is of its words
		if (/^[ \t]*>/.test(first.text)) continue;
		const item = numberedItem(first.text)!;
		for (const c of renumbered(text, items, listStart(tr, first.from, item))) {
			const at = doc.line(c.line + 1).from;
			changes.push({ from: at + c.from, to: at + c.to, insert: c.insert });
		}
	}
	return changes.length === 0 ? tr : [tr, { changes, sequential: true }];
});

export interface NoteEditorHandle {
	destroy(): void;
	focus(): void;
	/** Takes the text as it is now (another tab changed it), the cursor staying by the words it was in. */
	setText(text: string): void;
	getText(): string;
	/** Where the selection is: [from]..[to], the cursor's place when nothing is selected. */
	selection(): { from: number; to: number };
	/** Puts [insert] in place of [from]..[to], the cursor after it, and the focus back in the editor. */
	replace(from: number, to: number, insert: string): void;
	place(): EditorPlace;
	/** What the bar asks for, done where the cursor is, the focus back in the editor. */
	format(command: FormatCommand): void;
	/**
	 * The text becomes [next] in one step that Ctrl Z takes back (a part's editor wrote it), the cursor at [cursor] or
	 * by the words it was by; the focus back in the editor if [focus].
	 */
	edit(next: string, cursor?: number, focus?: boolean): void;
	/** Locked (only read) or to be written in: the same editor, where it is. */
	setEditable(editable: boolean): void;
	/** Ctrl F: what to find in the whole text, also the lines out of sight. */
	search(): void;
	/**
	 * The cursor in the text, ready to write: where it was if that line is in sight, else at the start of the first line
	 * in sight; nothing scrolls.
	 */
	focusInSight(): void;
	/** A click beside the text, at [x], [y] of the window: the cursor on that line, at the end the click is by. */
	focusBeside(x: number, y: number): void;
}

/** Where the editor is: the cursor's line (from 0) and column, the first and last lines in sight. */
export interface EditorPlace {
	line: number;
	column: number;
	top: number;
	bottom: number;
	/** The words of the cursor's line. */
	words: string;
}

/**
 * Where the cursor is, for the shortcuts after "@": the text before it on its line, and where it is in the text; the
 * line is null while words are selected.
 */
export type CursorListener = (lineBefore: string | null, head: number) => void;

export function createEditor(
	parent: HTMLElement,
	text: string,
	onChange: (text: string) => void,
	hint: string,
	onCursor?: CursorListener,
	/** Where the cursor starts, and the line at the top: where the note was left. */
	start: { line: number; column: number; top: number } | null = null,
	onPlace?: (place: EditorPlace) => void,
	/** What the cursor is in, told as it moves. */
	onFormat?: (state: FormatState) => void,
	/** Pictures pasted or dropped. */
	onPictures?: (files: File[]) => void,
	/** What the note, drawn as it is written (live.ts), asks the page for. */
	live: LiveHandlers = {},
	/** False: locked, only read. */
	editable = true,
	formatMenu?: {
		open(point: { x: number; y: number }, state: FormatState): void;
		/** Another menu, of a block. */
		show(menu: ContextMenuState): void;
		isOpen(): boolean;
	},
	/** What the page adds to the blocks "/" offers. */
	slashActions: () => SlashAction[] = () => []
): NoteEditorHandle {
	/** What scrolls the text: the title is in it, over the text. */
	const scroller = parent.closest<HTMLElement>('[data-scroller]');
	const doc = EditorState.create({ doc: text }).doc;
	const lineAt = (n: number) => doc.line(Math.min(Math.max(0, n), doc.lines - 1) + 1);
	const from = start ? lineAt(start.line) : null;
	const cursor = from ? Math.min(from.from + start!.column, from.to) : 0;
	const scroll = start && start.top > 0 ? EditorView.scrollIntoView(lineAt(start.top).from, { y: 'start' }) : undefined;
	// the font of code is asked for with the note: coming with the first block scrolled to, it changed the letters, and
	// where the lines break, under the eyes
	if (/`|~~~/.test(text)) void document.fonts?.load(`1em ${getComputedStyle(parent).getPropertyValue('--code-font') || 'monospace'}`).catch(() => {});
	function showMenu(view: EditorView, mouse?: MouseEvent) {
		if (!formatMenu) return false;
		const point = formatTarget(view, mouse);
		if (!point) return false;
		formatMenu.open(point, formatState(view));
		return true;
	}
	/** The menu of the block selected by its handle: what can be done to it whole. */
	function showBlockMenu(view: EditorView, at: { x: number; y: number }) {
		formatMenu?.show({
			...at,
			label: 'Block',
			items: [
				{ label: 'Copy', icon: 'copy', hint: 'Ctrl C', onclick: () => void (view.focus(), document.execCommand('copy')) },
				{ label: 'Delete', icon: 'trash', hint: 'Del', danger: true, onclick: () => void (deletePicked(view), view.focus()) }
			]
		});
	}
	/** Set once the editor is there (see offTheEnd). */
	let leaveEnd = () => {};
	const view: EditorView = new EditorView({
		parent,
		scrollTo: scroll,
		state: EditorState.create({
			doc,
			selection: { anchor: cursor },
			extensions: [
				lock.of(lockOf(editable)),
				search({ top: true }),
				// Ctrl Z goes back over a long time of writing: the steps are small (the default is 100)
				history({ minDepth: 1000 }),
				renumberLists,
				drawSelection({ drawRangeCursor: false }),
				EditorView.lineWrapping,
				// the line being written stays over what floats at the bottom of the note (NotePane, .foot)
				EditorView.scrollMargins.of(() => ({ bottom: 96 })),
				steadyScroll,
				EditorView.updateListener.of((u) => {
					if (u.docChanged) leaveEnd();
				}),
				quotePasted,
				liveLook(live, formatMenu?.isOpen),
				...(formatMenu ? [blockMenu.of(showBlockMenu)] : []),
				wrapOnType,
				slashOnType(slashActions),
				Prec.highest(EditorView.domEventHandlers({
					contextmenu(e, view) {
						if (e.shiftKey || e.pointerType === 'touch') return false;
						return showMenu(view, e);
					},
					keydown(e, view) {
						if (e.key === 'ContextMenu' || (e.shiftKey && e.key === 'F10')) return showMenu(view);
						// Some keyboards report lowercase z even with Shift. Never turn redo into a second undo.
						if (e.shiftKey && (e.ctrlKey || e.metaKey) && !e.altKey && e.key.toLowerCase() === 'z') {
							e.preventDefault();
							if (!view.state.readOnly) redo(view);
							return true;
						}
						return false;
					},
					paste(e, view) {
						const files = picturesOf(e.clipboardData);
						if (!view.state.facet(EditorView.editable)) return false;
						// words copied with a picture of them (from a spreadsheet, a page) are words
						if (!onPictures || files.length === 0 || e.clipboardData?.getData('text/plain')) return false;
						e.preventDefault();
						onPictures(files);
						return true;
					},
					drop(e, view) {
						const files = picturesOf(e.dataTransfer);
						if (!view.state.facet(EditorView.editable)) return false;
						if (!onPictures || files.length === 0) return false;
						e.preventDefault();
						const at = view.posAtCoords({ x: e.clientX, y: e.clientY });
						if (at != null) view.dispatch({ selection: { anchor: at } });
						onPictures(files);
						return true;
					}
				})),
				Prec.highest(keymap.of([{ key: 'Enter', run: lineInCode }, { key: 'Enter', run: lineInQuote, shift: (v) => lineInQuote(v, false) }, { key: 'Enter', run: exitEmptyList }])),
				keymap.of([...searchKeymap, ...formatKeys, ...markdownKeymap, ...defaultKeymap, ...atTheEdge, ...historyKeymap, { key: 'Tab', run: (v) => indentLines(v, true), shift: (v) => indentLines(v, false) }]),
				placeholder(hint),
				theme,
				EditorView.contentAttributes.of({ 'aria-label': 'Note text', spellcheck: 'true' }),
				EditorView.updateListener.of((u) => {
					if (u.docChanged && !u.transactions.every((t) => !t.docChanged || t.annotation(fromElsewhere))) onChange(textOf(u.state.doc));
					if (u.docChanged || u.selectionSet) {
						tellPlace();
					}
					if (u.docChanged || u.selectionSet || u.viewportChanged || u.transactions.some((t) => t.reconfigured)) tellFormat();
					if (onCursor && !u.state.readOnly && (u.docChanged || u.selectionSet)) {
						const sel = u.state.selection.main;
						if (!sel.empty) onCursor(null, sel.head);
						else {
							const line = u.state.doc.lineAt(sel.head);
							onCursor(u.state.sliceDoc(line.from, sel.head), sel.head);
						}
					}
				})
			]
		})
	});

	const scrollBox = () => scroller ?? view.scrollDOM;
	function place(): EditorPlace {
		const { state } = view;
		const head = state.selection.main.head;
		const line = state.doc.lineAt(head);
		const box = scrollBox().getBoundingClientRect();
		// the heights of the lines in sight, from the top of the text; a bit in, so that a line barely cut isn't the top one
		const at = (y: number) => state.doc.lineAt(view.lineBlockAtHeight(Math.max(0, y - view.documentTop)).from).number - 1;
		return { line: line.number - 1, column: head - line.from, top: at(box.top + 12), bottom: at(box.bottom - 8), words: line.text };
	}
	// told once a frame, however many keys or pixels
	let telling = 0;
	function tellPlace() {
		if (!onPlace || telling) return;
		telling = requestAnimationFrame(() => {
			telling = 0;
			onPlace(place());
		});
	}
	let tellingFormat = 0;
	function tellFormat() {
		if (!onFormat || tellingFormat) return;
		tellingFormat = requestAnimationFrame(() => {
			tellingFormat = 0;
			onFormat(formatState(view));
		});
	}
	/*
	 * A page at its very end is kept there by CodeMirror as the text grows, for logs and the like: under a last line with
	 * room below, each new line would push the ones being read out of the top. A few pixels more under it, and it isn't at
	 * its end: they are put there as something is about to change, so nothing moves, and taken away once the end is far.
	 * Never while the page is only scrolled: pulled back at each turn of the wheel, the end of a note trembled.
	 */
	const padding = parseFloat(getComputedStyle(scrollBox()).paddingBottom) || 0;
	let room = 0;
	let atEnd = false;
	const fromEnd = () => {
		const box = scrollBox();
		return box.scrollHeight - box.clientHeight - box.scrollTop;
	};
	function setRoom(px: number) {
		room = px;
		scrollBox().style.paddingBottom = px > 0 ? `${padding + px}px` : '';
	}
	function offTheEnd() {
		const box = scrollBox();
		const before = fromEnd();
		if (box.scrollTop <= 0 || before > END) return;
		if (room < MAX_ROOM) setRoom(room + END + 1);
		if (fromEnd() <= END) box.scrollTop -= END + 1 - before;
		// CodeMirror hears at once where the page is
		box.dispatchEvent(new Event('scroll'));
	}
	const onScroll = () => {
		const left = fromEnd();
		atEnd = scrollBox().scrollTop > 0 && left <= END;
		if (room > 0 && left > room + 40) setRoom(0);
	};
	// before CodeMirror's own, which measures the page
	scrollBox().addEventListener('scroll', onScroll, { capture: true, passive: true });
	const CHANGES = ['keydown', 'beforeinput', 'paste', 'drop', 'pointerdown'];
	for (const type of CHANGES) scrollBox().addEventListener(type, offTheEnd, { capture: true, passive: true });
	leaveEnd = () => {
		// a change nobody announced, made by the program: the page is moved by as little as makes CodeMirror look again
		if (atEnd) scrollBox().scrollTop -= 2;
		atEnd = false;
	};
	scrollBox().addEventListener('scroll', tellPlace, { passive: true });
	// a keyboard that comes up takes half of the page: the line being written stays in sight
	let height = 0;
	const resized = new ResizeObserver(() => {
		const now = scrollBox().clientHeight;
		const shorter = now < height;
		height = now;
		if (shorter && view.hasFocus) view.dispatch({ effects: EditorView.scrollIntoView(view.state.selection.main, { y: 'nearest', yMargin: 24 }) });
	});
	resized.observe(scrollBox());
	tellPlace();
	tellFormat();

	return {
		destroy: () => {
			if (telling) cancelAnimationFrame(telling);
			if (tellingFormat) cancelAnimationFrame(tellingFormat);
			scrollBox().removeEventListener('scroll', tellPlace);
			scrollBox().removeEventListener('scroll', onScroll, { capture: true });
			for (const type of CHANGES) scrollBox().removeEventListener(type, offTheEnd, { capture: true });
			setRoom(0);
			resized.disconnect();
			view.destroy();
		},
		focus: () => view.focus(),
		place,
		format(command) {
			offTheEnd();
			format(view, command);
			view.focus();
		},
		getText: () => textOf(view.state.doc),
		selection: () => ({ from: view.state.selection.main.from, to: view.state.selection.main.to }),
		edit(next, cursor, focus = true) {
			const change = difference(view.state.doc.toString(), next);
			if (change) {
				offTheEnd();
				const sel = view.state.selection.main;
				const moved = (i: number) => (i >= change.to ? i + change.insert.length - (change.to - change.from) : Math.min(i, change.from + change.insert.length));
				view.dispatch({
					changes: change,
					selection: cursor != null ? { anchor: Math.min(cursor, next.length) } : { anchor: moved(sel.anchor), head: moved(sel.head) },
					userEvent: 'input',
					scrollIntoView: focus && !view.state.readOnly,
					annotations: isolateHistory.of('full')
				});
			} else if (cursor != null) view.dispatch({ selection: { anchor: Math.min(cursor, next.length) } });
			if (focus) view.focus();
		},
		setEditable(on) {
			if (view.state.facet(EditorView.editable) === on) return;
			// The find panel creates its replace controls once, when opened.
			closeSearchPanel(view);
			view.dispatch({ effects: lock.reconfigure(lockOf(on)) });
			if (!on && view.hasFocus) view.contentDOM.blur();
		},
		search() {
			openSearchPanel(view);
		},
		focusInSight() {
			const { top, bottom } = place();
			const head = view.state.doc.lineAt(view.state.selection.main.head).number - 1;
			if (head < top || head > bottom) view.dispatch({ selection: { anchor: view.state.doc.line(top + 1).from } });
			view.focus();
		},
		focusBeside(x, y) {
			if (view.state.readOnly) return;
			const box = view.contentDOM.getBoundingClientRect();
			const near = view.posAtCoords({ x: Math.min(Math.max(x, box.left + 1), box.right - 1), y: Math.max(y, view.documentTop + 1) }, false);
			// of the line at that height: left of it, the nearest place may be the end of the one above
			const line = view.lineBlockAtHeight(y - view.documentTop);
			const at = Math.min(Math.max(near, line.from), line.to);
			view.focus();
			view.dispatch({ selection: { anchor: at }, userEvent: 'select.pointer' });
		},
		replace(from, to, insert) {
			if (view.state.readOnly) return;
			const length = view.state.doc.length;
			const f = Math.max(0, Math.min(from, length));
			const t = Math.max(f, Math.min(to, length));
			offTheEnd();
			view.dispatch({ changes: { from: f, to: t, insert }, selection: { anchor: f + insert.length }, userEvent: 'input', scrollIntoView: true });
			view.focus();
		},
		setText(next) {
			// only what differs is changed: the cursor, the selection and the scroll stay where the rest of the text is
			const changes = textChanges(view.state.doc.toString(), next);
			if (changes.length === 0) return;
			offTheEnd();
			view.dispatch({ changes, annotations: [fromElsewhere.of(true), Transaction.addToHistory.of(false)] });
		}
	};
}
