import { defaultKeymap, history, historyKeymap, isolateHistory, redo, undo } from '@codemirror/commands';
import { markdown, markdownKeymap, markdownLanguage } from '@codemirror/lang-markdown';
import { HighlightStyle, syntaxHighlighting } from '@codemirror/language';
import { closeSearchPanel, openSearchPanel, search, searchKeymap } from '@codemirror/search';
import { Annotation, Compartment, EditorSelection, EditorState, Prec, StateEffect, StateField, Transaction, type Extension, type TransactionSpec } from '@codemirror/state';
import { EditorView, drawSelection, keymap, placeholder } from '@codemirror/view';
import { tags } from '@lezer/highlight';
import { blockEdit, calloutHeadRe, inCallout, insertBlock, lineKind, linkEdit, marksAt, outOfQuote, quoteDepth, toggleLines, toggleMark, type Block, type LineKind, type MakeBlock, type Mark, type TextEdit } from '$lib/logic/notes/format';
import { WRAP_MARKS, wrapSelection } from '$lib/logic/notes/wrapMarks';
import { dollarTyped, emptyDollars, priceDollar } from '$lib/logic/notes/dollars';
import { emptyItemStart, isDoneLastLine } from '$lib/logic/notes/noteLists';
import { pastedBlock, pastedInCode } from '$lib/logic/notes/pasteCode';
import { calloutMarks, calloutOf, calloutsOn } from '$lib/logic/notes/calloutOff';
import { fencedLines, fencesIn } from '$lib/logic/notes/markdownBlocks';
import { blockLines } from '$lib/logic/notes/liveMarkdown';
import { isLettered, letterLineRe } from '$lib/logic/notes/letteredLists';
import { nextItem, pictureInList } from '$lib/logic/notes/pictureIndent';
import { textChanges } from '$lib/logic/notes/mergeText';
import { numberedItem, numberedList, renumbered, type NumberedItem } from '$lib/logic/notes/numberedLists';
import { editableList, indentPicture, isPictureSelection, live as liveLook, liveHandlers, type LiveHandlers } from './live';
import { moveHandle } from './moveHandle';
import { cellInSight, inCells, inTable, tableMenus, underLast, underTable, writeInCell } from './tables';
import type { ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
import { slashMenu, type SlashAction } from './slashMenu';
import { codeInMarkdown } from './codeLook';
import { blockMenu, deletePicked } from './blockPick';
import { blockInCallout, fenceAround, indentLines, lineInCode, lineInQuote, quoteAt, quoteMarks, quotesRe } from './indent';
import { steadyScroll } from './steady';
import { textOf } from './docText';

/*
 * The note editor: CodeMirror 6 draws only the lines in view, so a note of 150 KB types like a short one
 * (docs/WEB.md §2). Enter continues lists, to-dos and quotes, as on the phone (continueLists).
 * Loaded on demand, in its own chunk.
 */

const highlight = HighlightStyle.define([
	{ tag: tags.heading1, fontSize: '1.75em', fontWeight: '700' },
	{ tag: tags.heading2, fontSize: '1.4em', fontWeight: '700' },
	{ tag: tags.heading3, fontSize: '1.18em', fontWeight: '600' },
	{ tag: [tags.heading4, tags.heading5, tags.heading6], fontWeight: '600' },
	{ tag: tags.strong, fontWeight: '700' },
	{ tag: tags.emphasis, fontStyle: 'italic' },
	{ tag: tags.strikethrough, textDecoration: 'line-through' },
	{ tag: tags.link, textDecoration: 'underline' },
	{ tag: tags.url, opacity: '0.8' },
	{ tag: [tags.monospace, tags.processingInstruction], fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.9em' },
	{ tag: tags.quote, fontStyle: 'italic', opacity: '0.9' },
	{ tag: [tags.meta, tags.punctuation, tags.contentSeparator], opacity: '0.65' }
]);

const theme = EditorView.theme({
	'&': { color: 'inherit', backgroundColor: 'transparent', fontSize: 'var(--md-size, 17px)' },
	'&.cm-focused': { outline: 'none' },
	// as tall as the text: what is around it scrolls, the title with it (NotePane), and only the lines in view are drawn
	'.cm-scroller': { fontFamily: 'var(--note-font)', lineHeight: '1.55', overflow: 'visible' },
	// under the last line, the room of the bar that floats over the bottom of the note (NotePane, --foot)
	'.cm-content': { caretColor: 'currentColor', padding: '0 0 var(--foot, 96px)', minHeight: '60vh' },
	'.cm-cursor, .cm-dropCursor': { borderLeftColor: 'currentColor', borderLeftWidth: '2px' },
	// CodeMirror puts selections behind the text by default. Opaque callouts and code hide them there.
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
		// each mark is a step of its own: Ctrl Z after "**" then "=" takes off the "==" only
		{ userEvent: 'input.type', scrollIntoView: true, annotations: isolateHistory.of('full') }
	);
	return true;
});

/** Where "$"s put here to close one are, while the cursor is on their line: not written by hand, they can go. */
const dollarPut = StateEffect.define<number>({ map: (at, changes) => changes.mapPos(at, 1) });
const dollarsPut = StateField.define<readonly number[]>({
	create: () => [],
	update(put, tr) {
		let next = put;
		if (tr.docChanged && put.length > 0) next = put.filter((at) => tr.changes.touchesRange(at, at + 1) !== 'cover').map((at) => tr.changes.mapPos(at, 1));
		for (const e of tr.effects) if (e.is(dollarPut)) next = [...next, e.value];
		if (next.length > 0 && (tr.docChanged || tr.selection)) {
			const line = tr.state.doc.lineAt(tr.state.selection.main.head);
			const here = next.filter((at) => at >= line.from && at < line.to && tr.state.sliceDoc(at, at + 1) === '$');
			if (here.length < next.length) next = here;
		}
		return next;
	}
});

/** The "$" after the cursor when it closes an amount and nobody wrote it ("costs $5|$"): where it is, else null. */
function dollarOfPrice(state: EditorState): number | null {
	const { main, ranges } = state.selection;
	if (state.readOnly || ranges.length !== 1 || !main.empty || !state.field(dollarsPut).includes(main.head)) return null;
	const line = state.doc.lineAt(main.head);
	return priceDollar(line.text, main.head - line.from) ? main.head : null;
}

/** "$" closes itself (dollars.ts): "$|$", then "$$|$$" or a formula's block; typed at its end, it goes over it. */
const dollarOnType = EditorView.inputHandler.of((view, from, to, text) => {
	const { state } = view;
	if (text === ' ' && from === to && !view.composing) {
		const at = dollarOfPrice(state);
		if (at == null || at !== from) return false;
		view.dispatch({ changes: { from: at, to: at + 1, insert: ' ' }, selection: { anchor: at + 1 }, scrollIntoView: true, userEvent: 'input.type' });
		return true;
	}
	if (text !== '$' || from !== to || state.readOnly || view.composing || state.selection.ranges.length !== 1 || !state.selection.main.empty) return false;
	const line = state.doc.lineAt(from);
	if (line.length > 4000) return false;
	const does = dollarTyped(line.text, from - line.from);
	// in a block opened above; a "$$" of this line, being written, opens nothing yet
	const at = line.number - 1;
	if (!does || fencesIn(state.doc.toString().split('\n'), true).some((f) => f.open < at && at <= f.close)) return false;
	if (does === 'block') {
		// "$|$" alone on its line; what is under it is kept off the formula by an empty line, as the bar's
		view.dispatch(state.update({ changes: { from: line.from, to: line.to } }, { ...blockSpec(state.update({ changes: { from: line.from, to: line.to } }).state, { block: 'formula' }), sequential: true }));
		return true;
	}
	view.dispatch({
		changes: does === 'pair' ? { from, insert: '$$' } : undefined,
		selection: { anchor: from + 1 },
		effects: does === 'pair' ? dollarPut.of(from + 1) : [],
		scrollIntoView: true,
		userEvent: 'input.type'
	});
	return true;
});

/** Enter after an amount: the "$" put for it goes, and Enter does what it does. */
function leavePrice(view: EditorView): boolean {
	const at = dollarOfPrice(view.state);
	if (at != null) view.dispatch({ changes: { from: at, to: at + 1 }, userEvent: 'delete' });
	return false;
}

/** Backspace in "$|$" takes both. */
function deleteDollars(view: EditorView): boolean {
	const { state } = view;
	const { main, ranges } = state.selection;
	if (state.readOnly || ranges.length !== 1 || !main.empty) return false;
	const line = state.doc.lineAt(main.head);
	if (line.length > 4000 || !emptyDollars(line.text, main.head - line.from)) return false;
	view.dispatch({ changes: { from: main.head - 1, to: main.head + 1 }, scrollIntoView: true, userEvent: 'delete.backward' });
	return true;
}

/** Code pasted in a code block keeps its lines' indent to each other, wherever the cursor is (pasteCode.ts). */
const indentPasted = EditorView.clipboardInputFilter.of((text, state) => {
	if (!/[\r\n]/.test(text)) return text;
	const fence = fenceAround(state);
	if (fence) return fence.code ? pastedInCode(text, fence.lead) : text;
	// words pasted in a quote are of the quote, all their lines
	const quote = quoteAt(state);
	return quote ? text.replace(/\r?\n(?! {0,3}>)/g, `\n${quoteMarks(quote.marks)}`) : text;
});

/** [text] as it goes under a quote, that holds words only, when there are blocks in it. */
function blocksPasted(state: EditorState, text: string): string | null {
	const lines = text.replace(/\r\n?/g, '\n').replace(/^\s*\n|\s+$/g, '').split('\n');
	return (blockLines(lines).size > 0 || lines.some((l) => calloutHeadRe.test(l))) && quoteAt(state) ? lines.join('\n') : null;
}

/** Several lines copied from an editor become a code block in their language; as text only, with Ctrl Shift V. */
function pasteBlock(view: EditorView, data: DataTransfer | null): boolean {
	const { state } = view;
	const { main, ranges } = state.selection;
	if (!data || state.readOnly || ranges.length !== 1 || !main.empty || inTable(state)) return false;
	const under = blocksPasted(state, data.getData('text/plain'));
	const block = under ?? pastedBlock(data.getData('text/plain'), { editor: data.getData('vscode-editor-data'), html: data.getData('text/html') });
	// in the middle of the words of a line it is words too
	if (!block || (!under && (main.head !== state.doc.lineAt(main.head).to || fenceAround(state)))) return false;
	view.dispatch({ ...blockSpec(state, { insert: block }), userEvent: 'input.paste' });
	return true;
}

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
	listTools?: boolean;
	/** In a callout, that can be taken off. */
	callout?: boolean;
}

