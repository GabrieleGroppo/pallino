import { EditorState, Facet, Prec, StateEffect, StateField, Transaction, type Extension, type Line, type Range, type Text } from '@codemirror/state';
import { isolateHistory } from '@codemirror/commands';
import { Decoration, EditorView, ViewPlugin, WidgetType, keymap, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { blockEmbed, keepsBlocks, liveBlocks, liveLine, type Embed, type LiveBlock, type LiveLine } from '$lib/logic/notes/liveMarkdown';
import { bulletLineRe, headingLineRe, noteReferences, numberedLineRe } from '$lib/logic/notes/markdownBlocks';
import { calloutLook, calloutTitle } from '$lib/logic/notes/callouts';
import { drawBlock, parseNote, type DrawnBlock as NoteBlock } from '$lib/logic/notes/preview';
import { toggleTodoLine } from '$lib/logic/notes/NoteLanguage';
import { captionPicture, imageLineRe, pictureWidth, resizePicture, unescapeCaption } from '$lib/logic/notes/noteImages';
import { isLettered, letterLineRe } from '$lib/logic/notes/letteredLists';
import { indentWidth, itemsOver, nextItem, pictureLevel, pictureStep } from '$lib/logic/notes/pictureIndent';
import { hasListTools, isDoneLast, isDoneLastLine, isItemLine, noteLists, tickedTodo, type NoteList } from '$lib/logic/notes/noteLists';
import { TASK_REF_OPEN, caretOffTaskLines, refsAsTodosIn, taskRefs } from '$lib/logic/notes/noteTaskRefs';
import type { TaskId } from '$lib/data/ids';
import { createRawSnippet, flushSync, mount, unmount } from 'svelte';
import NoteTaskBlock from './NoteTaskBlock.svelte';
import NotePicture from './NotePicture.svelte';
import NoteDiagram from './NoteDiagram.svelte';
import MarkdownBlock from './MarkdownBlock.svelte';
import { picturesContext, type NotePictures } from './pictures';
import type { NoteTaskActions } from './noteTasks.svelte';
import { PATHS } from '$lib/ui/components/Icon.svelte';
import { inlinePlainText, inlineSegments, NO_REFERENCES, type References } from '$lib/logic/notes/markdownInline';
import { colourCode, languageCame, languages } from './codeLook';
import { hasLanguage } from './codeLanguages';
import { build as buildInline } from './Inline.svelte';
import { drawFormula } from './math';
import { pickedBlock } from './blockPick';
import { remeasure } from './steady';
import { TableWidget, enterTable, inCells, tables } from './tables';
import { textOf } from './docText';

/*
 * Live (ui/notes/LiveMarkdownLook.kt, LiveEmbeds.kt): the note drawn as it is written, in CodeMirror's decorations.
 * The text stays the one written; what LiveMarkdown says a line holds is drawn over it: its marks out of sight (faint
 * on the lines with the cursor, while the editor has the focus), a bullet's "•", a to-do's box to tick, a quote's bar,
 * a rule's line. Code blocks keep their editor lines and typography even while locked. Diagrams and formulas are
 * drawn whole until the cursor enters them, and a formula of its own lines is also drawn beneath its source.
 * Tables are drawn whole and written in their cells (tables.ts); one written by hand stays as it is written until the
 * cursor leaves it.
 *
 * Locked (EditorView.editable false) it is the note's only view to read: no line shows its marks, whatever the
 * selection; a click opens a link, ticks a to-do, folds a callout, and changes nothing else.
 *
 * Only the lines in sight are decorated, so a note of 150 KB types as a short one; the blocks are found in the whole
 * text, once for each change. What is drawn on lines of its own has no margin, only padding: CodeMirror measures a
 * block by its box, and a margin would put each click under it on a line further down.
 */

/** What Live asks the note's page for. */
export interface LiveHandlers {
	/** Opens the list in its panel. */
	list?(list: NoteList): void;
	/** The tasks of the note's blocks ("[[ts:<id>|Title]]"), drawn as the tasks themselves; without, their lines as written. */
	tasks?: NoteTaskActions;
	/** The note's pictures ("![caption](img/….webp)" on a line of its own), drawn as they are; without, as written. */
	pictures?: NotePictures | null;
}

export const liveHandlers = Facet.define<LiveHandlers, LiveHandlers | null>({ combine: (v) => v[0] ?? null });

// ---- whether the editor has the focus: only then has a line the cursor ----

const focusEffect = StateEffect.define<boolean>();
const focusField = StateField.define<boolean>({
	create: () => false,
	update(v, tr) {
		for (const e of tr.effects) if (e.is(focusEffect)) v = e.value;
		return v;
	}
});

/** Whether the text can be written in: locked, it is only read. */
const writable = (state: EditorState) => state.facet(EditorView.editable);

// Keep the layout fixed from mouse down to mouse up, including a drag released outside the editor.
// Revealing Markdown in the middle of a selection moved the words under the pointer.
const pointerEffect = StateEffect.define<boolean>();
// words dragged elsewhere end with a drop or "dragend", and no "mouseup"
const ENDS = ['mouseup', 'dragend', 'drop', 'blur', 'keydown'] as const;
const selecting = ViewPlugin.fromClass(class {
	private down = false;
	private gone = false;
	constructor(readonly view: EditorView) {
		// Live chosen while writing: the focus was there before it was looked at
		queueMicrotask(() => this.wake());
	}
	start() {
		this.stop();
		this.down = true;
		const win = this.view.dom.ownerDocument.defaultView!;
		for (const type of ENDS) win.addEventListener(type, this.finish, true);
		win.addEventListener('mousemove', this.moved, true);
		this.view.dispatch({ effects: pointerEffect.of(true) });
	}
	finish = (e?: Event) => {
		// the window's own blur: that of what had the focus until this press comes here too, as the drag begins
		if (!this.down || (e?.type === 'blur' && e.target !== this.view.dom.ownerDocument.defaultView)) return;
		this.stop();
		this.view.dispatch({ effects: pointerEffect.of(false) });
	};
	// the button let go where nothing said so
	private moved = (e: MouseEvent) => {
		if (!(e.buttons & 1)) this.finish();
	};
	/**
	 * The marks follow the cursor whenever the editor has the focus, whatever was missed. Never as a key goes down: a line
	 * drawn again while Firefox writes in it loses the space typed at its end.
	 */
	wake() {
		if (!this.gone && this.view.hasFocus && !this.view.state.field(focusField, false)) this.view.dispatch({ effects: focusEffect.of(true) });
	}
	// a focus lost and found again at once (a double click beside the text) may be told as lost only
	update(u: ViewUpdate) {
		if (u.view.hasFocus && !u.state.field(focusField, false)) queueMicrotask(() => this.wake());
	}
	private stop() {
		this.down = false;
		const win = this.view.dom.ownerDocument.defaultView;
		for (const type of ENDS) win?.removeEventListener(type, this.finish, true);
		win?.removeEventListener('mousemove', this.moved, true);
	}
	destroy() {
		this.gone = true;
		this.stop();
	}
}, {
	eventHandlers: {
		mousedown(e, view) {
			if (e.button === 0 && writable(view.state) && view.contentDOM.contains(e.target as Node)) this.start();
		}
	}
});

const reveal = StateField.define<{ held: boolean; line: number | null }>({
	create: () => ({ held: false, line: null }),
	update(previous, tr) {
		let held = previous.held;
		for (const e of tr.effects) if (e.is(pointerEffect)) held = e.value;
		const state = tr.state;
		const sel = state.selection.main;
		let line = previous.line;
		// a block selected as a whole stays drawn
		if (!writable(state) || !state.field(focusField) || state.field(pickedBlock, false)) line = null;
		else if (tr.docChanged || (!held && sel.empty)) line = state.doc.lineAt(sel.head).number - 1;
		else if (!held) {
			// words selected in one paragraph show its marks; a selection of more leaves the lines as they are, and a
			// picture stays drawn
			const first = state.doc.lineAt(sel.from);
			if (sel.to <= Math.min(first.to + 1, state.doc.length) && !imageLineRe.test(first.text)) line = first.number - 1;
		}
		return held === previous.held && line === previous.line ? previous : { held, line };
	}
});

function revealChanged(tr: Transaction) {
	return tr.reconfigured || tr.startState.field(reveal).line !== tr.state.field(reveal).line;
}

// ---- the blocks, in the whole text ----

interface Blocks {
	blocks: LiveBlock[];
	refs: References;
}

function readBlocks(state: EditorState): Blocks {
	const text = textOf(state.doc);
	return { blocks: liveBlocks(text.split('\n')), refs: text.includes(']:') ? noteReferences(text) : NO_REFERENCES };
}

/** A line written in: which one (from 0), what it was and what it is. */
interface LineChange {
	n: number;
	before: string;
	after: string;
}

const lineChangesOf = new WeakMap<Transaction, LineChange[] | null>();

/**
 * The lines [tr] writes in, when it leaves every line where it is, as most keys do: what is drawn elsewhere stays, and
 * a long note isn't read again at each key. null when a line comes or goes.
 */
function lineChanges(tr: Transaction): LineChange[] | null {
	let out = lineChangesOf.get(tr);
	if (out === undefined) {
		const found: LineChange[] = [];
		const { doc } = tr.startState;
		let kept = doc.lines === tr.newDoc.lines;
		if (kept) tr.changes.iterChanges((fromA, toA, fromB, _toB, inserted) => {
			if (!kept) return;
			const was = doc.lineAt(fromA);
			if (toA > was.to || inserted.lines > 1) kept = false;
			else found.push({ n: was.number - 1, before: was.text, after: tr.newDoc.lineAt(fromB).text });
		});
		lineChangesOf.set(tr, (out = kept ? found : null));
	}
	return out;
}

/** The block line [n] (from 0) is in, if any. */
function blockAt(blocks: LiveBlock[], n: number): LiveBlock | undefined {
	let lo = 0, hi = blocks.length;
	while (lo < hi) {
		const mid = (lo + hi) >> 1;
		if (blocks[mid].to < n) lo = mid + 1;
		else hi = mid;
	}
	return blocks[lo]?.from <= n ? blocks[lo] : undefined;
}

/** Whether [tr] can have changed the blocks, or the links the note defines. */
function structural(tr: Transaction, { blocks }: Blocks): boolean {
	const lines = lineChanges(tr);
	return !lines || lines.some(({ n, before, after }) => {
		const b = blockAt(blocks, n);
		return !keepsBlocks(before, after, b?.kind === 'table' && n > b.from + 1);
	});
}

const blocksField = StateField.define<Blocks>({
	create: readBlocks,
	update: (v, tr) => (tr.docChanged && structural(tr, v) ? readBlocks(tr.state) : v)
});

/**
 * Block [b] as an embed. Only its own lines are read (blockEmbed reads nothing else), their places moved back to the
 * whole text's: reading the text from its start for each block made a note of many blocks quadratic (900 ms to open
 * a note of 150 KB with the CPU 4× slower).
 */
function embedOf(state: EditorState, b: LiveBlock): Embed {
	const doc = state.doc;
	const base = doc.line(b.from + 1).from;
	const e = blockEmbed(
		doc.sliceString(base, doc.line(b.to + 1).to),
		b,
		(n) => doc.line(n + 1).from - base,
		(n) => doc.line(n + 1).to - base
	);
	return { ...e, start: e.start + base, end: e.end + base, innerStart: e.innerStart + base, innerEnd: e.innerEnd + base };
}

/** Whether [tr] changed the text between [from] and [to] (places after it). */
function changedIn(tr: Transaction, from: number, to: number): boolean {
	let hit = false;
	tr.changes.iterChangedRanges((_fa, _ta, fb, tb) => {
		if (fb <= to && tb >= from) hit = true;
	});
	return hit;
}

/** Whether [tr] pasted all that is between [from] and [to] (places after it): a table copied from elsewhere, say. */
function pastedWhole(tr: Transaction | null, from: number, to: number): boolean {
	if (!tr?.isUserEvent('input.paste')) return false;
	let whole = false;
	tr.changes.iterChangedRanges((_fa, _ta, fb, tb) => {
		if (fb <= from && tb >= to) whole = true;
	});
	return whole;
}

// ---- the blocks drawn whole ----

/** The blocks drawn whole, and the tables among them: the cursor goes in those from an end of them. */
interface Drawn {
	deco: DecorationSet;
	tables: DecorationSet;
}

/**
 * The closed diagrams, formulas and tables drawn whole. A diagram or formula shows its source under the cursor.
 * A table written by hand (the text changed there, or it was shown as written already) stays as it is written, and one
 * drawn stays drawn, the cursor going in its cells: so does one changed in them, or by another tab.
 */
function drawn(state: EditorState, before: DecorationSet | null, tr: Transaction | null): Drawn {
	const out: Range<Decoration>[] = [];
	const tables: Range<Decoration>[] = [];
	for (const b of state.field(blocksField).blocks) {
		const d = drawnOne(state, b, before, tr);
		if (!d) continue;
		out.push(d);
		if (b.kind === 'table') tables.push(d);
	}
	return { deco: Decoration.set(out, true), tables: Decoration.set(tables) };
}

/** Block [b] drawn whole, or null when it is shown as it is written. */
function drawnOne(state: EditorState, b: LiveBlock, before: DecorationSet | null, tr: Transaction | null): Range<Decoration> | null {
	if (!b.closed || b.kind === 'code') return null;
	const active = state.field(reveal).line;
	const start = state.doc.line(b.from + 1).from;
	const end = state.doc.line(b.to + 1).to;
	const here = active != null && active <= b.to && active >= b.from;
	// written as it is, on its background; drawn in its place once the cursor leaves it
	if (here && b.kind !== 'table') return null;
	if (here && tr?.effects.some((e) => e.is(asMarkdown))) return null;
	if (here && !tr?.effects.some((e) => e.is(inCells)) && tr?.annotation(Transaction.addToHistory) !== false && !pastedWhole(tr, start, end)) {
		let was = false;
		before?.between(start, end, (f, t) => {
			if (f === start && t === end) was = true;
		});
		if (!was || (tr?.docChanged && changedIn(tr, start, end))) return null;
	}
	const e = embedOf(state, b);
	// a formula with nothing in it yet has nothing to draw
	if (b.kind === 'math' && e.source.trim() === '') return null;
	const widget = e.kind === 'table' ? new TableWidget(e.source) : new EmbedWidget(e.kind, e.source, e.info);
	return Decoration.replace({ widget, block: true }).range(start, end);
}

/**
 * What [value] draws after [tr], which left the blocks on their lines: only those it wrote in are drawn again. null
 * when the block of the cursor may change without being written in: then all of them are looked at.
 */
function drawnAgain(value: Drawn, tr: Transaction): Drawn | null {
	const lines = lineChanges(tr);
	const { blocks } = tr.state.field(blocksField);
	if (!lines || blocks !== tr.startState.field(blocksField).blocks) return null;
	const written = new Set(lines.map(({ n }) => blockAt(blocks, n)));
	const active = tr.state.field(reveal).line;
	const here = active == null ? undefined : blockAt(blocks, active);
	if (here && !written.has(here) && tr.effects.some((e) => e.is(inCells) || e.is(asMarkdown))) return null;
	let deco = value.deco.map(tr.changes);
	let tables = value.tables.map(tr.changes);
	const before = deco;
	for (const b of written) {
		if (!b) continue;
		const from = tr.state.doc.line(b.from + 1).from;
		const to = tr.state.doc.line(b.to + 1).to;
		const d = drawnOne(tr.state, b, before, tr);
		const again = { filterFrom: from, filterTo: to, filter: (f: number, t: number) => t < from || f > to };
		deco = deco.update({ ...again, add: d ? [d] : [] });
		tables = tables.update({ ...again, add: d && b.kind === 'table' ? [d] : [] });
	}
	return { deco, tables };
}

const redraw = StateEffect.define<null>();
/** The table the cursor is put in shown as it is written. */
const asMarkdown = StateEffect.define<null>();

const drawnField = StateField.define<Drawn>({
	create: (state) => drawn(state, null, null),
	update(value, tr) {
		const focus = tr.reconfigured || tr.effects.some((e) => e.is(focusEffect) || e.is(redraw));
		if (!tr.docChanged && !focus && !revealChanged(tr)) return value;
		// Moving through a locked note and ticking a box leave every fenced block intact.
		if (!focus && tr.state.readOnly && tr.startState.field(blocksField) === tr.state.field(blocksField)) {
			if (!tr.docChanged) return value;
			let inside = false;
			tr.changes.iterChangedRanges((from, to) => value.deco.between(from, to, () => { inside = true; }));
			if (!inside) return { deco: value.deco.map(tr.changes), tables: value.tables.map(tr.changes) };
		}
		return (!focus && !revealChanged(tr) && drawnAgain(value, tr)) || drawn(tr.state, value.deco.map(tr.changes), tr);
	},
	provide: (f) => [EditorView.decorations.from(f, (v) => v.deco), EditorView.atomicRanges.of((view) => view.state.field(f).tables)]
});

// ---- the tasks in the note, as blocks (NoteTaskRefs.kt, LiveEmbeds.kt) ----

/** A task's line, drawn as the task (NoteTaskBlock): mounted when it comes in sight, gone with it. */
class TaskBlockWidget extends WidgetType {
	private mounted: Record<string, unknown> | null = null;
	constructor(
		readonly id: TaskId,
		readonly kept: string,
		readonly actions: NoteTaskActions
	) {
		super();
	}
	eq(o: TaskBlockWidget) {
		return o.id === this.id && o.kept === this.kept && o.actions === this.actions;
	}
	toDOM() {
		const at = document.createElement('div');
		at.className = 'cm-live-task';
		this.mounted = mount(NoteTaskBlock, { target: at, props: { id: this.id, kept: this.kept, actions: this.actions } });
		return at;
	}
	destroy() {
		if (this.mounted) void unmount(this.mounted);
		this.mounted = null;
	}
	ignoreEvent() {
		return true;
	}
}

/** The task lines of the text, out of code and tables: drawn whole, whatever the cursor does (it never stops on one). */
function taskBlocks(state: EditorState): DecorationSet {
	const actions = state.facet(liveHandlers)?.tasks;
	const text = textOf(state.doc);
	if (!actions || !text.includes(TASK_REF_OPEN)) return Decoration.none;
	const doc = state.doc;
	return Decoration.set(
		taskRefs(text).map((r) => {
			const line = doc.line(r.line + 1);
			return Decoration.replace({ widget: new TaskBlockWidget(r.id, r.title, actions), block: true }).range(line.from, line.to);
		})
	);
}

const taskField = StateField.define<DecorationSet>({
	create: taskBlocks,
	update(value, tr) {
		if (tr.effects.some((e) => e.is(redraw))) return taskBlocks(tr.state);
		if (!tr.docChanged) return value;
		const same = tr.startState.field(blocksField) === tr.state.field(blocksField)
			&& lineChanges(tr)?.every(({ before, after }) => !before.includes(TASK_REF_OPEN) && !after.includes(TASK_REF_OPEN));
		return same ? value.map(tr.changes) : taskBlocks(tr.state);
	},
	provide: (f) => [EditorView.decorations.from(f), EditorView.atomicRanges.of((view) => view.state.field(f))]
});

/** Whether line [n] (from 1) of [state] is a task's, drawn whole. */
function taskLineAt(state: EditorState, n: number): boolean {
	if (n < 1 || n > state.doc.lines) return false;
	const line = state.doc.line(n);
	let found = false;
	state.field(taskField).between(line.from, line.to, (f, t) => {
		if (f === line.from && t === line.to) found = true;
	});
	return found;
}

/**
 * The cursor never stops on a task's line, which has nothing written in it (caretOffTaskLines): it goes to the end of
 * the line over it or to the start of the line under it, a new one when the text ends there.
 */
const caretOffTasks = EditorState.transactionFilter.of((tr) => {
	if (tr.startState.readOnly || (!tr.selection && !tr.docChanged)) return tr;
	const state = tr.state;
	const sel = state.selection.main;
	if (!sel.empty || state.field(taskField, false) == null) return tr;
	const line = state.doc.lineAt(sel.head);
	if (!taskLineAt(state, line.number)) return tr;
	const off = caretOffTaskLines(textOf(state.doc), sel.head);
	if (!off) return tr;
	const [text, at] = off;
	const grown = text.length > state.doc.length;
	return [tr, { changes: grown ? { from: state.doc.length, insert: '\n' } : undefined, selection: { anchor: at }, sequential: true }];
});

/** Backspace at the start of the line under a task, or Delete at the end of the one over it: the block goes, the task staying. */
const taskKeys = keymap.of([
	{
		key: 'Backspace',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (state.readOnly || !sel.empty) return false;
			const line = state.doc.lineAt(sel.head);
			if (sel.head !== line.from || !taskLineAt(state, line.number - 1)) return false;
			const above = state.doc.line(line.number - 1);
			view.dispatch({ changes: { from: above.from, to: line.from }, selection: { anchor: above.from }, userEvent: 'delete' });
			return true;
		}
	},
	{
		key: 'Delete',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (state.readOnly || !sel.empty) return false;
			const line = state.doc.lineAt(sel.head);
			if (sel.head !== line.to || !taskLineAt(state, line.number + 1)) return false;
			const below = state.doc.line(line.number + 1);
			view.dispatch({ changes: { from: line.to, to: below.to }, userEvent: 'delete' });
			return true;
		}
	}
]);