/** Whether line [n] (from 1) is an item of a list with letters, in a quote or a callout too. */
function letteredAt(state: EditorState, n: number): boolean {
	const words = (i: number) => state.doc.line(i + 1).text.replace(quotesRe, '');
	return letterLineRe.test(words(n - 1)) && isLettered(words, n - 1);
}

/** The lines the selection is on, from 1: one that ends at the start of a line doesn't take that line. */
function linesOver(state: EditorState) {
	const { from, to } = state.selection.main;
	return { first: state.doc.lineAt(from), last: state.doc.lineAt(to > from && to === state.doc.lineAt(to).from ? to - 1 : to) };
}

/** The callouts the selection is on: their lines, from 0. The whole note is read to leave out one written as code. */
function calloutsOver(state: EditorState) {
	const near = calloutsNear(state);
	if (near.length === 0) return near;
	const code = fencedLines(state.doc.toString(), true);
	return near.filter((box) => !code.has(box.from));
}

/** The same, read only where the selection is: at each key. */
function calloutsNear(state: EditorState) {
	const { doc } = state;
	const { first, last } = linesOver(state);
	return calloutsOn((n) => doc.line(n + 1).text, doc.lines, first.number - 1, last.number - 1);
}

/**
 * The callouts [command] takes off: "Callout" and "Quote" those the selection is on, "Text" too unless it has something
 * else to take off first (a heading, an item). The ">" and the "[!NOTE]" go together. Null when there is none to take off.
 */
function calloutsOff(state: EditorState, command: FormatCommand): TransactionSpec | null {
	const text = 'line' in command && command.line === 'text';
	if (!text && !('line' in command && command.line === 'quote') && !('block' in command && command.block === 'callout')) return null;
	const boxes = calloutsOver(state);
	if (boxes.length === 0) return null;
	const { doc } = state;
	const { first, last } = linesOver(state);
	if (text && !boxes.some((b) => b.from >= first.number - 1)) {
		for (let n = first.number; n <= last.number; n++) if (quoteDepth(doc.line(n).text) > 1 || !['quote', 'text'].includes(lineKind(doc.line(n).text, letteredAt(state, n), true))) return null;
	}
	return {
		changes: boxes.flatMap((box) => {
			const start = doc.line(box.from + 1).from;
			return calloutMarks(doc.sliceString(start, doc.line(box.to + 1).to)).map(({ from, to }) => ({ from: start + from, to: start + to }));
		}),
		scrollIntoView: true, userEvent: 'input', annotations: isolateHistory.of('full')
	};
}

function formatState(view: EditorView): FormatState {
	const { doc, selection } = view.state;
	const { from, to } = selection.main;
	const line = doc.lineAt(from);
	// Avoid parsing a whole pasted blob on every keystroke.
	const marks = line.length > 4000 ? [] : marksAt(line.text, from - line.from, Math.min(to, line.to) - line.from);
	const callouts = calloutsNear(view.state);
	const inside = callouts.length > 0 && callouts[0].from < line.number;
	return { line: lineKind(line.length > 4000 ? line.text.slice(0, 40) : line.text, letteredAt(view.state, line.number), inside), marks, listTools: !!editableList(view), callout: callouts.length > 0 };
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
		if ((command.do === 'indent' || command.do === 'outdent') && inTable(view.state)) return true;
		if (command.do !== 'link') return { indent: () => indentLines(view, true), outdent: () => indentLines(view, false), undo, redo }[command.do](view);
	}
	const off = calloutsOff(view.state, command);
	// "Text" is text too, in the same step: no heading, no item
	if (off && 'line' in command && command.line === 'text') view.dispatch(view.state.update(off, { ...blockSpec(view.state.update(off).state, command), sequential: true }));
	else if (off) view.dispatch(off);
	else if ('do' in command || 'mark' in command) view.dispatch(blockSpec(view.state, command));
	else {
		// in a table's cell a line is no heading or list, and a block goes under the table
		const under = underTable(view.state);
		if (!under) view.dispatch(blockSpec(view.state, command));
		else if (!('line' in command)) view.dispatch(view.state.update(under, { ...blockSpec(view.state.update(under).state, command), sequential: true }));
	}
	return true;
}