/** What is copied of a note is the to-do its tasks stand for, "- [ ] Title": for other apps (refsAsTodosIn). */
const copyTasksAsTodos = EditorView.clipboardOutputFilter.of((text, state) => {
	const actions = state.facet(liveHandlers)?.tasks;
	return refsAsTodosIn(text, (id) => actions?.task(id)?.done);
});

// ---- callouts ("> [!TIP] Title"), in their box (MarkdownBlock's, CalloutBlock.kt) ----

/** A callout: its lines (from 0, both included), its kind, title and fold; where its title starts. */
interface CalloutBox {
	from: number;
	to: number;
	kind: string;
	title: string;
	fold: '+' | '-' | null;
	titleAt: number;
	/** The code blocks, formulas and tables written in it, on the note's own lines. */
	blocks: LiveBlock[];
	/** Those of its lines that are drawn whole, from one to the other: a formula, a diagram, a table, a picture. */
	parts: { from: number; to: number }[];
}

const calloutHeadRe = /^( {0,3}>[ \t]?)(\[!([\p{L}][\p{L}\p{N}_-]*)\]([+-]?)[ \t]*)(.*)$/u;
const quoteStartRe = /^ {0,3}>/;

function readCallouts(state: EditorState): CalloutBox[] {
	const doc = state.doc;
	if (!textOf(doc).includes('[!')) return [];
	const { blocks } = state.field(blocksField);
	let block = 0;
	const out: CalloutBox[] = [];
	let open: CalloutBox | null = null;
	for (let n = 0; n < doc.lines; n++) {
		if (blocks[block]?.from === n) {
			n = blocks[block++].to;
			open = null;
			continue;
		}
		const t = doc.line(n + 1).text;
		if (!t.includes('>')) {
			open = null;
			continue;
		}
		const m = t.length < 2000 ? calloutHeadRe.exec(t) : null;
		if (m) {
			open = { from: n, to: n, kind: m[3].toUpperCase(), title: m[5].trim(), fold: (m[4] || null) as '+' | '-' | null, titleAt: m[1].length + m[2].length, blocks: [], parts: [] };
			out.push(open);
		} else if (open && quoteStartRe.test(t)) open.to = n;
		else open = null;
	}
	for (const c of out) readInside(state, c);
	return out;
}