/** What [command] (a mark, a line, a block, or a link) changes in [state], where its selection is. */
function blockSpec(state: EditorState, command: FormatCommand): TransactionSpec {
	const { from, to } = state.selection.main;
	const { first, last } = linesOver(state);
	const text = state.doc.sliceString(first.from, last.to);
	const a = from - first.from;
	const b = Math.min(to, last.to) - first.from;
	/** Whether line [n] (from 1) is in a callout. */
	const callouts = 'mark' in command || 'do' in command ? [] : calloutsOver(state);
	const inBox = (n: number) => callouts.some((box) => box.from < n && n <= box.to + 1);
	let edit: TextEdit;
	if ('mark' in command) edit = toggleMark(text, a, b, command.mark);
	else if ('line' in command) {
		const blocks = command.line === 'quote' ? blockLines(state.doc.toString().split('\n')) : null;
		edit = toggleLines(text, a, b, command.line, (i) => letteredAt(state, first.number + i), (i) => inBox(first.number + i), (i) => blocks?.has(first.number - 1 + i) ?? false);
	}
	else if ('block' in command || 'insert' in command) {
		const before = first.number > 1 ? state.doc.line(first.number - 1).text : null;
		const after = last.number < state.doc.lines ? state.doc.line(last.number + 1).text : null;
		const quoted = (line: string) => line.length < 4000 && /^[ \t]{0,3}>/.test(line);
		const own: MakeBlock = (text, before, after) => ('block' in command ? blockEdit(text, before, after, command.block)
			: (command.picture && !quoted(first.text) && pictureInList(text, before, command.insert, first.number === last.number && letteredAt(state, first.number))) || insertBlock(text, before, after, command.insert));
		// a quote holds no blocks: it goes under it
		const make: MakeBlock = (text, before, after) => (quoted(text.split('\n', 1)[0]) ? outOfQuote(text, before, after, own) : own(text, before, after));
		// in a callout the block is in it too, but for a callout: one isn't drawn in another
		const inside = inBox(first.number) && !('block' in command && command.block === 'callout');
		edit = inside ? inCallout(text, before, after, calloutHeadRe.test(first.text), make) : make(text, before, after);
	} else edit = linkEdit(text, a, b);
	return {
		changes: { from: first.from + edit.from, to: first.from + edit.to, insert: edit.insert },
		selection: state.selection.main.anchor > state.selection.main.head
			? EditorSelection.range(first.from + edit.end, first.from + edit.start)
			: EditorSelection.range(first.from + edit.start, first.from + edit.end),
		// a table put in is drawn at once, its first cell ready to be written
		effects: ('block' in command && command.block === 'table') || inTable(state) ? inCells.of(null) : [],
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
	const same = 'line' in command && lineKind(without.doc.lineAt(from).text, letteredAt(without, without.doc.lineAt(from).number), calloutsNear(without).length > 0) === command.line;
	view.dispatch(same ? cut : state.update(cut, { ...blockSpec(without, command), sequential: true }));
}, actions);

// CodeMirror can turn a second empty item into a loose list. Exit it in one step instead,
// including a checkbox with no trailing space and a bullet directly under a paragraph.
function exitEmptyList(view: EditorView) {
	const { state } = view;
	const { main } = state.selection;
	if (state.readOnly || !main.empty || state.selection.ranges.length !== 1) return false;
	const line = state.doc.lineAt(main.head);
	const start = emptyItemStart(line.text, letteredAt(state, line.number));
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

/** The item with a letter the cursor is in, over its words: its line, and where the letter and the words start. */
function letterItem(state: EditorState) {
	const { main, ranges } = state.selection;
	if (state.readOnly || !main.empty || ranges.length !== 1) return null;
	const line = state.doc.lineAt(main.head);
	const quotes = quotesRe.exec(line.text)![0].length;
	const m = letterLineRe.exec(line.text.slice(quotes));
	if (!m || m[4] == null || !letteredAt(state, line.number) || fenceAround(state) || quoteAt(state)) return null;
	const mark = quotes + m[1].length;
	return { line, quotes, mark, words: mark + m[2].length + 1 + m[4].length, at: main.head - line.from };
}

/** Enter in an item with a letter: the next one, as the bullets and the numbers have from Markdown's own keys. */
function continueLetters(view: EditorView): boolean {
	const item = letterItem(view.state);
	if (!item || item.at < item.words) return false;
	const { line, quotes } = item;
	const insert = `\n${line.text.slice(0, quotes)}${nextItem(line.text.slice(quotes))}`;
	const { head } = view.state.selection.main;
	view.dispatch({ changes: { from: head, insert }, selection: { anchor: head + insert.length }, scrollIntoView: true, userEvent: 'input' });
	return true;
}

/** Backspace just before its words: they are a line of words, no more an item. */
function deleteLetter(view: EditorView): boolean {
	const item = letterItem(view.state);
	if (!item || item.at !== item.words) return false;
	view.dispatch({ changes: { from: item.line.from + item.mark, to: item.line.from + item.words }, scrollIntoView: true, userEvent: 'delete.backward' });
	return true;
}

const formatKeys = [
	{ key: 'Mod-b', run: (view: EditorView) => format(view, { mark: 'bold' }), preventDefault: true },
	{ key: 'Mod-i', run: (view: EditorView) => format(view, { mark: 'italic' }), preventDefault: true },
	{ key: 'Mod-u', run: (view: EditorView) => format(view, { mark: 'underline' }), preventDefault: true }
];

/** Moving a line up from the first one, or down from the last, does nothing: the browser would scroll the page away. */
const atTheEdge = ['Alt-ArrowUp', 'Alt-ArrowDown'].map((key) => ({ key, run: (view: EditorView) => !view.state.readOnly }));

/** How the text looks: Live, or its Markdown as it is written, highlighted. */
const look = new Compartment();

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

/** Whether [items], lines that start with a letter, are a list: from "a" now, or before [tr], which took the "a" away. */
function countsLetters(tr: Transaction, text: (i: number) => string, items: number[]): boolean {
	if (items.some((i) => numberedItem(text(i))!.number === 1)) return true;
	const old = tr.startState.doc;
	const line = (i: number) => old.line(i + 1).text;
	const at = old.lineAt(tr.changes.invertedDesc.mapPos(tr.newDoc.line(items[0] + 1).from, 1)).number - 1;
	return numberedList(line, old.lines, at)?.some((i) => numberedItem(line(i))!.letters && numberedItem(line(i))!.number === 1) ?? false;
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
		// in a quote a number is of its words, and in a callout's code of the code
		if (/^[ \t]*>/.test(first.text) && (!calloutOf(text, doc.lines, items[0]) || blockInCallout(doc, items[0] + 1))) continue;
		const item = numberedItem(first.text)!;
		// letters always count from "a"
		if (item.letters && !countsLetters(tr, text, items)) continue;
		for (const c of renumbered(text, items, item.letters ? 1 : listStart(tr, first.from, item))) {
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
	/** Goes to [line] (from 0): the cursor at its start, the line at the top. */
	goTo(line: number): void;
	place(): EditorPlace;
	/** What the bar asks for, done where the cursor is, the focus back in the editor. */
	format(command: FormatCommand): void;
	/**
	 * The text becomes [next] in one step that Ctrl Z takes back (a part's editor wrote it), the cursor at [cursor] or
	 * by the words it was by; the focus back in the editor if [focus].
	 */
	edit(next: string, cursor?: number, focus?: boolean): void;
	/** Live, with what it asks the page for; or Markdown as it is written (null). */
	setLive(handlers: LiveHandlers | null): void;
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
	/** Live (the note drawn as it is written), with what it asks the page for; null: Markdown as it is written. */
	live: LiveHandlers | null = null,
	/** False: locked, only read. */
	editable = true,
	formatMenu?: {
		open(point: { x: number; y: number }, state: FormatState): void;
		/** Another menu, of a table's rows and columns. */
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
	if (/`|~~~|\$\$/.test(text)) void document.fonts?.load(`1em ${getComputedStyle(parent).getPropertyValue('--code-font') || 'monospace'}`).catch(() => {});
	const lookOf = (handlers: LiveHandlers | null): Extension => handlers ? liveLook(handlers, formatMenu?.isOpen) : [syntaxHighlighting(highlight), codeInMarkdown];
	function showMenu(view: EditorView, mouse?: MouseEvent) {
		if (!formatMenu) return false;
		const point = formatTarget(view, mouse);
		if (!point) return false;
		formatMenu.open(point, formatState(view));
		return true;
	}
	/** The menu of the block selected by its handle: what can be done to it whole. */
	function showBlockMenu(view: EditorView, at: { x: number; y: number }) {
		const callout = calloutsOver(view.state).length > 0;
		const alone = isPictureSelection(view.state) || underTable(view.state) != null;
		formatMenu?.show({
			...at,
			label: 'Block',
			items: [
				...(callout || !alone ? [{ label: callout ? 'Remove callout' : 'Callout', icon: 'info', onclick: () => void (format(view, { block: 'callout' }), view.focus()) }, { kind: 'rule' as const }] : []),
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
				// before Live's, which puts the ">" of a callout on the lines
				indentPasted,
				look.of(lookOf(live)),
				...(formatMenu ? [tableMenus.of(formatMenu), blockMenu.of(showBlockMenu)] : []),
				wrapOnType,
				dollarsPut,
				dollarOnType,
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
						if (pasteBlock(view, e.clipboardData)) {
							e.preventDefault();
							return true;
						}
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
				Prec.highest(keymap.of([{ key: 'Enter', run: lineInCode }, { key: 'Enter', run: leavePrice }, { key: 'Enter', run: lineInQuote, shift: (v) => lineInQuote(v, false) }, { key: 'Enter', run: exitEmptyList }, { key: 'Enter', run: continueLetters }, { key: 'Backspace', run: deleteDollars }, { key: 'Backspace', run: deleteLetter }])),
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
		else if (shorter) cellInSight(view);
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
		goTo(line) {
			const to = view.state.doc.line(Math.min(Math.max(0, line), view.state.doc.lines - 1) + 1);
			// the first line is the top of the page, with the title over it
			const first = to.number === 1;
			view.dispatch({ selection: { anchor: to.from }, effects: first ? [] : EditorView.scrollIntoView(to.from, { y: 'start', yMargin: 4 }) });
			if (first) scrollBox().scrollTop = 0;
			// locked, only read: no cursor to put there
			if (view.state.facet(EditorView.editable)) view.focus();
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
		setLive(handlers) {
			view.dispatch({ effects: look.reconfigure(lookOf(handlers)) });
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
			if (underLast(view, y)) return;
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
			if (inTable(view.state)) {
				view.dispatch({ selection: { anchor: f, head: t } });
				if (writeInCell(view, insert)) return;
			}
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