/** The blocks and the pictures written in callout [c], as they would be without its ">". */
function readInside(state: EditorState, c: CalloutBox) {
	const lines: string[] = [];
	for (let n = c.from + 1; n <= c.to; n++) lines.push(calloutLine(state.doc.line(n + 1).text));
	if (!lines.some((l) => /`{3}|~{3}|\$\$|\||\]\(img\//.test(l))) return;
	const first = c.from + 1;
	c.blocks = liveBlocks(lines).map((b) => ({ ...b, from: b.from + first, to: b.to + first }));
	c.parts = c.blocks.filter((b) => b.closed && b.kind !== 'code' && !(b.kind === 'math' && b.to === b.from + 1)).map(({ from, to }) => ({ from, to }));
	if (state.facet(liveHandlers)?.pictures) lines.forEach((l, i) => {
		const n = i + first;
		if (l.includes('](img/') && imageLineRe.test(l) && !c.blocks.some((b) => b.from <= n && n <= b.to)) c.parts.push({ from: n, to: n });
	});
	c.parts.sort((a, b) => a.from - b.from);
}

/** The code block, formula or table line [n] (from 0) of callout [c] is in. */
const blockInside = (c: CalloutBox, n: number) => c.blocks.find((b) => b.from <= n && n <= b.to);

/** A line of a callout without its ">". */
const calloutLine = (text: string) => text.slice(quoteMarkRe.exec(text)?.[0].length ?? 0);

// Normal typing after a quote marker leaves the boxes and their line numbers intact.
// A line break, a header, or changing the prefix can split a box or join two of them.
function touchesCallouts(tr: Transaction): boolean {
	let found = false;
	tr.changes.iterChanges((from, to, next, _end, inserted) => {
		if (found) return;
		const before = tr.startState.doc.lineAt(from);
		if (inserted.lines > 1 || to > before.to) {
			found = true;
			return;
		}
		const after = tr.newDoc.lineAt(next);
		const mark = quoteMarkRe.exec(before.text)?.[0];
		found = mark !== quoteMarkRe.exec(after.text)?.[0]
			|| calloutHeadRe.test(before.text) || calloutHeadRe.test(after.text)
			// a fence, a table's row or a picture in it
			|| (mark != null && (!keepsBlocks(before.text, after.text) || before.text.includes('](img/') || after.text.includes('](img/')));
	});
	return found;
}

const calloutsField = StateField.define<CalloutBox[]>({
	create: readCallouts,
	update: (v, tr) => tr.docChanged && (touchesCallouts(tr) || tr.startState.field(blocksField) !== tr.state.field(blocksField)) ? readCallouts(tr.state) : v
});

/** The callout around line [n] (from 0), if any. */
function calloutAt(state: EditorState, n: number): CalloutBox | undefined {
	const boxes = state.field(calloutsField, false) ?? [];
	let lo = 0, hi = boxes.length;
	while (lo < hi) {
		const mid = (lo + hi) >> 1;
		if (boxes[mid].to < n) lo = mid + 1;
		else hi = mid;
	}
	return boxes[lo]?.from <= n ? boxes[lo] : undefined;
}

// Follow the same caret as inline Markdown so a drag keeps the layout it started with.
function activeCallout(state: EditorState) {
	const line = state.field(reveal).line;
	return line == null ? undefined : calloutAt(state, line);
}

/** A callout opened or closed by its chevron: the line of its head (from 0). */
const foldEffect = StateEffect.define<number>();
/** The callouts opened or closed here, by the line of their head; the others as written ("[!TIP]-" closed). */
const foldsField = StateField.define<Map<number, boolean>>({
	create: () => new Map(),
	update(v, tr) {
		// Inserting a paragraph above an open callout must not close it or transfer its state to another box.
		if (tr.docChanged && v.size) {
			const moved = new Map<number, boolean>();
			for (const [n, folded] of v) {
				const pos = tr.changes.mapPos(tr.startState.doc.line(n + 1).from, 1);
				const next = tr.newDoc.lineAt(pos).number - 1;
				const box = calloutAt(tr.state, next);
				if (box?.from === next && box.fold && box.fold === calloutAt(tr.startState, n)?.fold) moved.set(next, folded);
			}
			v = moved;
		}
		for (const e of tr.effects) {
			if (!e.is(foldEffect)) continue;
			const box = tr.state.field(calloutsField).find((c) => c.from === e.value);
			if (!box) continue;
			v = new Map(v);
			v.set(e.value, !(v.get(e.value) ?? box.fold === '-'));
		}
		return v;
	}
});

function svgIcon(name: string, size: number): SVGSVGElement {
	const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
	svg.setAttribute('viewBox', '0 0 24 24');
	svg.setAttribute('width', String(size));
	svg.setAttribute('height', String(size));
	svg.setAttribute('aria-hidden', 'true');
	// the paths are Icon.svelte's own constants, never text from a note
	svg.innerHTML = PATHS[name] ?? '';
	return svg;
}

/** The mark of a callout's line. A tab just after it is the line's own: code is that far in. */
const quoteMarkRe = /^ {0,3}> ?/u;

/** Lines of a callout drawn as the blocks they are (MarkdownBlock), in [at]; the editor told as their size changes. */
class CalloutBody {
	private readonly blocks: Record<string, unknown>[] = [];
	private readonly resized: ResizeObserver;
	constructor(view: EditorView, at: HTMLElement, lines: string, refs: References, ontodo?: (line: number) => void) {
		const pictures = view.state.facet(liveHandlers)?.pictures;
		const context = pictures ? picturesContext(pictures) : undefined;
		const written = lines.split('\n');
		for (const b of parseNote(lines).blocks) {
			const row = document.createElement('div');
			// the empty lines above it, as tall as they are while the callout is written
			let blank = 0;
			while (b.line - blank > 0 && written[b.line - blank - 1].trim() === '') blank++;
			if (blank > 0) row.style.paddingTop = `${blank * 1.55}em`;
			at.append(row);
			const block: NoteBlock = drawBlock(b, refs);
			this.blocks.push(mount(MarkdownBlock, { target: row, props: { block, folded: false, onfold: () => {}, ontodo }, context }));
		}
		// whole at once: its last touches (the look of a table, a formula) a moment later changed its height while the page
		// scrolled, and what was being read moved
		flushSync();
		this.resized = new ResizeObserver(() => remeasure(view));
		this.resized.observe(at);
	}
	destroy() {
		this.resized.disconnect();
		for (const b of this.blocks) void unmount(b);
	}
}

/** A formula, a diagram, a table or a picture in a callout, drawn whole while the callout isn't the one being written. */
class CalloutPart extends WidgetType {
	private body: CalloutBody | null = null;
	constructor(
		readonly lines: string,
		readonly tone: string,
		readonly last: boolean,
		readonly refs: References
	) {
		super();
	}
	eq(o: CalloutPart) {
		return o.lines === this.lines && o.tone === this.tone && o.last === this.last && o.refs === this.refs;
	}
	get estimatedHeight() {
		return this.lines.includes('](img/') ? 320 : this.lines.split('\n').length * 30 + 10;
	}
	toDOM(view: EditorView) {
		const at = document.createElement('div');
		at.className = `cm-live-callout cm-live-callout-part tone-${this.tone}${this.last ? ' cm-live-callout-last' : ''}`;
		this.body = new CalloutBody(view, at, this.lines, this.refs);
		at.addEventListener('mousedown', (e) => {
			if (e.button !== 0) return;
			e.preventDefault();
			const line = view.state.doc.lineAt(view.posAtDOM(at));
			view.dispatch({ selection: { anchor: line.to }, userEvent: 'select.pointer' });
			view.focus();
		});
		return at;
	}
	destroy() {
		this.body?.destroy();
		this.body = null;
	}
	ignoreEvent() {
		return true;
	}
}

/**
 * A callout drawn whole, as the preview draws it (MarkdownBlock): its box in its kind's colours, its head (a button
 * that opens and closes it when it folds) and its lines. Only used when locked.
 */
class CalloutWidget extends WidgetType {
	constructor(
		readonly kind: string,
		readonly title: string,
		readonly fold: '+' | '-' | null,
		readonly lines: string,
		readonly folded: boolean,
		readonly refs: References
	) {
		super();
	}
	private body: CalloutBody | null = null;
	destroy() {
		this.body?.destroy();
		this.body = null;
	}
	eq(o: CalloutWidget) {
		return o.kind === this.kind && o.title === this.title && o.fold === this.fold && o.lines === this.lines && o.folded === this.folded && o.refs === this.refs;
	}
	get estimatedHeight() {
		return 54 + (this.folded || this.lines === '' ? 0 : this.lines.split('\n').length * 28);
	}
	toDOM(view: EditorView) {
		const look = calloutLook(this.kind);
		const wrap = document.createElement('div');
		wrap.className = 'cm-live-callout-wrap';
		const box = document.createElement('div');
		box.className = `cm-live-callout-box tone-${look.tone}`;
		box.dataset.callout = this.kind.toLowerCase();
		const head = document.createElement(this.fold ? 'button' : 'div');
		head.className = 'cm-live-callout-head';
		head.append(svgIcon(look.icon, 18));
		const title = document.createElement('span');
		title.className = 'cm-live-callout-title';
		buildInline(title, inlineSegments(calloutTitle({ kind: this.kind, title: this.title, fold: this.fold }), this.refs));
		head.append(title);
		const lineOfBox = () => view.state.doc.lineAt(view.posAtDOM(wrap)).number - 1;
		if (this.fold) {
			const b = head as HTMLButtonElement;
			b.type = 'button';
			b.setAttribute('aria-expanded', String(!this.folded));
			const chevron = document.createElement('span');
			chevron.className = 'cm-live-callout-chevron' + (this.folded ? '' : ' open');
			chevron.append(svgIcon('chevronDown', 16));
			b.append(chevron);
			b.addEventListener('mousedown', (e) => {
				e.preventDefault();
				e.stopPropagation();
			});
			b.addEventListener('click', (e) => {
				e.stopPropagation();
				view.dispatch({ effects: foldEffect.of(lineOfBox()) });
			});
		}
		box.append(head);
		if (!this.folded && this.lines !== '') {
			const text = document.createElement('div');
			text.className = 'cm-live-callout-text';
			// its blocks as the note's own: lists, to-dos to tick, headings, code, tables, formulas
			this.body = new CalloutBody(view, text, this.lines, this.refs, (line) => {
				const at = view.state.doc.line(lineOfBox() + line + 2);
				const words = calloutLine(at.text);
				view.dispatch({ changes: { from: at.to - words.length, to: at.to, insert: toggleTodoLine(words, 0) }, userEvent: 'input' });
			});
			box.append(text);
		}
		wrap.append(box);
		return wrap;
	}
	ignoreEvent() {
		return true;
	}
}

/** In Live only the marker is a widget. The title and body are real editor text, even before the first click. */
/** The button that folds or unfolds the callout whose first line [inside] is in. */
function foldToggle(view: EditorView, inside: HTMLElement, folded: boolean): HTMLButtonElement {
	const toggle = document.createElement('button');
	toggle.type = 'button';
	toggle.setAttribute('aria-label', folded ? 'Expand callout' : 'Collapse callout');
	toggle.setAttribute('aria-expanded', String(!folded));
	toggle.append(svgIcon('chevronDown', 16));
	toggle.addEventListener('mousedown', (e) => e.preventDefault());
	toggle.addEventListener('click', (e) => {
		e.preventDefault();
		e.stopPropagation();
		const line = view.state.doc.lineAt(view.posAtDOM(inside));
		view.dispatch({ effects: foldEffect.of(line.number - 1), selection: { anchor: line.to } });
		view.focus();
	});
	return toggle;
}

/** The fold of the callout being written, at the end of its first line: its Markdown stays as written before it. */
class CalloutFold extends WidgetType {
	constructor(readonly folded: boolean) {
		super();
	}
	eq(other: CalloutFold) {
		return other.folded === this.folded;
	}
	toDOM(view: EditorView) {
		const wrap = document.createElement('span');
		wrap.className = 'cm-callout-fold';
		wrap.append(foldToggle(view, wrap, this.folded));
		return wrap;
	}
	ignoreEvent() {
		return true;
	}
}

class CalloutMarker extends WidgetType {
	constructor(readonly kind: string, readonly placeholder: string, readonly folded: boolean | null) {
		super();
	}
	eq(other: CalloutMarker) {
		return other.kind === this.kind && other.placeholder === this.placeholder && other.folded === this.folded;
	}
	toDOM(view: EditorView) {
		const marker = document.createElement('span');
		marker.className = 'cm-callout-marker';
		marker.append(svgIcon(calloutLook(this.kind).icon, 18));
		if (this.placeholder) marker.dataset.placeholder = this.placeholder;
		const header = () => view.state.doc.lineAt(view.posAtDOM(marker));
		if (this.folded != null) marker.prepend(foldToggle(view, marker, this.folded));
		marker.addEventListener('mousedown', (e) => e.preventDefault());
		marker.addEventListener('click', () => {
			const line = header();
			const c = calloutAt(view.state, line.number - 1);
			if (c) view.dispatch({ selection: { anchor: line.from + c.titleAt } });
			view.focus();
		});
		return marker;
	}
}

function foldedCallout(state: EditorState, c: CalloutBox) {
	return c.fold != null && (state.field(foldsField).get(c.from) ?? c.fold === '-');
}

function calloutDecorations(state: EditorState): DecorationSet {
	const boxes = state.field(calloutsField);
	if (boxes.length === 0) return Decoration.none;
	const active = activeCallout(state);
	const { refs } = state.field(blocksField);
	const doc = state.doc;
	const out: Range<Decoration>[] = [];
	for (const c of boxes) {
		const folded = foldedCallout(state, c);
		if (!writable(state)) {
			const lines: string[] = [];
			for (let n = c.from + 1; n <= c.to; n++) lines.push(calloutLine(doc.line(n + 1).text));
			const widget = new CalloutWidget(c.kind, c.title, c.fold, lines.join('\n'), folded, refs);
			out.push(Decoration.replace({ widget, block: true }).range(doc.line(c.from + 1).from, doc.line(c.to + 1).to));
			continue;
		}
		const tone = calloutLook(c.kind).tone;
		const first = doc.line(c.from + 1);
		const last = folded ? c.from : c.to;
		// the box being written is its Markdown, as written: its ">" faint and aligned down its lines, no icon (LiveLines
		// marks them); the others have their icon and title in place of "> [!KIND]", their ">" out of sight
		if (c !== active) {
			const marker = new CalloutMarker(c.kind, c.title ? '' : calloutTitle(c), c.fold ? folded : null);
			out.push(Decoration.replace({ widget: marker }).range(first.from, first.from + c.titleAt));
		} else if (c.fold) out.push(Decoration.widget({ widget: new CalloutFold(folded), side: 1 }).range(first.to));
		if (folded && c.to > c.from) out.push(hidden.range(first.to, doc.line(c.to + 1).to));
		const parts = c === active || folded ? [] : c.parts;
		for (let n = c.from; n <= last; n++) {
			const line = doc.line(n + 1);
			const part = parts.find((p) => p.from === n);
			if (part) {
				const lines: string[] = [];
				for (let i = part.from; i <= part.to; i++) lines.push(calloutLine(doc.line(i + 1).text));
				const widget = new CalloutPart(lines.join('\n'), tone, part.to === last, refs);
				out.push(Decoration.replace({ widget, block: true }).range(line.from, doc.line(part.to + 1).to));
				n = part.to;
				continue;
			}
			let cls = `cm-live-callout tone-${tone}`;
			if (c === active) cls += ' cm-live-callout-written';
			if (n === c.from) cls += ' cm-live-callout-first';
			else if (c !== active) out.push(hidden.range(line.from, line.from + quoteMarkRe.exec(line.text)![0].length));
			if (n === last) cls += ' cm-live-callout-last';
			out.push(lineOf(cls).range(line.from));
		}
	}
	return Decoration.set(out, true);
}

const calloutDecoField = StateField.define<DecorationSet>({
	create: calloutDecorations,
	update(value, tr) {
		const again = tr.reconfigured || tr.effects.some((e) => e.is(foldEffect) || e.is(redraw))
			|| activeCallout(tr.startState) !== activeCallout(tr.state);
		if (!again) {
			if (!tr.docChanged) return value;
			if (writable(tr.state) && tr.startState.field(calloutsField) === tr.state.field(calloutsField)) return value.map(tr.changes);
		}
		return calloutDecorations(tr.state);
	},
	provide: (f) => [EditorView.decorations.from(f), EditorView.atomicRanges.of((view) => view.state.field(f))]
});

/** The title or body starts after its Markdown prefix. */
function calloutCursor(state: EditorState, head: number) {
	if (state.readOnly) return null;
	const line = state.doc.lineAt(head);
	const c = calloutAt(state, line.number - 1);
	if (!c) return null;
	const header = c.from === line.number - 1;
	const start = line.from + (header ? c.titleAt : quoteMarkRe.exec(line.text)![0].length);
	return { line, c, header, start, head };
}

const keepCalloutCursor = EditorState.transactionFilter.of((tr) => {
	if (!tr.selection && !tr.reconfigured && !tr.effects.some((e) => e.is(focusEffect))) return tr;
	const sel = tr.state.selection.main;
	const cursor = calloutCursor(tr.state, sel.from);
	// the first line of the box being written is its Markdown, "> [!KIND]" to be changed; on the others the cursor stays
	// after the ">", seen and aligned, so that Home, Backspace and a click by the margin keep the box whole
	if (!cursor || (cursor.header && cursor.c === activeCallout(tr.state))) return tr;
	const { start, head, c, header } = cursor;
	if (!sel.empty) {
		// Shift+Home and a drag to the left margin select just the words, keeping the prefix intact.
		if (!tr.isUserEvent('select') || (sel.from === 0 && sel.to === tr.newDoc.length)) return tr;
		if (sel.from >= start || calloutAt(tr.state, tr.newDoc.lineAt(sel.to).number - 1) !== c) return tr;
		const from = Math.min(start, sel.to);
		const selection = sel.anchor < sel.head ? { anchor: from, head: sel.to } : { anchor: sel.to, head: from };
		return [tr, { selection, sequential: true }];
	}
	if (!header && foldedCallout(tr.state, c)) {
		const last = tr.newDoc.line(c.to + 1);
		const after = last.to < tr.newDoc.length && tr.startState.selection.main.head < head;
		const anchor = after ? last.to + 1 : tr.newDoc.line(c.from + 1).to;
		return [tr, { selection: { anchor }, sequential: true }];
	}
	if (head >= start) return tr;
	return [tr, { selection: { anchor: start }, sequential: true }];
});

function calloutKey(view: EditorView, key: 'Enter' | 'Backspace' | 'Delete' | 'ArrowLeft') {
	const { state } = view;
	const sel = state.selection.main;
	if (!sel.empty && key !== 'Enter') return false;
	const cursor = calloutCursor(state, sel.from);
	if (!cursor || sel.from < cursor.start || (!sel.empty && calloutAt(state, state.doc.lineAt(sel.to).number - 1) !== cursor.c)) return false;
	const { line, c, header, start, head } = cursor;
	const last = c.to === line.number - 1;
	const blank = line.text.trim() === '>';
	const change = (from: number, to: number, insert: string) => {
		view.dispatch({
			changes: { from, to, insert }, selection: { anchor: from + insert.length },
			userEvent: insert ? 'input' : 'delete', scrollIntoView: true, annotations: isolateHistory.of('full')
		});
		return true;
	};
	if (key === 'Enter') {
		// Let Markdown's list commands continue and renumber items inside the quote.
		const code = blockInside(c, line.number - 1);
		// under the fence that opens a block, or over a table; in code it is lineInCode's (indent.ts)
		if (code && line.number - 1 < code.to) return change(head, sel.to, '\n> ');
		if (sel.empty && !header && /^\s*(?:[-+*]|(?:\d+|[a-c]?[a-z])[.)])\s/.test(line.text.slice(start - line.from))) return false;
		if (last && blank) return change(line.from, line.to, '');
		if (foldedCallout(state, c)) {
			const end = state.doc.line(c.to + 1).to;
			return change(end, end, '\n');
		}
		return change(head, sel.to, '\n> ');
	}
	if (key === 'Delete') {
		if (last || head !== line.to) return false;
		if (header) return true;
		const next = state.doc.line(line.number + 1);
		return change(head, next.from + quoteMarkRe.exec(next.text)![0].length, '');
	}
	if (head !== start) return false;
	if (header) {
		if (key === 'Backspace' && line.to === start && last) return change(line.from, start, '');
		return false;
	}
	if (key === 'Backspace') {
		if (blank && last) return change(line.from, line.to, '');
		if (line.number > c.from + 2) return change(line.from - 1, start, '');
	}
	if (line.from) view.dispatch({ selection: { anchor: line.from - 1 }, scrollIntoView: true });
	return true;
}

const calloutKeys = keymap.of((['Enter', 'Backspace', 'Delete', 'ArrowLeft'] as const).map((key) => ({
	key, run: (view) => calloutKey(view, key)
})));

const pasteInCallout = EditorView.clipboardInputFilter.of((text, state) => {
	if (!text.includes('\n')) return text;
	const { from, to } = state.selection.main;
	const cursor = calloutCursor(state, from);
	if (!cursor || from < cursor.start || calloutAt(state, state.doc.lineAt(to).number - 1) !== cursor.c) return text;
	return text.replace(/\n(?! {0,3}>)/g, '\n> ');
});

// ---- the pictures of the note, on lines of their own (NotePicture, as in the preview) ----

// A DOM node can outlive several equal decorations, including while its width is being changed.
const mountedPictures = new WeakMap<HTMLElement, { setWidth(value: number): void; setCaption(value: string): void }>();
const pictureSizes = new WeakMap<HTMLElement, ResizeObserver>();

class PictureWidget extends WidgetType {
	constructor(
		readonly path: string,
		readonly caption: string,
		readonly width: number,
		/** How deep it is under the items above it. */
		readonly level: number,
		readonly editable: boolean,
		readonly selected: boolean,
		readonly pictures: NotePictures
	) {
		super();
	}
	samePicture(o: PictureWidget) {
		return o.path === this.path && o.pictures === this.pictures && o.editable === this.editable;
	}
	eq(o: PictureWidget) {
		return this.samePicture(o) && this.caption === o.caption && this.width === o.width && this.level === o.level && this.selected === o.selected;
	}
	updateDOM(at: HTMLElement, view: EditorView, previous: this) {
		if (!this.samePicture(previous)) return false;
		at.classList.toggle('selected', this.selected);
		const picture = mountedPictures.get(at);
		if (previous.width !== this.width) picture?.setWidth(this.width);
		if (previous.caption !== this.caption) picture?.setCaption(this.caption);
		this.indent(at);
		remeasure(view);
		return true;
	}
	get estimatedHeight() {
		return 360;
	}
	/** As far in as the words of the item it is under. Padding, never a margin (see the top). */
	private indent(at: HTMLElement) {
		at.style.paddingLeft = this.level > 0 ? `${this.level * LIST_STEP}em` : '';
	}
	toDOM(view: EditorView) {
		const at = document.createElement('div');
		at.className = 'cm-live-picture';
		at.contentEditable = 'false';
		at.classList.toggle('selected', this.selected);
		this.indent(at);
		const resize = (width: number) => {
			if (!at.isConnected || !writable(view.state)) return;
			const line = view.state.doc.lineAt(view.posAtDOM(at));
			if (imageLineRe.exec(line.text)?.[2] !== this.path) return;
			const next = resizePicture(line.text, width);
			if (next === line.text) return;
			const end = line.text.lastIndexOf(')') + 1;
			view.dispatch({
				changes: { from: line.from + end, to: line.to, insert: next.slice(end) },
				selection: { anchor: line.from, head: line.from + next.length },
				userEvent: 'input', annotations: isolateHistory.of('full')
			});
		};
		// the caption is in the text as it is written: Markdown's own "![caption](…)"
		const recaption = (caption: string) => {
			if (!at.isConnected || !writable(view.state)) return;
			const line = view.state.doc.lineAt(view.posAtDOM(at));
			const next = captionPicture(line.text, caption);
			if (imageLineRe.exec(line.text)?.[2] !== this.path || next === line.text) return;
			const from = line.text.indexOf('![') + 2;
			const end = line.text.length - from - imageLineRe.exec(line.text)![1].length;
			view.dispatch({ changes: { from: line.from + from, to: line.to - end, insert: next.slice(from, next.length - end) }, userEvent: 'input.type' });
		};
		/** Out of the caption: the picture selected, or writing going on under it. */
		const leaveCaption = (under: boolean) => {
			if (!at.isConnected) return;
			const line = view.state.doc.lineAt(view.posAtDOM(at));
			view.dispatch({ selection: { anchor: line.from, head: line.to } });
			view.focus();
			if (under) pictureKey(view, 'Enter');
		};
		mountedPictures.set(at, mount(NotePicture, {
			target: at,
			props: {
				path: this.path, caption: this.caption, width: this.width,
				...(this.editable ? { resize, recaption, leaveCaption } : {})
			},
			context: picturesContext(this.pictures)
		}));
		// its height comes with the picture, and changes with its caption
		at.addEventListener('load', () => remeasure(view), true);
		const resized = new ResizeObserver(() => remeasure(view));
		resized.observe(at);
		pictureSizes.set(at, resized);
		at.addEventListener('mousedown', (e) => {
			if (e.button !== 0 || !writable(view.state)) return;
			// the caption is a field of its own
			if ((e.target as HTMLElement).closest('textarea, button')) return e.stopPropagation();
			// Keep the editor's focus and prevent a double click selecting the hidden path.
			e.preventDefault();
			e.stopPropagation();
			view.focus();
		});
		at.addEventListener('click', (e) => {
			if (!writable(view.state) || (e.target as HTMLElement).closest('[role=slider], textarea, button')) return;
			const line = view.state.doc.lineAt(view.posAtDOM(at));
			const anchor = e.shiftKey ? view.state.selection.main.anchor : line.from;
			view.dispatch({ selection: { anchor, head: anchor > line.to ? line.from : line.to }, userEvent: 'select.pointer' });
			view.focus();
		});
		return at;
	}
	destroy(dom: HTMLElement) {
		const mounted = mountedPictures.get(dom);
		if (mounted) void unmount(mounted);
		mountedPictures.delete(dom);
		pictureSizes.get(dom)?.disconnect();
		pictureSizes.delete(dom);
	}
	ignoreEvent() {
		return true;
	}
}

interface Pictures {
	/** The lines (from 0) that are a picture, with its path and caption, and how deep it is under the items above. */
	lines: { n: number; path: string; caption: string; width: number; level: number; indented: boolean }[];
	deco: DecorationSet;
}

function picturesChanged(tr: Transaction): boolean {
	if (tr.startState.field(blocksField) !== tr.state.field(blocksField)) return true;
	let changed = false;
	tr.changes.iterChangedRanges((from, _to, next) => {
		if (tr.startState.doc.lineAt(from).text.includes('](img/') || tr.newDoc.lineAt(next).text.includes('](img/')) changed = true;
	});
	return changed;
}

function pictureLines(state: EditorState): Pictures['lines'] {
	if (!state.facet(liveHandlers)?.pictures) return [];
	const text = textOf(state.doc);
	const out: Pictures['lines'] = [];
	let last = -1;
	for (let i = text.indexOf('](img/'); i >= 0; i = text.indexOf('](img/', i + 1)) {
		const line = state.doc.lineAt(i);
		if (line.number === last) continue;
		last = line.number;
		if (state.field(blocksField).blocks.some(b => b.from < line.number && line.number <= b.to + 1)) continue;
		const m = imageLineRe.exec(line.text);
		if (!m) continue;
		const far = indentWidth(line.text);
		const level = far > 0 ? pictureLevel(itemsOver((n) => state.doc.line(n + 1).text, line.number - 1).map((x) => x.width), far) : 0;
		out.push({ n: line.number - 1, path: m[2], caption: unescapeCaption(m[1]), width: pictureWidth(Number(m[3])), level, indented: far > 0 });
	}
	return out;
}

function pictureDecorations(state: EditorState, lines: Pictures['lines']): DecorationSet {
	const pictures = state.facet(liveHandlers)?.pictures;
	if (!pictures || lines.length === 0) return Decoration.none;
	const sel = state.selection.main;
	const out: Range<Decoration>[] = [];
	for (const p of lines) {
		const line = state.doc.line(p.n + 1);
		const selected = writable(state) && sel.from < line.to && sel.to > line.from;
		out.push(Decoration.replace({ widget: new PictureWidget(p.path, p.caption, p.width, p.level, writable(state), selected, pictures), block: true }).range(line.from, line.to));
	}
	return Decoration.set(out);
}

const picturesField = StateField.define<Pictures>({
	create(state) {
		const lines = pictureLines(state);
		return { lines, deco: pictureDecorations(state, lines) };
	},
	update(value, tr) {
		if (!tr.docChanged && !tr.reconfigured && !tr.selection && !tr.effects.some((e) => e.is(redraw))) return value;
		// one under an item moves with the items above it
		const again = tr.reconfigured || (tr.docChanged && (picturesChanged(tr) || value.lines.some((p) => p.indented)));
		const lines = again ? pictureLines(tr.state) : value.lines;
		return { lines, deco: pictureDecorations(tr.state, lines) };
	},
	provide: (f) => [EditorView.decorations.from(f, (v) => v.deco), EditorView.atomicRanges.of((view) => view.state.field(f).deco)]
});

/** Picture lines are a single selectable object in Live, including the optional width comment. */
function pictureAt(state: EditorState, number: number) {
	if (number < 1 || number > state.doc.lines) return null;
	const line = state.doc.line(number);
	let found = false;
	state.field(picturesField).deco.between(line.from, line.to, (a, b) => { if (a === line.from && b === line.to) found = true; });
	return found ? line : null;
}

export function isPictureSelection(state: EditorState) {
	const sel = state.selection.main;
	if (sel.empty || !state.field(picturesField, false)?.lines.length) return false;
	const line = state.doc.lineAt(sel.from);
	return line.from === sel.from && line.to === sel.to && pictureAt(state, line.number) != null;
}

const selectPicture = EditorState.transactionFilter.of((tr) => {
	if (!tr.selection && !tr.reconfigured && !tr.effects.some((e) => e.is(focusEffect))) return tr;
	const state = tr.state;
	const sel = state.selection.main;
	if (state.readOnly || !sel.empty || !state.field(picturesField, false)?.lines.length) return tr;
	const picture = pictureAt(state, state.doc.lineAt(sel.head).number);
	if (!picture) return tr;
	return [tr, { selection: { anchor: picture.from, head: picture.to }, sequential: true }];
});

function pictureKey(view: EditorView, key: string) {
	const { state } = view;
	if (state.readOnly || !state.field(picturesField, false)?.lines.length) return false;
	const sel = state.selection.main;
	const line = state.doc.lineAt(sel.from);
	const backwards = key === 'Backspace' || key === 'ArrowLeft' || key === 'ArrowUp';
	const next = line.number + (backwards ? -1 : 1);
	const adjacent = pictureAt(state, next);
	if (sel.empty) {
		if (!adjacent || key === 'Enter') return false;
		if (key === 'ArrowUp' || key === 'ArrowDown') {
			if (state.doc.lineAt(view.moveVertically(sel, !backwards).head).number === line.number) return false;
		} else if (sel.head !== (backwards ? line.from : line.to)) return false;
		// At a boundary the first Backspace or Delete only selects the picture.
		view.dispatch({ selection: { anchor: adjacent.from, head: adjacent.to }, scrollIntoView: true });
		return true;
	}
	if (!isPictureSelection(state)) return false;
	if (key === 'Delete' || key === 'Backspace') {
		const to = Math.min(line.to + 1, state.doc.length);
		view.dispatch({
			changes: { from: line.from, to }, selection: { anchor: line.from },
			userEvent: 'delete', annotations: isolateHistory.of('full'), scrollIntoView: true
		});
	} else if (key === 'Enter' && indentWidth(line.text) > 0 && overPicture(state, line.number - 1)) {
		// under an item: the next one, as from the end of its words
		const insert = `\n${nextItem(overPicture(state, line.number - 1)!)}`;
		view.dispatch({ changes: { from: line.to, insert }, selection: { anchor: line.to + insert.length }, userEvent: 'input', scrollIntoView: true });
	} else if (key === 'Enter') {
		const blank = line.number < state.doc.lines && !state.doc.line(line.number + 1).length;
		view.dispatch({
			changes: blank ? undefined : { from: line.to, insert: '\n' },
			selection: { anchor: line.to + 1 }, userEvent: 'input', scrollIntoView: true
		});
	} else if (next >= 1 && next <= state.doc.lines) {
		const other = state.doc.line(next);
		view.dispatch({ selection: { anchor: backwards ? other.to : other.from }, scrollIntoView: true });
	}
	return true;
}

/** The line of the item picture line [at] (from 0) is under, if any. */
function overPicture(state: EditorState, at: number): string | null {
	const line = (n: number) => state.doc.line(n + 1).text;
	const items = itemsOver(line, at);
	const level = pictureLevel(items.map((i) => i.width), indentWidth(line(at)));
	return items.length > 0 && level > 0 ? line(items[level - 1].line) : null;
}

/** The picture selected goes under the item above it, a level at a time ([more]), or back out. Always true on a picture. */
export function indentPicture(view: EditorView, more: boolean): boolean {
	const { state } = view;
	if (state.readOnly || !isPictureSelection(state)) return false;
	const line = state.doc.lineAt(state.selection.main.from);
	const indent = pictureStep((n) => state.doc.line(n + 1).text, line.number - 1, more);
	if (indent == null) return true;
	const own = /^[ \t]*/.exec(line.text)![0].length;
	view.dispatch({
		changes: { from: line.from, to: line.from + own, insert: indent },
		selection: { anchor: line.from, head: line.to - own + indent.length },
		userEvent: 'input', annotations: isolateHistory.of('full'), scrollIntoView: true
	});
	return true;
}

const pictureKeys = keymap.of([
	...['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Backspace', 'Delete', 'Enter'].map((key) => ({
		key, run: (view: EditorView) => pictureKey(view, key)
	})),
	{ key: 'Tab', run: (view) => indentPicture(view, true), shift: (view) => indentPicture(view, false) }
]);

// ---- links: a click opens one locked, Ctrl or ⌘ and a click while writing (the preview's, in a new tab) ----

const openLinks = EditorView.domEventHandlers({
	click(e, view) {
		if (e.button !== 0) return false;
		const a = (e.target as HTMLElement | null)?.closest?.('[data-href]');
		if (!a || !view.contentDOM.contains(a)) return false;
		if (writable(view.state) && !(e.ctrlKey || e.metaKey)) {
			// A normal click in the editor places the caret. The anchor otherwise navigates too.
			e.preventDefault();
			return true;
		}
		// words being selected over the link aren't a click on it
		const sel = window.getSelection();
		if (!writable(view.state) && sel && !sel.isCollapsed) return false;
		e.preventDefault();
		window.open(a.getAttribute('data-href')!, '_blank', 'noopener,noreferrer');
		return true;
	}
});

// ---- a list's done-last line, out of sight ----

/**
 * The line that keeps a list's ticked at the bottom (DONE_LAST) is out of sight, with its line break: the list's
 * button says it (LiveMarkdown.kt). On the cursor's line, it is as written. The cursor goes over it in one step, and
 * Backspace or Delete beside it takes it with the line break, the two lines seen joining.
 */
function hiddenLines(state: EditorState): DecorationSet {
	const text = textOf(state.doc);
	if (!/done-last/i.test(text)) return Decoration.none;
	const open = state.field(reveal).line;
	const { blocks } = state.field(blocksField);
	const out: Range<Decoration>[] = [];
	const doc = state.doc;
	for (let n = 1; n < doc.lines; n++) {
		const line = doc.line(n);
		if (!line.text.includes('<!--') || !isDoneLastLine(line.text)) continue;
		const i = n - 1;
		if (i === open) continue;
		if (blocks.some((b) => b.from <= i && b.to >= i)) continue;
		if (!isItemLine(doc.line(n + 1).text)) continue;
		out.push(Decoration.replace({}).range(line.from, line.to + 1));
	}
	return Decoration.set(out);
}

const hiddenField = StateField.define<DecorationSet>({
	create: hiddenLines,
	update(value, tr) {
		const focus = tr.reconfigured || tr.effects.some((e) => e.is(focusEffect));
		if (!tr.docChanged && !focus && !revealChanged(tr)) return value;
		return hiddenLines(tr.state);
	},
	provide: (f) => [EditorView.decorations.from(f), EditorView.atomicRanges.of((view) => view.state.field(f))]
});

/** A block drawn whole: from where to where, and whether it is a table. */
interface DrawnBlock {
	from: number;
	to: number;
	table: boolean;
}

/** The block drawn whole from [start], or ending at [end]: the first found. */
function drawnBlock(state: EditorState, start: number | null, end: number | null): DrawnBlock | null {
	const at = (start ?? end)!;
	let found: DrawnBlock | null = null;
	state.field(drawnField).deco.between(at, at, (from, to, d) => {
		if (to > from && (start == null || from === start) && (end == null || to === end)) {
			found = { from, to, table: d.spec.widget instanceof TableWidget };
		}
	});
	return found;
}
const drawnAt = (state: EditorState, start: number) => drawnBlock(state, start, null);
const drawnEndingAt = (state: EditorState, end: number) => drawnBlock(state, null, end);

/** Place the caret in the source of a diagram or formula. */
function clickInto(view: EditorView, box: HTMLElement) {
	const { state } = view;
	const line = state.doc.lineAt(view.posAtDOM(box));
	const b = state.field(blocksField).blocks.find((block) => block.from === line.number - 1);
	if (!b) return;
	const embed = embedOf(state, b);
	// In an empty block, Enter from the opening fence creates the first line.
	const anchor = embed.innerStart === embed.innerEnd && b.from !== b.to ? line.to : embed.innerEnd;
	view.dispatch({ selection: { anchor } });
	view.focus();
}

/** Copy on a code block: its code whole, a tick for a moment. */
async function copyFrom(button: HTMLElement, text: string) {
	try {
		await navigator.clipboard.writeText(text);
	} catch {
		return;
	}
	button.classList.add('done');
	button.setAttribute('aria-label', 'Copied');
	setTimeout(() => {
		button.classList.remove('done');
		button.setAttribute('aria-label', 'Copy code');
	}, 1500);
}

const COPY_ICON =
	'<svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" d="M9 9h10v12H9zM5 15H4V3h11v1"/></svg>';

/** Copy the current code, using the button's position even after edits above it. */
class CodeCopy extends WidgetType {
	toDOM(view: EditorView) {
		const button = document.createElement('button');
		button.type = 'button';
		button.className = 'cm-live-copy';
		button.setAttribute('aria-label', 'Copy code');
		button.title = 'Copy the code';
		button.innerHTML = COPY_ICON;
		button.addEventListener('mousedown', (e) => e.preventDefault());
		button.addEventListener('click', () => {
			const { state } = view;
			const line = state.doc.lineAt(view.posAtDOM(button));
			const box = calloutAt(state, line.number - 1);
			const block = (box?.blocks ?? state.field(blocksField).blocks).find((b) => b.from === line.number - 1);
			if (block?.kind !== 'code' || !block.closed) return;
			const lines: string[] = [];
			if (box) for (let n = block.from + 1; n < block.to; n++) lines.push(calloutLine(state.doc.line(n + 1).text));
			void copyFrom(button, box ? lines.join('\n') : embedOf(state, block).source);
		});
		return button;
	}
}

/**
 * The words of a line of code. CodeMirror takes how tall a line is from the first short one that is only text: one of
 * code, closer together than the others, made it forget every height it knew and guess them all again, and the page
 * leapt (with the cursor in a code block, 2,400 px). In a mark, a line isn't only text.
 */
const codeWords = Decoration.mark({ class: 'cm-live-code-words' });

const codeCopy = Decoration.widget({ widget: new CodeCopy(), side: -1 });

/** A diagram or a formula of its own lines drawn whole. */
class EmbedWidget extends WidgetType {
	constructor(
		readonly kind: Embed['kind'],
		readonly source: string,
		readonly info: string
	) {
		super();
	}

	eq(o: EmbedWidget) {
		return o.kind === this.kind && o.source === this.source && o.info === this.info;
	}

	get estimatedHeight() {
		const lines = this.source.split('\n').length;
		if (this.kind === 'diagram') return 220;
		if (this.kind === 'math') return 64;
		return lines * 22 + 36;
	}

	toDOM(view: EditorView): HTMLElement {
		const box = document.createElement('div');
		box.className = `cm-live-embed cm-live-${this.kind}`;
		box.setAttribute('role', 'button');
		box.setAttribute('aria-label', (this.kind === 'diagram' ? 'Diagram' : 'Formula') + ': edit');
		box.addEventListener('mousedown', (e) => {
			// locked, a part is only read: a click selects in it, as in any text
			if ((e.target as HTMLElement).closest('.cm-live-copy') || e.button !== 0 || !writable(view.state)) return;
			e.preventDefault();
			clickInto(view, box);
		});
		if (this.kind === 'math') {
			const shown = document.createElement('pre');
			shown.textContent = this.source;
			box.append(shown);
			drawFormula(this.source.trim(), true, (f) => {
				shown.replaceWith(f);
				remeasure(view);
			});
		} else this.diagram(box, view);
		return box;
	}

	/** The preview's own (NoteDiagram): drawn in the page's colours, its code and what went wrong when it can't be, a
	 * click opening it on the whole screen while locked; written in, a click goes into its code (clickInto). */
	private diagram(box: HTMLElement, view: EditorView) {
		const source = this.source;
		const children = createRawSnippet(() => ({
			render: () => '<pre class="code"><code></code></pre>',
			setup(node: Element) {
				// the note's text as text, never HTML
				node.querySelector('code')!.textContent = source;
			}
		}));
		this.mounted = mount(NoteDiagram, { target: box, props: { source, children } });
		box.addEventListener('load', () => remeasure(view), true);
		this.resized = new ResizeObserver(() => remeasure(view));
		this.resized.observe(box);
		// written in, the click is the editor's (into the code), not the picture's
		box.addEventListener(
			'click',
			(e) => {
				if (!writable(view.state)) return;
				e.stopPropagation();
				e.preventDefault();
			},
			true
		);
	}

	private mounted: Record<string, unknown> | null = null;
	private resized: ResizeObserver | null = null;
	destroy() {
		this.resized?.disconnect();
		this.resized = null;
		if (this.mounted) void unmount(this.mounted);
		this.mounted = null;
	}

	ignoreEvent() {
		return true;
	}
}

// ---- what is drawn in a line ----

class BulletWidget extends WidgetType {
	constructor(
		readonly dot: boolean = false,
		readonly hollow: boolean = false
	) {
		super();
	}
	eq(o: BulletWidget) {
		return o.dot === this.dot && o.hollow === this.hollow;
	}
	toDOM() {
		const s = document.createElement('span');
		if (this.dot) s.className = 'cm-live-dot' + (this.hollow ? ' hollow' : '');
		else {
			s.className = 'cm-live-bullet';
			s.textContent = '•';
		}
		return s;
	}
	ignoreEvent() {
		return false;
	}
}
const bullet = Decoration.replace({ widget: new BulletWidget() });
const bullets = [false, true].map((hollow) => Decoration.replace({ widget: new BulletWidget(true, hollow) }));

/** A to-do's box, over its "- [ ]", called by its words: a click ticks it. */
class BoxWidget extends WidgetType {
	constructor(
		readonly done: boolean,
		readonly words: string
	) {
		super();
	}
	eq(o: BoxWidget) {
		return o.done === this.done && o.words === this.words;
	}
	toDOM(view: EditorView) {
		const box = document.createElement('span');
		box.className = 'cm-live-box' + (this.done ? ' done' : '');
		box.setAttribute('role', 'checkbox');
		box.setAttribute('aria-checked', String(this.done));
		box.setAttribute('aria-label', this.words || (this.done ? 'Done' : 'To do'));
		// A press that turns into a drag or scroll must not check the item.
		box.addEventListener('mousedown', (e) => { if (e.button === 0) e.preventDefault(); });
		box.addEventListener('click', (e) => {
			if (e.button !== 0) return;
			e.preventDefault();
			const at = view.posAtDOM(box);
			const mark = view.state.sliceDoc(at + 3, at + 4);
			if (mark !== ' ' && mark !== 'x' && mark !== 'X') return;
			const change = { from: at + 3, to: at + 4, insert: mark === ' ' ? 'x' : ' ' };
			// in a list that keeps its ticked at the bottom (done-last), the list written again in its new order
			const doc = view.state.doc;
			const line = doc.lineAt(at);
			const lists = view.plugin(listPlugin)?.lists ?? noteLists(textOf(doc));
			const kept = lists.some((l) => isDoneLast(l) && line.number - 1 >= l.firstLine && line.from <= l.end);
			if (!kept) return view.dispatch({ changes: change, userEvent: 'input' });
			const text = textOf(doc);
			const next = tickedTodo(text, line.number - 1);
			let a = 0;
			while (a < text.length && a < next.length && text[a] === next[a]) a++;
			let z = 0;
			while (z < text.length - a && z < next.length - a && text[text.length - 1 - z] === next[next.length - 1 - z]) z++;
			view.dispatch({ changes: { from: a, to: text.length - z, insert: next.slice(a, next.length - z) }, userEvent: 'input' });
		});
		return box;
	}
	ignoreEvent() {
		return true;
	}
}

/** The room of a quote's ">", where a line has others before it that show. */
class QuoteRoomWidget extends WidgetType {
	eq() {
		return true;
	}
	toDOM() {
		const s = document.createElement('span');
		s.className = 'cm-live-quote-room';
		return s;
	}
	ignoreEvent() {
		return false;
	}
}
const quoteRoom = Decoration.replace({ widget: new QuoteRoomWidget() });

/** How far in a quote's words are, from its line (3px) or from the words of the quote it is in. */
const QUOTE = 18;
/** Where the ">" being written starts, just past the line. */
const QUOTE_EDGE = 4;
/** The room beside a callout's words. */
const CALLOUT_ROOM = 16;
const quoteLines = new Map<string, Decoration>();
/** A line of [depth] quotes, from [from] px: all its rows start [hang] px before its words but the ones it wraps on. */
function quoteLine(depth: number, from: number, hang: number): Decoration {
	const key = `${depth} ${from} ${hang}`;
	let d = quoteLines.get(key);
	if (!d) {
		quoteLines.set(key, (d = Decoration.line({
			class: 'cm-live-quoted',
			attributes: { style: `--quote-from: ${from}px; --quote-room: ${depth * QUOTE}px; text-indent: ${-hang}px` }
		})));
	}
	return d;
}
const quoteMarksShown = new Map<string, Decoration>();
/** A ">" being written, with its space, [width] px wide whatever the font: its [chars] in the typewriter one. */
function quoteMark(width: number, chars: number, faint = true): Decoration {
	const key = `${width} ${chars} ${faint}`;
	let d = quoteMarksShown.get(key);
	if (!d) quoteMarksShown.set(key, (d = Decoration.mark({ class: (faint ? 'cm-live-mark ' : '') + 'cm-live-quote-mark', attributes: { style: `letter-spacing: calc(${width / chars}px - 1ch)` } })));
	return d;
}

/**
 * The quotes line [text] at [at] is in, by their ">" ([marks]): one line down all its rows, and its words, wrapped ones
 * too, beside it. The ">" are out of sight, or between the line and the words when [open]; nothing moves as they come.
 * [written]: in a callout being written, whose own ">" shows before them.
 */
function decorateQuote(out: Range<Decoration>[], text: string, at: number, marks: number[], open: boolean, callout: boolean, written: boolean) {
	if (marks.length === 0) return;
	const from = callout ? CALLOUT_ROOM + (written ? QUOTE : 0) : 0;
	const room = marks.length * QUOTE;
	out.push(quoteLine(marks.length, from, written ? QUOTE + room : open ? room - QUOTE_EDGE : 0).range(at));
	const last = marks.length - 1;
	const end = marks[last] + (text[marks[last] + 1] === ' ' ? 2 : 1);
	// the callout's own, already drawn, and whatever is before the first one of a quote alone
	const start = callout ? quoteMarkRe.exec(text)![0].length : 0;
	// (faint already, as those of the callout's other lines)
	if (written) out.push(quoteMark(QUOTE + (open ? QUOTE_EDGE : 0), start, false).range(at, at + start));
	if (!open && !written) {
		out.push(hidden.range(at + start, at + end));
		return;
	}
	if (marks[0] > start) out.push(hidden.range(at + start, at + marks[0]));
	marks.forEach((m, i) => {
		const next = i === last ? end : marks[i + 1];
		out.push((open ? quoteMark(QUOTE - (i === last ? QUOTE_EDGE : 0), next - m) : quoteRoom).range(at + m, at + next));
	});
}

/** A formula in a line, drawn whole: a click puts the cursor at the end of its LaTeX, and its line is written out. */
class FormulaWidget extends WidgetType {
	constructor(readonly latex: string) {
		super();
	}
	eq(o: FormulaWidget) {
		return o.latex === this.latex;
	}
	toDOM(view: EditorView) {
		const s = document.createElement('span');
		s.className = 'cm-live-formula';
		s.textContent = '$' + this.latex + '$';
		s.setAttribute('role', 'button');
		s.setAttribute('aria-label', 'Formula: edit');
		drawFormula(this.latex, false, (f) => {
			s.replaceChildren(f);
			s.classList.add('drawn');
		});
		s.addEventListener('mousedown', (e) => {
			if (e.button !== 0 || !writable(view.state)) return;
			e.preventDefault();
			const at = view.posAtDOM(s);
			const marks = view.state.sliceDoc(at, at + 2) === '$$' ? 2 : 1;
			view.dispatch({ selection: { anchor: at + marks + this.latex.length } });
			view.focus();
		});
		return s;
	}
	ignoreEvent() {
		return true;
	}
}

const marks = new Map<string, Decoration>();
const markOf = (cls: string) => {
	let d = marks.get(cls);
	if (!d) marks.set(cls, (d = Decoration.mark({ class: cls })));
	return d;
};
const lines = new Map<string, Decoration>();
const lineOf = (cls: string) => {
	let d = lines.get(cls);
	if (!d) lines.set(cls, (d = Decoration.line({ class: cls })));
	return d;
};
const hidden = Decoration.replace({});

const headingLines = [0, 1, 2, 3, 4].map((level) => Decoration.line({ attributes: { role: 'heading', 'aria-level': String(level) } }));

/** A link's words, with the address a click opens (openLinks). */
const linkMarks = new Map<string, Decoration>();
function linkOf(href: string): Decoration {
	let d = linkMarks.get(href);
	if (!d) {
		if (linkMarks.size > 500) linkMarks.clear();
		linkMarks.set(href, (d = Decoration.mark({ tagName: 'a', class: 'cm-live-link', attributes: { href, 'data-href': href, target: '_blank', rel: 'noopener noreferrer nofollow' } })));
	}
	return d;
}

/**
 * A list item [level] in: its words a step further in for each level, and the lines it wraps on under its words, after
 * its bullet, box or number (the room LIST_MARK keeps).
 */
const LIST_STEP = 1.5;
const LIST_MARK = 1.5;
const itemLines: Decoration[] = [];
const calloutItemLines: Decoration[] = [];
function itemLine(level: number, callout: boolean): Decoration {
	const room = `${level * LIST_STEP + LIST_MARK}em`;
	return ((callout ? calloutItemLines : itemLines)[level] ??= Decoration.line({
		class: 'cm-live-li',
		// a callout's own edge is on top of the item's room
		attributes: { style: `padding-left: ${callout ? `calc(16px + ${room})` : room}; text-indent: -${LIST_MARK}em` }
	}));
}

/** What a line is among the others, for how it is drawn: its list level, if it is an item; in a callout; a heading's room above. */
interface LineContext {
	level: number;
	callout: boolean;
	/** In the callout being written, whose ">" show. */
	written: boolean;
	/** Where its own words start: after the ">" of the callout it is in. */
	start: number;
	/** A heading at the top of the note ('top') or just under another ('tight'): less room above it. */
	heading: 'top' | 'tight' | null;
}

/**
 * [l]'s decorations, line [text] from [at]: its marks faint when [open] (the cursor on it), else out of sight or drawn
 * as what they mean.
 */
function decorate(out: Range<Decoration>[], l: LiveLine, text: string, at: number, open: boolean, ctx: LineContext) {
	if (l.look && !(l.look === 'rule' && open)) out.push(lineOf(`cm-live-${l.look}`).range(at));
	if (l.look === 'h1' || l.look === 'h2' || l.look === 'h3' || l.look === 'h4') {
		// a heading to a screen reader too, as the preview's were
		out.push(headingLines[Number(l.look[1])].range(at));
		if (ctx.heading) out.push(lineOf(`cm-live-${ctx.heading}`).range(at));
	}
	if (l.heading) out.push(markOf(`cm-live-in-h${Math.min(l.heading, 4)}`).range(at, at + text.length));
	for (const [a, b] of l.marks) out.push((open ? markOf('cm-live-mark') : hidden).range(at + a, at + b));
	for (const s of l.spans) out.push((s.href ? linkOf(s.href) : markOf(`cm-live-${s.look}`)).range(at + s.from, at + s.to));
	// an item of a list, not in a quote: as far in as its level, its bullet, box or number in the room before its words
	const item = !open && ctx.level >= 0 && (ctx.callout || l.look !== 'quote');
	const words = text.slice(ctx.start);
	const indent = item ? /^[ \t]*/.exec(words)![0].length : 0;
	if (item) {
		out.push(itemLine(ctx.level, ctx.callout).range(at));
		if (indent > 0) out.push(hidden.range(at + ctx.start, at + ctx.start + indent));
	}
	if (l.bullet != null) {
		if (open) out.push(markOf('cm-live-mark').range(at + l.bullet, at + l.bullet + 1));
		else if (item && !l.todo) {
			let end = l.bullet + 1;
			while (end < text.length && (text[end] === ' ' || text[end] === '\t')) end++;
			out.push(bullets[ctx.level % 2].range(at + l.bullet, at + end));
		} else if (!l.todo) out.push(bullet.range(at + l.bullet, at + l.bullet + 1));
	}
	if (l.todo) {
		// the space after the box is in its room, as a bullet's
		const end = l.todo.at + 5 + (item && text[l.todo.at + 5] === ' ' ? 1 : 0);
		const box = open ? markOf('cm-live-mark') : Decoration.replace({ widget: new BoxWidget(l.todo.done, inlinePlainText(text.slice(l.todo.at + 5)).trim()) });
		out.push(box.range(at + l.todo.at, at + (open ? l.todo.at + 5 : end)));
	}
	if (item && l.bullet == null && !l.todo) {
		const num = numberedLineRe.exec(words) ?? /^([ \t]*[a-z]+)([.)][ \t]+)(.*)$/.exec(words);
		if (num) out.push(markOf('cm-live-num').range(at + ctx.start + indent, at + text.length - num[3].length));
	}
	// The callout owns the first marker. Nested quotes still draw their own lines.
	decorateQuote(out, text, at, ctx.callout ? l.quotes.slice(1) : l.quotes, open, ctx.callout, ctx.written);
	for (const f of l.formulas) {
		const from = at + f.from;
		const to = at + f.to;
		if (!open) {
			out.push(Decoration.replace({ widget: new FormulaWidget(f.latex) }).range(from, to));
			continue;
		}
		// written out on the cursor's line: its "$" faint, its LaTeX in the typewriter font
		const marks = (to - from - f.latex.length) / 2;
		out.push(markOf('cm-live-mark').range(from, from + marks), markOf('cm-live-mark').range(to - marks, to));
		if (f.latex !== '') out.push(markOf('cm-live-tex').range(from + marks, to - marks));
	}
}

const isListText = (t: string) => bulletLineRe.test(t) || numberedLineRe.test(t);

/**
 * The level of each list item, as the preview reads it (markdownBlocks, nested): an item further in than the one above
 * is under it, up to 3; -1 for a line that isn't an item. Asked line after line, each answer is a step; asked out of
 * order, the list is read again from its start above (at most 300 lines up). [wordsOf] a line are what is read of it:
 * in a callout, what is after its ">".
 */
function listLevels(doc: Text, wordsOf: (line: string) => string = (t) => t): (n: number, text: string) => number {
	let stack: number[] = [];
	let next = -1;
	const isItem = (t: string, i: number) => isListText(t) || (letterLineRe.exec(t)?.[4] != null && isLettered((k) => wordsOf(doc.line(k + 1).text), i));
	const feed = (t: string, i: number): number => {
		if (t.trim() === '') return -1;
		const w = indentWidth(t);
		if (!isItem(t, i)) {
			// a picture under an item leaves the list open
			if (w === 0 || !imageLineRe.test(t)) stack = [];
			return -1;
		}
		while (stack.length > 0 && stack[stack.length - 1] > w) stack.pop();
		if (stack.length === 0 || stack[stack.length - 1] < w) stack.push(w);
		return Math.min(stack.length - 1, 3);
	};
	return (n, text) => {
		if (n !== next) {
			stack = [];
			let start = n;
			while (start > 0 && n - start < 300) {
				const above = wordsOf(doc.line(start).text);
				if (above.trim() !== '' && !isItem(above, start - 1) && !(indentWidth(above) > 0 && imageLineRe.test(above))) break;
				start--;
			}
			for (let i = start; i < n; i++) feed(wordsOf(doc.line(i + 1).text), i);
		}
		next = n + 1;
		return feed(text, n);
	};
}

/** The room above heading [n] (from 0): none at the top of the note, a little under another heading. */
function headingRoom(doc: Text, n: number): 'top' | 'tight' | null {
	for (let i = n - 1; i >= 0 && n - i <= 50; i--) {
		const t = doc.line(i + 1).text;
		if (t.trim() === '') continue;
		return headingLineRe.test(t) ? 'tight' : null;
	}
	return n > 50 ? null : 'top';
}

/**
 * The lines of the cursor out of sight: CodeMirror draws them too, wherever the page is. Undecorated, a heading's or a
 * code's line had another height as soon as it was scrolled away, and the whole text moved by the difference.
 */
function drawnAlone(view: EditorView): { from: number; to: number }[] {
	const { anchor, head } = view.state.selection.main;
	const out: { from: number; to: number }[] = [];
	for (const at of anchor === head ? [head] : [anchor, head]) {
		if (at >= view.viewport.from && at <= view.viewport.to) continue;
		const { doc } = view.state;
		let { from, to } = doc.lineAt(at);
		// an empty line between it and what is in sight has nothing CodeMirror can leave out: it is drawn as well
		if (from - 1 > view.viewport.to && doc.lineAt(from - 1).length === 0) from--;
		else if (to + 1 < view.viewport.from && doc.lineAt(to + 1).length === 0) to++;
		if (!out.some((o) => o.from === from)) out.push({ from, to });
	}
	return out;
}

class LiveLines {
	decorations: DecorationSet;

	constructor(view: EditorView) {
		this.decorations = this.build(view);
	}

	update(u: ViewUpdate) {
		if (u.docChanged || u.viewportChanged || (u.selectionSet && drawnAlone(u.view).length > 0) || u.transactions.some((t) => revealChanged(t) || t.effects.some((e) => e.is(focusEffect) || e.is(redraw) || e.is(foldEffect) || e.is(languageCame)))) {
			this.decorations = this.build(u.view);
		}
	}

	build(view: EditorView): DecorationSet {
		const { state } = view;
		const doc = state.doc;
		const { blocks, refs } = state.field(blocksField);
		const open = state.field(reveal).line;
		const active = activeCallout(state);
		const out: Range<Decoration>[] = [];
		const levels = listLevels(doc);
		const calloutLevels = listLevels(doc, calloutLine);
		let k = 0;
		let seen = { from: 0, to: 0 };
		let coloured: LiveBlock | null = null;
		/** A line of formula or diagram [b] being edited, which shows its source; its words from [at] of the line. */
		const sourceLine = (line: Line, b: LiveBlock, at: number) => {
			const n = line.number - 1;
			const single = b.kind === 'math' && b.from === b.to;
			const fence = !single && (n === b.from || (b.closed && n === b.to));
			let cls = 'cm-live-code';
			if (n === b.from) cls += ' cm-live-code-first';
			if (n === b.to) cls += ' cm-live-code-last';
			out.push(lineOf(cls).range(line.from));
			// a fence faint in its words, not in its line: the box's ground is of the text's colour
			const start = Math.min(line.from + at, line.to);
			if (start < line.to) out.push((fence ? markOf('cm-live-mark') : codeWords).range(start, line.to));
			if (!single) return;
			// "$$ x $$" on one line: its marks faint
			const a = line.text.indexOf('$$');
			const z = line.text.lastIndexOf('$$');
			if (a >= 0) out.push(markOf('cm-live-mark').range(line.from + a, line.from + a + 2));
			if (z >= a + 2) out.push(markOf('cm-live-mark').range(line.from + z, line.from + z + 2));
		};
		/** A line of code block [b], its words from [at] of the line (after a callout's ">"). */
		const codeLine = (line: Line, b: LiveBlock, at: number) => {
			const n = line.number - 1;
			const first = n === b.from;
			const last = n === b.to;
			const fence = first || (last && b.closed);
			const quiet = fence && b.closed && open !== n;
			let cls = 'cm-live-code';
			if (first) cls += ' cm-live-code-first';
			if (last) cls += ' cm-live-code-last';
			if (!fence) cls += ' cm-live-code-body';
			const style = first && quiet
				? Decoration.line({ class: cls, attributes: { 'data-code-language': b.info || 'Code' } })
				: lineOf(cls);
			out.push(style.range(line.from));
			const start = Math.min(line.from + at, line.to);
			if (start < line.to) out.push((fence ? markOf(quiet ? 'cm-live-code-fence-hidden' : 'cm-live-mark') : codeWords).range(start, line.to));
			if (first && b.closed) out.push(codeCopy.range(start));
			// its colours, once for each part of the note in sight
			if (coloured === b || !hasLanguage(b.info)) return;
			coloured = b;
			const parts: { from: number; to: number }[] = [];
			const end = b.closed ? b.to - 1 : b.to;
			if (at === 0) {
				if (b.from < end) parts.push({ from: doc.line(b.from + 2).from, to: doc.line(end + 1).to });
			} else for (let i = b.from + 1; i <= end; i++) {
				const l = doc.line(i + 1);
				parts.push({ from: l.to - calloutLine(l.text).length, to: l.to });
			}
			colourCode(out, doc, parts, '\n', b.info, seen.from, seen.to);
		};
		for (const { from, to } of [...view.visibleRanges, ...drawnAlone(view)].sort((a, b) => a.from - b.from)) {
			let pos = from;
			seen = { from, to };
			coloured = null;
			while (pos <= to) {
				const line = doc.lineAt(pos);
				const n = line.number - 1;
				pos = line.to + 1;
				while (k < blocks.length && blocks[k].to < n) k++;
				const b = k < blocks.length && blocks[k].from <= n ? blocks[k] : null;
				if (b?.kind === 'code') {
					codeLine(line, b, 0);
					continue;
				}
				if (b && b.closed && drawnAt(state, doc.line(b.from + 1).from)) continue;
				if (b && b.kind !== 'table') {
					sourceLine(line, b, 0);
					continue;
				}
				const here = n === open;
				if (line.length === 0 || (line.length < 200 && line.text.trim() === '')) {
					out.push(lineOf('cm-live-blank').range(line.from));
					continue;
				}
				const box = calloutAt(state, n);
				// locked it is drawn whole, and so are its formulas, tables and pictures until it is written in
				if (box && (!writable(state) || (box !== active && box.parts.some((p) => p.from <= n && n <= p.to)))) continue;
				const inside = box && blockInside(box, n);
				if (box && box === active) {
					const prefix = box.from === n ? box.titleAt : quoteMarkRe.exec(line.text)![0].length;
					// every ">" at the edge, whatever is before it or after it
					const before = /^ */.exec(line.text)![0].length;
					if (before > 0) out.push(hidden.range(line.from, line.from + before));
					const edge = !inside || inside.kind === 'table' ? '' : line.text[prefix - 1] === '>' ? ' cm-live-callout-edge cm-live-callout-tight' : ' cm-live-callout-edge';
					out.push(markOf('cm-live-mark' + edge).range(line.from + before, line.from + prefix));
				}
				if (inside && inside.kind !== 'table') {
					(inside.kind === 'code' ? codeLine : sourceLine)(line, inside, line.length - calloutLine(line.text).length);
					continue;
				}
				// a table being written in the callout: its cells one under the other
				if (inside) out.push(lineOf('cm-live-table').range(line.from));
				if (line.length > 4000) {
					// only that it is a quote
					if (!box) decorateQuote(out, line.text, line.from, liveLine(line.text.slice(0, 200)).quotes, here, false, false);
					continue;
				}
				const l = liveLine(line.text, refs, box?.from === n ? box.titleAt : 0, !!box);
				const heading = l.look === 'h1' || l.look === 'h2' || l.look === 'h3' || l.look === 'h4' ? headingRoom(doc, n) : null;
				// in the callout being written every ">" shows: its items stay where they are written
				const words = box && box !== active && box.from !== n ? calloutLine(line.text) : null;
				const level = words != null ? calloutLevels(n, words) : levels(n, line.text);
				decorate(out, l, line.text, line.from, here, { level, callout: !!box, written: !!box && box === active, start: words != null ? line.length - words.length : 0, heading });
			}
		}
		return Decoration.set(out, true);
	}
}

const livePlugin = ViewPlugin.fromClass(LiveLines, { decorations: (v) => v.decorations });

/**
 * ↓ or ↑ to the line of a block drawn whole: the cursor goes into it, at its first or its last line, and it is written
 * out; into a table, in the cell it is over. CodeMirror alone would go over them. A line wrapped on more than one row is
 * gone through first.
 */
function enterBlock(view: EditorView, down: boolean): boolean {
	const { state } = view;
	const sel = state.selection.main;
	if (!sel.empty) return false;
	const line = state.doc.lineAt(sel.head);
	if (down ? line.number === state.doc.lines : line.number === 1) return false;
	const next = state.doc.line(line.number + (down ? 1 : -1));
	const d = down ? drawnAt(state, next.from) : drawnEndingAt(state, next.to);
	// up from under a callout that ends with a formula, a table or a picture: into it, and the callout is written out
	const box = down || d ? undefined : calloutAt(state, next.number - 1);
	const part = box && box !== activeCallout(state) && !foldedCallout(state, box) && box.parts.some((p) => p.to === next.number - 1);
	if (!d && !part) return false;
	const moved = view.moveVertically(sel, down);
	if (moved.head >= line.from && moved.head <= line.to) return false;
	if (!d) {
		view.dispatch({ selection: { anchor: next.to }, scrollIntoView: true });
		return true;
	}
	if (d.table) return enterTable(view, d.from, down ? 'first' : 'last', view.coordsAtPos(sel.head)?.left);
	view.dispatch({ selection: { anchor: down ? d.from : d.to }, scrollIntoView: true });
	return true;
}

/**
 * Backspace just after a block drawn whole, and Delete just before it, would break its fence or take it all.
 * They go into a table's last cell or its first instead, and into the source of a diagram or a formula.
 */
function blockBehind(view: EditorView): boolean {
	const { state } = view;
	const sel = state.selection.main;
	if (!sel.empty || sel.head === 0) return false;
	if (drawnEndingAt(state, sel.head)) return true;
	if (sel.head !== state.doc.lineAt(sel.head).from) return false;
	const d = drawnEndingAt(state, sel.head - 1);
	if (!d) return false;
	if (d.table) return enterTable(view, d.from, 'last');
	view.dispatch({ selection: { anchor: d.to } });
	return true;
}
function blockAhead(view: EditorView): boolean {
	const { state } = view;
	const sel = state.selection.main;
	if (!sel.empty || sel.head === state.doc.length) return false;
	if (drawnAt(state, sel.head)) return true;
	if (sel.head !== state.doc.lineAt(sel.head).to) return false;
	const d = drawnAt(state, sel.head + 1);
	if (!d) return false;
	if (d.table) return enterTable(view, d.from, 'first');
	view.dispatch({ selection: { anchor: d.from } });
	return true;
}
const keepBlocks = keymap.of([
	{ key: 'ArrowDown', run: (view) => enterBlock(view, true) },
	{ key: 'ArrowUp', run: (view) => enterBlock(view, false) },
	// a word, or all of the line, taken with them ends at the block too
	...['', 'Shift-', 'Mod-', 'Alt-'].flatMap((mod) => [{ key: `${mod}Backspace`, run: blockBehind }, { key: `${mod}Delete`, run: blockAhead }])
]);

// ---- lists in the viewport ----

const LONG_NOTE = 16_000;

/** A blank line ends a list. Read the visible paragraphs in full so a list crossing the viewport
 * keeps its original offsets in the note, even when it has a done-last marker. */
function listsInView(view: EditorView): NoteList[] {
	const { state, viewport } = view;
	const doc = state.doc;
	if (doc.length < LONG_NOTE) return noteLists(textOf(doc));
	let first = doc.lineAt(viewport.from).number;
	let last = doc.lineAt(viewport.to).number;
	if (!doc.sliceString(doc.line(first).from, doc.line(last).to).split('\n').some((l) => isItemLine(l) || letterLineRe.test(l))) return [];
	while (first > 1 && doc.line(first - 1).text.trim()) first--;
	while (last < doc.lines && doc.line(last + 1).text.trim()) last++;
	// A blank line in a code example isn't a boundary. Include its opening and closing fences.
	for (const b of state.field(blocksField).blocks) {
		if (b.from + 1 > last) break;
		if (b.to + 1 < first) continue;
		first = Math.min(first, b.from + 1);
		last = Math.max(last, b.to + 1);
	}
	const offset = doc.line(first).from;
	return noteLists(doc.sliceString(offset, doc.line(last).to)).map((list) => ({
		start: offset + list.start,
		end: offset + list.end,
		firstLine: first - 1 + list.firstLine,
		markStart: list.markStart == null ? null : offset + list.markStart,
		items: list.items.map((item) => ({ ...item, line: first - 1 + item.line }))
	}));
}

const listPlugin = ViewPlugin.fromClass(class {
	lists: NoteList[];

	constructor(view: EditorView) {
		this.lists = listsInView(view);
	}

	update(u: ViewUpdate) {
		if (u.docChanged || (u.viewportChanged && u.state.doc.length >= LONG_NOTE)) this.lists = listsInView(u.view);
	}
});

/** The list at the start of the selection, when the note can open its list panel. */
export function editableList(view: EditorView): NoteList | undefined {
	if (!writable(view.state) || !view.state.facet(liveHandlers)?.list) return;
	const line = view.state.doc.lineAt(view.state.selection.main.from).number - 1;
	return view.plugin(listPlugin)?.lists.find((list) => hasListTools(list) && list.items.some((item) => item.line === line));
}

/** Draws the parts again: their look changed (the theme, the colour). */
export function redrawLive(view: EditorView) {
	view.dispatch({ effects: redraw.of(null) });
}

const theme = EditorView.baseTheme({
	// a heading stands apart by its size and the room above it, more than under it; at the top of the note none, and
	// little under another heading. Padding only, never a margin (see the top)
	'.cm-line.cm-live-h1': { fontSize: '1.75em', fontWeight: '700', lineHeight: '1.25', letterSpacing: '-0.015em', paddingTop: '26px', paddingBottom: '4px' },
	'.cm-line.cm-live-h2': { fontSize: '1.4em', fontWeight: '700', lineHeight: '1.3', letterSpacing: '-0.01em', paddingTop: '20px', paddingBottom: '4px' },
	'.cm-line.cm-live-h3': { fontSize: '1.18em', fontWeight: '600', lineHeight: '1.35', paddingTop: '14px', paddingBottom: '3px' },
	'.cm-line.cm-live-h4': { fontWeight: '600', opacity: '0.78', paddingTop: '10px', paddingBottom: '3px' },
	'.cm-line.cm-live-tight': { paddingTop: '6px' },
	'.cm-line.cm-live-top': { paddingTop: '0' },
	// Keep blank rows compact and tall enough for CodeMirror's vertical selection.
	'.cm-line.cm-live-blank': { lineHeight: '1.15', padding: '0' },
	// an item's room before its words: its bullet, box or number (the line's padding and text-indent, itemLine)
	'.cm-live-dot': { display: 'inline-block', width: '1.5em', textIndent: '0', textAlign: 'center' },
	'.cm-live-dot::before': {
		content: '""',
		display: 'inline-block',
		width: '0.36em',
		height: '0.36em',
		borderRadius: '50%',
		background: 'currentColor',
		verticalAlign: '0.2em'
	},
	'.cm-live-dot.hollow::before': { background: 'transparent', boxShadow: 'inset 0 0 0 1.5px currentColor' },
	'.cm-live-num': { display: 'inline-block', minWidth: '1.5em', textIndent: '0', fontVariantNumeric: 'tabular-nums' },
	'.cm-line.cm-live-li .cm-live-box': { textIndent: '0' },
	// a callout: a pale box in its kind's colour (the tones are in app.css), an edge on the left, its icon and title
	'.cm-line.cm-live-callout, .cm-live-callout-part': {
		background: 'color-mix(in srgb, var(--c-bg) 80%, var(--ground))',
		color: 'var(--callout-text, #1b1b21)',
		boxShadow: 'inset 3px 0 0 var(--c-accent)',
		padding: '0 16px',
		opacity: '1'
	},
	'.cm-line.cm-live-callout-first': {
		borderRadius: '9px 9px 0 0', paddingTop: '12px', paddingBottom: '4px',
		fontWeight: '650', fontSize: '0.92em', color: 'var(--c-accent)', lineHeight: '1.4'
	},
	// code in it: a box of its own in the callout's, behind the words
	'.cm-line.cm-live-callout.cm-live-code': {
		position: 'relative', isolation: 'isolate', padding: '0 28px',
		background: 'color-mix(in srgb, var(--c-bg) 80%, var(--ground))'
	},
	'.cm-line.cm-live-callout.cm-live-code::after': {
		content: '""', position: 'absolute', zIndex: '-1', inset: '0 16px', background: 'color-mix(in srgb, currentColor 7%, transparent)'
	},
	'.cm-line.cm-live-callout.cm-live-code-first': { borderRadius: '0', paddingTop: '7px', paddingRight: '60px' },
	'.cm-line.cm-live-callout.cm-live-code-first::after': { borderRadius: '10px 10px 0 0' },
	'.cm-line.cm-live-callout.cm-live-code-last': { borderRadius: '0', paddingBottom: '6px' },
	'.cm-line.cm-live-callout.cm-live-code-last::after': { borderRadius: '0 0 10px 10px' },
	'.cm-line.cm-live-callout.cm-live-code-last.cm-live-callout-last': { borderRadius: '0 0 9px 9px', paddingBottom: '18px' },
	'.cm-line.cm-live-callout.cm-live-code-last.cm-live-callout-last::after': { bottom: '12px' },
	'.cm-live-callout.cm-live-code-first[data-code-language]::before': { left: '28px', right: '60px' },
	// in the one being written its ">" show, at the edge as on the other lines, and the code's box is after them: "> " is
	// 2.5ch + 8px wide (two letters a quarter larger than the code's, 4px apart), and the rows a long line wraps in stay in
	'.cm-line.cm-live-callout-written.cm-live-code': { paddingLeft: 'calc(24px + 2.5ch)', textIndent: 'calc(-8px - 2.5ch)' },
	'.cm-line.cm-live-callout-written.cm-live-code::after': { left: 'calc(12px + 2.5ch)' },
	'.cm-live-callout-edge': { fontSize: '1.25em', lineHeight: '1', letterSpacing: '4px' },
	// without its space, as wide
	'.cm-live-callout-tight': { letterSpacing: 'calc(8px + 1ch)' },
	'.cm-live-callout-written.cm-live-code-first[data-code-language]::before': { left: 'calc(24px + 2.5ch)', textIndent: '0' },
	'.cm-live-callout.cm-live-code-first .cm-live-copy': { right: '21px' },
	'.cm-live-callout-part': { paddingTop: '4px', paddingBottom: '4px', cursor: 'text' },
	// a heading in a quote or a callout
	'.cm-live-in-h1': { fontSize: '1.4em', fontWeight: '700', lineHeight: '1.5' },
	'.cm-live-in-h2': { fontSize: '1.25em', fontWeight: '700', lineHeight: '1.5' },
	'.cm-live-in-h3': { fontSize: '1.1em', fontWeight: '600' },
	'.cm-live-in-h4': { fontWeight: '600' },
	'.cm-line.cm-live-callout-last, .cm-live-callout-part.cm-live-callout-last': { borderBottomLeftRadius: '9px', borderBottomRightRadius: '9px', paddingBottom: '12px' },
	'.cm-callout-marker': { position: 'relative', display: 'inline-flex', alignItems: 'center', gap: '6px', marginRight: '8px', verticalAlign: '-3px' },
	'.cm-callout-marker[data-placeholder]::after': {
		content: 'attr(data-placeholder)', position: 'absolute', left: 'calc(100% + 8px)', whiteSpace: 'nowrap', cursor: 'text'
	},
	'.cm-callout-marker button': {
		display: 'grid', placeItems: 'center', height: '24px', width: '26px', padding: '0',
		background: 'transparent', border: '0', borderRadius: '6px', color: 'inherit', margin: '-3px 0 -3px -6px'
	},
	'.cm-callout-fold': { display: 'inline-flex', verticalAlign: '-5px', marginLeft: '8px' },
	'.cm-callout-fold button': {
		display: 'grid', placeItems: 'center', height: '24px', width: '26px', padding: '0',
		background: 'transparent', border: '0', borderRadius: '6px', color: 'inherit', opacity: '0.7', cursor: 'pointer'
	},
	'.cm-callout-marker button:hover, .cm-callout-fold button:hover': { background: 'color-mix(in srgb, currentColor 12%, transparent)', opacity: '1' },
	'.cm-callout-marker button[aria-expanded=false] svg, .cm-callout-fold button[aria-expanded=false] svg': { transform: 'rotate(-90deg)' },
	'.cm-live-callout .cm-live-quote': { opacity: '1' },
	'.cm-live-callout .hl, .cm-live-callout .cm-live-highlight': { color: '#1b1b21' },
	// drawn whole: MarkdownBlock's callout
	'.cm-live-callout-wrap': { padding: '0' },
	'.cm-live-callout-box': {
		borderRadius: '9px',
		background: 'color-mix(in srgb, var(--c-bg) 80%, var(--ground))',
		color: 'var(--callout-text, #1b1b21)',
		boxShadow: 'inset 3px 0 0 var(--c-accent)',
		padding: '12px 16px',
		display: 'flex',
		flexDirection: 'column',
		gap: '4px',
		cursor: 'text'
	},
	'.cm-live-callout-head': {
		display: 'flex',
		alignItems: 'center',
		gap: '8px',
		color: 'var(--c-accent)',
		fontWeight: '650',
		fontSize: '0.92em',
		lineHeight: '1.4',
		border: '0',
		background: 'none',
		padding: '0',
		textAlign: 'left',
		width: '100%',
		fontFamily: 'inherit'
	},
	'button.cm-live-callout-head': { cursor: 'pointer' },
	'.cm-live-callout-head svg, .cm-callout-marker svg': { fill: 'none', stroke: 'currentColor', strokeWidth: '2', strokeLinecap: 'round', strokeLinejoin: 'round', flex: 'none' },
	'.cm-live-callout-title': { minWidth: '0' },
	'.cm-live-callout-chevron': { display: 'flex', transition: 'transform 0.15s ease' },
	'.cm-live-callout-chevron.open': { transform: 'rotate(180deg)' },
	// its blocks are MarkdownBlock's: the headings as big as while they are written, the lists as close
	'.cm-live-callout-text h2, .cm-live-callout-text h3, .cm-live-callout-text h4': { padding: '0', lineHeight: '1.5' },
	'.cm-live-callout-text h2': { fontSize: '1.4em' },
	'.cm-live-callout-text h3': { fontSize: '1.25em' },
	'.cm-live-callout-text h4': { fontSize: '1.1em' },
	'.cm-live-callout-text pre': { margin: '4px 0' },
	'.cm-live-callout-box .hl': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21' },
	'.cm-live-callout-box .b': { fontWeight: '700' },
	'.cm-live-callout-box .i': { fontStyle: 'italic' },
	'.cm-live-callout-box .u': { textDecoration: 'underline' },
	'.cm-live-callout-box .s': { textDecoration: 'line-through' },
	'.cm-live-callout-box .code': { fontFamily: 'var(--code-font)', fontSize: '0.9em' },
	'.cm-live-callout-box a': { color: 'inherit' },
	'a.cm-live-link': { color: 'inherit' },
	'.cm-live-picture': { padding: '4px 0', userSelect: 'none' },
	'.cm-content[contenteditable=true] .cm-live-picture': { cursor: 'default' },
	'.cm-live-picture.selected': { position: 'relative', zIndex: '2' },
	'&.cm-picture-selected .cm-selectionLayer': { display: 'none' },
	'&.cm-picture-selected .cm-content': { caretColor: 'transparent' },
	// locked, a link is a link
	'.cm-content[contenteditable=false] [data-href]': { cursor: 'pointer' },
	'.cm-live-mark': { opacity: '0.38' },
	'.cm-live-faint': { opacity: '0.55' },
	'.cm-live-bold': { fontWeight: '700' },
	'.cm-live-italic': { fontStyle: 'italic' },
	'.cm-live-underline, .cm-live-link': { textDecoration: 'underline', textUnderlineOffset: '2px' },
	'.cm-live-strike': { textDecoration: 'line-through' },
	'.cm-live-highlight': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21', borderRadius: '2px' },
	'span.cm-live-code': {
		fontFamily: 'var(--code-font)', fontVariantLigatures: 'none',
		fontSize: '0.9em',
		background: 'color-mix(in srgb, currentColor 12%, transparent)',
		borderRadius: '6px',
		padding: '1px 3px'
	},
	'.cm-live-tag': { fontWeight: '700', background: 'color-mix(in srgb, currentColor 12%, transparent)', borderRadius: '6px', padding: '0 3px' },
	'.cm-live-quote': { opacity: '0.9' },
	'.cm-live-done': { opacity: '0.6', textDecoration: 'line-through' },
	'.cm-line.cm-live-code': {
		fontFamily: 'var(--code-font)', fontVariantLigatures: 'none',
		fontSize: '0.8em',
		lineHeight: '1.6',
		background: 'color-mix(in srgb, currentColor 7%, transparent)',
		padding: '0 12px'
	},
	'.cm-line.cm-live-code-first': {
		position: 'relative', borderTopLeftRadius: '10px', borderTopRightRadius: '10px',
		paddingTop: '7px', paddingRight: '44px'
	},
	'.cm-live-code-first[data-code-language]::before': {
		content: 'attr(data-code-language)', position: 'absolute', top: '7px', left: '12px', right: '44px',
		overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', opacity: '0.55', pointerEvents: 'none'
	},
	'.cm-live-code-fence-hidden': { opacity: '0' },
	'.cm-line.cm-live-code-last': { borderBottomLeftRadius: '10px', borderBottomRightRadius: '10px', paddingBottom: '6px' },
	'.cm-line.cm-live-table': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.85em' },
	'.cm-line.cm-live-rule': {
		backgroundImage: 'linear-gradient(color-mix(in srgb, currentColor 28%, transparent), color-mix(in srgb, currentColor 28%, transparent))',
		backgroundSize: '100% 1.5px',
		backgroundPosition: '0 50%',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-bullet': { display: 'inline-block', width: '0.9em' },
	// one line for each quote, down every row, those of one line of text and those of the next
	'.cm-line.cm-live-quoted': {
		paddingLeft: 'calc(var(--quote-from) + var(--quote-room))',
		backgroundImage: 'repeating-linear-gradient(to right, color-mix(in srgb, currentColor 45%, transparent) 0 3px, transparent 3px 18px)',
		backgroundSize: 'var(--quote-room) 100%',
		backgroundPosition: 'var(--quote-from) 0',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-quote-mark': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', lineHeight: '1' },
	'.cm-live-quote-room': { display: 'inline-block', width: '18px' },
	'.cm-live-box': {
		display: 'inline-block',
		boxSizing: 'border-box',
		width: '0.95em',
		height: '0.95em',
		verticalAlign: '-0.12em',
		margin: '0 0.45em 0 0.1em',
		border: '2px solid currentColor',
		borderRadius: '0.27em',
		cursor: 'pointer'
	},
	'.cm-live-box.done': {
		background:
			"currentColor url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath d='M6 12.5l4 4 8-9' fill='none' stroke='white' stroke-width='3.2' stroke-linecap='round' stroke-linejoin='round'/%3E%3C/svg%3E\") center / 100% no-repeat"
	},
	'.cm-live-formula': { cursor: 'text' },
	'.cm-live-formula:not(.drawn), .cm-live-tex': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.88em' },
	// padding, never a margin: CodeMirror measures what is drawn by its box (see the top)
	'.cm-live-embed': { position: 'relative', padding: '6px 0', cursor: 'text' },
	// Block formulas sit outside .cm-line, where CodeMirror normally hides the browser's second highlight.
	'&:has(.cm-selectionBackground) .katex ::selection': { backgroundColor: 'transparent', color: 'inherit' },
	'.cm-live-embed pre': {
		margin: '0',
		padding: '12px 44px 12px 14px',
		borderRadius: '12px',
		background: 'color-mix(in srgb, currentColor 10%, transparent)',
		overflowX: 'auto',
		fontFamily: 'var(--code-font)', fontVariantLigatures: 'none',
		fontSize: '0.75em',
		lineHeight: '1.5',
		whiteSpace: 'pre'
	},
	'.cm-live-copy': {
		position: 'absolute',
		top: '3px',
		right: '5px',
		width: '30px',
		height: '26px',
		display: 'grid',
		placeItems: 'center',
		border: '0',
		borderRadius: '9px',
		background: 'none',
		color: 'inherit',
		opacity: '0.6',
		cursor: 'pointer'
	},
	'.cm-live-copy:hover, .cm-live-copy.done': { opacity: '1', background: 'color-mix(in srgb, currentColor 10%, transparent)' },
	'.cm-live-math': { overflowX: 'auto', overflowY: 'hidden', padding: '4px 0' },
	'.cm-live-math .katex-display': { margin: '0' },
	'.cm-live-diagram': { textAlign: 'center' },
	'.cm-live-diagram img': { maxWidth: '100%', height: 'auto' },
});

/** Live, with what it asks the page for. */
export function live(handlers: LiveHandlers, menuOpen?: () => boolean): Extension {
	return [
		liveHandlers.of(handlers),
		focusField,
		// The text menu temporarily takes keyboard focus. Keep its selection and Markdown in place.
		EditorView.focusChangeEffect.of((_state, focusing) => focusEffect.of(focusing || !!menuOpen?.())),
		selecting,
		reveal,
		blocksField,
		drawnField,
		tables({
			tables: (state) => state.field(drawnField).tables,
			held: (state) => state.field(reveal).held,
			asText(view, pos) {
				view.focus();
				view.dispatch({ selection: { anchor: pos }, effects: [focusEffect.of(true), asMarkdown.of(null)], scrollIntoView: true });
			}
		}),
		hiddenField,
		...(handlers.tasks ? [taskField, caretOffTasks, Prec.high(taskKeys), copyTasksAsTodos] : []),
		calloutsField,
		foldsField,
		calloutDecoField,
		keepCalloutCursor,
		Prec.high(calloutKeys),
		pasteInCallout,
		picturesField,
		selectPicture,
		EditorView.editorAttributes.compute([picturesField, 'selection'], (state) => ({
			class: isPictureSelection(state) ? 'cm-picture-selected' : ''
		})),
		Prec.high(pictureKeys),
		openLinks,
		livePlugin,
		languages,
		...(handlers.list ? [listPlugin] : []),
		keepBlocks,
		theme
	];
}
