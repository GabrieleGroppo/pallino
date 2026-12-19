import { EditorState, Facet, Prec, StateEffect, StateField, type Extension, type Range, type Text, type Transaction } from '@codemirror/state';
import { Decoration, EditorView, ViewPlugin, WidgetType, keymap, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { blockEmbed, liveBlocks, liveLine, tableOf, type Embed, type LiveBlock, type LiveLine } from '$lib/logic/notes/liveMarkdown';
import { bulletLineRe, headingLineRe, noteReferences, numberedLineRe } from '$lib/logic/notes/markdownBlocks';
import { calloutLook, calloutTitle, quoteLine } from '$lib/logic/notes/callouts';
import { imageLineRe, unescapeCaption } from '$lib/logic/notes/noteImages';
import { doneOf, hasButton, isDoneLast, isDoneLastLine, isItemLine, noteLists, tickedTodo, todosOf, type NoteList } from '$lib/logic/notes/noteLists';
import { TASK_REF_OPEN, caretOffTaskLines, refsAsTodosIn, taskRefs } from '$lib/logic/notes/noteTaskRefs';
import type { TaskId } from '$lib/data/ids';
import { createRawSnippet, mount, unmount } from 'svelte';
import NoteTaskBlock from './NoteTaskBlock.svelte';
import NotePicture from './NotePicture.svelte';
import NoteDiagram from './NoteDiagram.svelte';
import { picturesContext, type NotePictures } from './pictures';
import type { NoteTaskActions } from './noteTasks.svelte';
import { PATHS } from '$lib/ui/components/Icon.svelte';
import { inlinePlainText, inlineSegments, NO_REFERENCES, type References } from '$lib/logic/notes/markdownInline';
import { build as buildInline } from './Inline.svelte';
import { drawFormula } from './math';

/*
 * Live (ui/notes/LiveMarkdownLook.kt, LiveEmbeds.kt): the note drawn as it is written, in CodeMirror's decorations.
 * The text stays the one written; what LiveMarkdown says a line holds is drawn over it: its marks out of sight (faint
 * on the lines with the cursor, while the editor has the focus), a bullet's "•", a to-do's box to tick, a quote's bar,
 * a rule's line. Code blocks, diagrams and formulas are drawn whole, and written out with their marks (the fences, the
 * "$") while the cursor is on their lines, as Obsidian does: a formula of its own lines is drawn under them as it is
 * written, and a click on one drawn puts the cursor in it. Tables are drawn whole, the cursor going over them, and a
 * click opens one in its editor (EmbedPanel); one being written stays as it is written until the cursor leaves it.
 * A list has a button at the end of its first line (LiveLists.kt): its to-dos ticked out of all ("2/5"), or a handle;
 * a click opens it in its panel (ListPanel), to tick, move and untick its items.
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
	/** A table drawn whole, clicked: to its editor. */
	open(embed: Embed): void;
	/** A list's button, clicked: the list in its panel. */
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
const focusTracker = EditorView.focusChangeEffect.of((_state, focusing) => focusEffect.of(focusing));

/** Whether the text can be written in: locked, it is only read. */
const writable = (state: EditorState) => state.facet(EditorView.editable);

/** The lines with the cursor (from 0, both included), or null while the editor hasn't the focus or is locked. */
function revealedLines(state: EditorState): [number, number] | null {
	if (!state.field(focusField) || !writable(state)) return null;
	const { from, to } = state.selection.main;
	return [state.doc.lineAt(from).number - 1, state.doc.lineAt(to).number - 1];
}

// ---- the blocks, in the whole text ----

interface Blocks {
	blocks: LiveBlock[];
	refs: References;
}

function readBlocks(state: EditorState): Blocks {
	const text = state.doc.toString();
	return { blocks: liveBlocks(text.split('\n')), refs: text.includes(']:') ? noteReferences(text) : NO_REFERENCES };
}

/** What can make or unmake a block, or a link a note defines: a fence, "$$", a table's "|", "]:". */
const STRUCTURE = /[`~$|\n]|\]:/u;

/**
 * Whether [tr] can have changed the blocks: a line came or went, or a line it touched has what makes one. Most keys
 * don't, and the whole text isn't read again for them (a note of 150 KB: 2-3 ms a key).
 */
function structural(tr: Transaction): boolean {
	let found = false;
	tr.changes.iterChanges((fromA, toA, fromB, toB, inserted) => {
		if (found) return;
		const before = tr.startState.doc;
		const after = tr.state.doc;
		if (STRUCTURE.test(before.sliceString(fromA, toA)) || STRUCTURE.test(inserted.toString())) found = true;
		else if (STRUCTURE.test(before.lineAt(fromA).text) || STRUCTURE.test(after.lineAt(fromB).text) || STRUCTURE.test(after.lineAt(toB).text)) found = true;
	});
	return found;
}

const blocksField = StateField.define<Blocks>({
	create: readBlocks,
	update: (v, tr) => (tr.docChanged && structural(tr) ? readBlocks(tr.state) : v)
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

// ---- the blocks drawn whole ----

/** The blocks drawn whole, and the tables among them: only those are gone over by the cursor in one step. */
interface Drawn {
	deco: DecorationSet;
	tables: DecorationSet;
}

/**
 * The closed blocks drawn whole. With the cursor on one: code, a diagram or a formula is written out, with its marks
 * (a formula drawn under it); a table being written (the text changed there, or it was shown as written already)
 * stays as it is written, and one drawn stays drawn, the cursor going over it.
 */
function drawn(state: EditorState, before: DecorationSet | null, tr: Transaction | null): Drawn {
	const { blocks } = state.field(blocksField);
	const lines = revealedLines(state);
	const doc = state.doc;
	const out: Range<Decoration>[] = [];
	const tables: Range<Decoration>[] = [];
	for (const b of blocks) {
		if (!b.closed) continue;
		const start = doc.line(b.from + 1).from;
		const end = doc.line(b.to + 1).to;
		const here = lines != null && lines[0] <= b.to && lines[1] >= b.from;
		if (here && b.kind !== 'table') {
			if (b.kind === 'math') out.push(Decoration.widget({ widget: new MathPreview(embedOf(state, b).source), block: true, side: 1 }).range(end));
			continue;
		}
		if (here) {
			let was = false;
			before?.between(start, end, (f, t) => {
				if (f === start && t === end) was = true;
			});
			if (!was || (tr?.docChanged && changedIn(tr, start, end))) continue;
		}
		const e = embedOf(state, b);
		const d = Decoration.replace({ widget: new EmbedWidget(e.kind, e.source, e.info), block: true }).range(start, end);
		out.push(d);
		if (b.kind === 'table') tables.push(d);
	}
	return { deco: Decoration.set(out, true), tables: Decoration.set(tables) };
}

const redraw = StateEffect.define<null>();

const drawnField = StateField.define<Drawn>({
	create: (state) => drawn(state, null, null),
	update(value, tr) {
		const focus = tr.reconfigured || tr.effects.some((e) => e.is(focusEffect) || e.is(redraw));
		if (!tr.docChanged && !tr.selection && !focus) return value;
		return drawn(tr.state, value.deco.map(tr.changes), tr);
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
	const text = state.doc.toString();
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
	update: (value, tr) => (tr.docChanged || tr.effects.some((e) => e.is(redraw)) ? taskBlocks(tr.state) : value),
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
	if (!tr.selection && !tr.docChanged) return tr;
	const state = tr.state;
	const sel = state.selection.main;
	if (!sel.empty || state.field(taskField, false) == null) return tr;
	const line = state.doc.lineAt(sel.head);
	if (!taskLineAt(state, line.number)) return tr;
	const off = caretOffTaskLines(state.doc.toString(), sel.head);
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
			if (!sel.empty) return false;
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
			if (!sel.empty) return false;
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

/** A callout: its lines (from 0, both included), its kind, title and fold; where its "[!KIND]" starts and its title. */
interface CalloutBox {
	from: number;
	to: number;
	kind: string;
	title: string;
	fold: '+' | '-' | null;
	head: number;
	titleAt: number;
}

const calloutHeadRe = /^( {0,3}>[ \t]?)(\[!([\p{L}][\p{L}\p{N}_-]*)\]([+-]?)[ \t]*)(.*)$/u;
const quoteStartRe = /^ {0,3}>/;

function readCallouts(doc: Text): CalloutBox[] {
	const out: CalloutBox[] = [];
	let open: CalloutBox | null = null;
	for (let n = 0; n < doc.lines; n++) {
		const t = doc.line(n + 1).text;
		if (!t.includes('>')) {
			open = null;
			continue;
		}
		const m = t.length < 2000 ? calloutHeadRe.exec(t) : null;
		if (m) {
			open = { from: n, to: n, kind: m[3].toUpperCase(), title: m[5].trim(), fold: (m[4] || null) as '+' | '-' | null, head: m[1].length, titleAt: m[1].length + m[2].length };
			out.push(open);
		} else if (open && quoteStartRe.test(t)) open.to = n;
		else open = null;
	}
	return out;
}

/** What can make or unmake a callout: a ">", "[!", a line come or gone. */
const CALLOUT_STRUCTURE = /[>\n]|\[!/u;
function touchesCallouts(tr: Transaction): boolean {
	let found = false;
	tr.changes.iterChanges((fromA, toA, fromB, toB, inserted) => {
		if (found) return;
		const before = tr.startState.doc;
		const after = tr.state.doc;
		if (CALLOUT_STRUCTURE.test(before.sliceString(fromA, toA)) || CALLOUT_STRUCTURE.test(inserted.toString())) found = true;
		else if (before.lineAt(fromA).text.includes('>') || after.lineAt(fromB).text.includes('>') || after.lineAt(toB).text.includes('>')) found = true;
	});
	return found;
}

const calloutsField = StateField.define<CalloutBox[]>({
	create: (state) => (state.doc.length > 0 ? readCallouts(state.doc) : []),
	update: (v, tr) => (tr.docChanged && touchesCallouts(tr) ? readCallouts(tr.state.doc) : v)
});

/** Whether line [n] (from 0) is in a callout: asked of the lines in sight, one after the other. */
function calloutLines(state: EditorState): (n: number) => boolean {
	const boxes = state.field(calloutsField, false) ?? [];
	let i = 0;
	return (n) => {
		if (boxes.length === 0) return false;
		if (i > 0 && boxes[i - 1].to >= n) i = 0;
		while (i < boxes.length && boxes[i].to < n) i++;
		return i < boxes.length && boxes[i].from <= n;
	};
}

/** A callout opened or closed by its chevron: the line of its head (from 0). */
const foldEffect = StateEffect.define<number>();
/** The callouts opened or closed here, by the line of their head; the others as written ("[!TIP]-" closed). */
const foldsField = StateField.define<Map<number, boolean>>({
	create: () => new Map(),
	update(v, tr) {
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

const quoteMarkRe = /^ {0,3}>[ \t]?/u;

/**
 * A callout drawn whole, as the preview draws it (MarkdownBlock): its box in its kind's colours, its head (a button
 * that opens and closes it when it folds) and its lines. A click on it, while the note can be written in, puts the
 * cursor at the end of its head: its lines are written out, in their box.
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
			for (const l of this.lines.split('\n')) {
				const p = document.createElement('p');
				buildInline(p, inlineSegments(quoteLine(l), this.refs));
				text.append(p);
			}
			box.append(text);
		}
		wrap.append(box);
		wrap.addEventListener('mousedown', (e) => {
			if (e.button !== 0 || !writable(view.state) || (e.target as HTMLElement).closest('a')) return;
			e.preventDefault();
			view.dispatch({ selection: { anchor: view.state.doc.line(lineOfBox() + 1).to } });
			view.focus();
		});
		return wrap;
	}
	ignoreEvent() {
		return true;
	}
}

/**
 * The callouts (they are few, read in the whole text): drawn whole, as the preview draws them; one being written, the
 * cursor in it, has its lines written out in its box.
 */
function calloutDecorations(state: EditorState): DecorationSet {
	const boxes = state.field(calloutsField);
	if (boxes.length === 0) return Decoration.none;
	const open = revealedLines(state);
	const folds = state.field(foldsField);
	const { refs } = state.field(blocksField);
	const doc = state.doc;
	const out: Range<Decoration>[] = [];
	for (const c of boxes) {
		const writing = open != null && open[0] <= c.to && open[1] >= c.from;
		if (!writing) {
			const folded = c.fold != null && (folds.get(c.from) ?? c.fold === '-');
			const lines: string[] = [];
			for (let n = c.from + 1; n <= c.to; n++) lines.push(doc.line(n + 1).text.replace(quoteMarkRe, ''));
			const widget = new CalloutWidget(c.kind, c.title, c.fold, lines.join('\n'), folded, refs);
			out.push(Decoration.replace({ widget, block: true }).range(doc.line(c.from + 1).from, doc.line(c.to + 1).to));
			continue;
		}
		const tone = calloutLook(c.kind).tone;
		for (let n = c.from; n <= c.to; n++) {
			let cls = `cm-live-callout tone-${tone}`;
			if (n === c.from) cls += ' cm-live-callout-first';
			if (n === c.to) cls += ' cm-live-callout-last';
			out.push(lineOf(cls).range(doc.line(n + 1).from));
		}
	}
	return Decoration.set(out, true);
}

const calloutDecoField = StateField.define<DecorationSet>({
	create: calloutDecorations,
	update(value, tr) {
		const again = tr.reconfigured || tr.effects.some((e) => e.is(focusEffect) || e.is(foldEffect) || e.is(redraw));
		if (!tr.docChanged && !tr.selection && !again) return value;
		return calloutDecorations(tr.state);
	},
	provide: (f) => EditorView.decorations.from(f)
});

// ---- the pictures of the note, on lines of their own (NotePicture, as in the preview) ----

/** A picture, drawn as the preview draws it; a click puts the cursor on its line, written out (not locked). */
class PictureWidget extends WidgetType {
	private mounted: Record<string, unknown> | null = null;
	constructor(
		readonly path: string,
		readonly caption: string,
		readonly pictures: NotePictures
	) {
		super();
	}
	eq(o: PictureWidget) {
		return o.path === this.path && o.caption === this.caption && o.pictures === this.pictures;
	}
	get estimatedHeight() {
		return 360;
	}
	toDOM(view: EditorView) {
		const at = document.createElement('div');
		at.className = 'cm-live-picture';
		this.mounted = mount(NotePicture, { target: at, props: { path: this.path, caption: this.caption }, context: picturesContext(this.pictures) });
		// its height comes with the picture
		at.addEventListener('load', () => view.requestMeasure(), true);
		at.addEventListener('mousedown', (e) => {
			if (e.button !== 0 || !writable(view.state) || (e.target as HTMLElement).closest('a')) return;
			e.preventDefault();
			view.dispatch({ selection: { anchor: view.posAtDOM(at) } });
			view.focus();
		});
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

interface Pictures {
	/** The lines (from 0) that are a picture, with its path and caption. */
	lines: { n: number; path: string; caption: string }[];
	deco: DecorationSet;
}

function pictureLines(state: EditorState): Pictures['lines'] {
	if (!state.facet(liveHandlers)?.pictures) return [];
	const text = state.doc.toString();
	const out: Pictures['lines'] = [];
	let last = -1;
	for (let i = text.indexOf('](img/'); i >= 0; i = text.indexOf('](img/', i + 1)) {
		const line = state.doc.lineAt(i);
		if (line.number === last) continue;
		last = line.number;
		const m = imageLineRe.exec(line.text);
		if (m) out.push({ n: line.number - 1, path: m[2], caption: unescapeCaption(m[1]) });
	}
	return out;
}

function pictureDecorations(state: EditorState, lines: Pictures['lines']): DecorationSet {
	const pictures = state.facet(liveHandlers)?.pictures;
	if (!pictures || lines.length === 0) return Decoration.none;
	const open = revealedLines(state);
	const out: Range<Decoration>[] = [];
	for (const p of lines) {
		if (open != null && p.n >= open[0] && p.n <= open[1]) continue;
		const line = state.doc.line(p.n + 1);
		out.push(Decoration.replace({ widget: new PictureWidget(p.path, p.caption, pictures), block: true }).range(line.from, line.to));
	}
	return Decoration.set(out);
}

const picturesField = StateField.define<Pictures>({
	create(state) {
		const lines = pictureLines(state);
		return { lines, deco: pictureDecorations(state, lines) };
	},
	update(value, tr) {
		const again = tr.reconfigured || tr.effects.some((e) => e.is(focusEffect) || e.is(redraw));
		if (!tr.docChanged && !tr.selection && !again) return value;
		const lines = tr.docChanged ? pictureLines(tr.state) : value.lines;
		return { lines, deco: pictureDecorations(tr.state, lines) };
	},
	provide: (f) => EditorView.decorations.from(f, (v) => v.deco)
});

// ---- links: a click opens one locked, Ctrl or ⌘ and a click while writing (the preview's, in a new tab) ----

const openLinks = EditorView.domEventHandlers({
	click(e, view) {
		if (e.button !== 0) return false;
		const a = (e.target as HTMLElement | null)?.closest?.('[data-href]');
		if (!a || !view.contentDOM.contains(a)) return false;
		if (writable(view.state) && !(e.ctrlKey || e.metaKey)) return false;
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
	const text = state.doc.toString();
	if (!text.includes('<!--')) return Decoration.none;
	const open = revealedLines(state);
	const { blocks } = state.field(blocksField);
	const out: Range<Decoration>[] = [];
	const doc = state.doc;
	for (let n = 1; n < doc.lines; n++) {
		const line = doc.line(n);
		if (!line.text.includes('<!--') || !isDoneLastLine(line.text)) continue;
		const i = n - 1;
		if (open != null && i >= open[0] && i <= open[1]) continue;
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
		if (!tr.docChanged && !tr.selection && !focus) return value;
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
			found = { from, to, table: (d.spec.widget as EmbedWidget | undefined)?.kind === 'table' };
		}
	});
	return found;
}
const drawnAt = (state: EditorState, start: number) => drawnBlock(state, start, null);
const drawnEndingAt = (state: EditorState, end: number) => drawnBlock(state, null, end);

/** Where in [node]'s text the point ([x], [y]) is: null when it isn't on its text. */
function textOffsetAt(node: Element, x: number, y: number): number | null {
	const doc = node.ownerDocument as unknown as {
		caretPositionFromPoint?: (x: number, y: number) => { offsetNode: Node; offset: number } | null;
		caretRangeFromPoint?: (x: number, y: number) => { startContainer: Node; startOffset: number } | null;
		createTreeWalker: Document['createTreeWalker'];
	};
	let hit: { node: Node; offset: number } | null = null;
	if (doc.caretPositionFromPoint) {
		const p = doc.caretPositionFromPoint(x, y);
		if (p) hit = { node: p.offsetNode, offset: p.offset };
	} else if (doc.caretRangeFromPoint) {
		const r = doc.caretRangeFromPoint(x, y);
		if (r) hit = { node: r.startContainer, offset: r.startOffset };
	}
	if (!hit || hit.node.nodeType !== Node.TEXT_NODE || !node.contains(hit.node)) return null;
	let n = 0;
	const walk = doc.createTreeWalker(node, NodeFilter.SHOW_TEXT);
	for (let t = walk.nextNode(); t; t = walk.nextNode()) {
		if (t === hit.node) return n + hit.offset;
		n += t.textContent?.length ?? 0;
	}
	return null;
}

/**
 * A part drawn whole, clicked at ([x], [y]) (its block is the one starting where [box] is): a table to its editor;
 * code, a diagram or a formula written out, the cursor where the code was clicked, else at the end of what it holds.
 */
function clickInto(view: EditorView, box: HTMLElement, x: number, y: number) {
	const { state } = view;
	const line = state.doc.lineAt(view.posAtDOM(box)).number - 1;
	const b = state.field(blocksField).blocks.find((k) => k.from === line);
	if (!b) return;
	const e = embedOf(state, b);
	if (b.kind === 'table') {
		state.facet(liveHandlers)?.open(e);
		return;
	}
	let at: number;
	// nothing in it: after its opening marks, where Enter starts its first line
	if (e.innerStart === e.innerEnd && b.from !== b.to) at = state.doc.line(b.from + 1).to;
	else {
		const code = b.kind === 'code' ? box.querySelector('code') : null;
		const offset = code ? textOffsetAt(code, x, y) : null;
		at = offset == null ? e.innerEnd : Math.min(e.innerEnd, e.innerStart + offset);
	}
	view.dispatch({ selection: { anchor: at } });
	view.focus();
}

/** A formula of its own lines, drawn under them while they are written; the last one drawn stays while it can't be. */
class MathPreview extends WidgetType {
	constructor(readonly latex: string) {
		super();
	}
	eq(o: MathPreview) {
		return o.latex === this.latex;
	}
	get estimatedHeight() {
		return 56;
	}
	toDOM(view: EditorView) {
		const box = document.createElement('div');
		box.className = 'cm-live-math-preview';
		box.setAttribute('aria-hidden', 'true');
		this.fill(box, view);
		return box;
	}
	updateDOM(box: HTMLElement, view: EditorView) {
		this.fill(box, view);
		return true;
	}
	private fill(box: HTMLElement, view: EditorView) {
		const latex = this.latex.trim();
		if (latex === '') {
			box.replaceChildren();
			return;
		}
		drawFormula(latex, true, (f) => {
			box.replaceChildren(f);
			view.requestMeasure();
		});
	}
	ignoreEvent() {
		return true;
	}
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

/** A code block, a diagram, a formula of its own lines or a table, drawn whole. */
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
		if (this.kind === 'table') return (lines - 1) * 36 + 16;
		if (this.kind === 'diagram') return 220;
		if (this.kind === 'math') return 64;
		return lines * 22 + 36;
	}

	toDOM(view: EditorView): HTMLElement {
		const box = document.createElement('div');
		box.className = `cm-live-embed cm-live-${this.kind}`;
		box.setAttribute('role', 'button');
		box.setAttribute('aria-label', { code: 'Code', diagram: 'Diagram', math: 'Formula', table: 'Table', formula: 'Formula' }[this.kind] + ': edit');
		if (this.kind === 'table' && writable(view.state)) box.title = 'Click to edit';
		box.addEventListener('mousedown', (e) => {
			// locked, a part is only read: a click selects in it, as in any text
			if ((e.target as HTMLElement).closest('.cm-live-copy') || e.button !== 0 || !writable(view.state)) return;
			e.preventDefault();
			clickInto(view, box, e.clientX, e.clientY);
		});
		if (this.kind === 'code') this.code(box);
		else if (this.kind === 'math') {
			const shown = document.createElement('pre');
			shown.textContent = this.source;
			box.append(shown);
			drawFormula(this.source.trim(), true, (f) => {
				shown.replaceWith(f);
				view.requestMeasure();
			});
		} else if (this.kind === 'table') this.table(box);
		else this.diagram(box, view);
		return box;
	}

	private code(box: HTMLElement) {
		const pre = document.createElement('pre');
		pre.className = 'code';
		const code = document.createElement('code');
		code.textContent = this.source;
		pre.append(code);
		if (this.info) pre.dataset.lang = this.info;
		const copy = document.createElement('button');
		copy.type = 'button';
		copy.className = 'cm-live-copy';
		copy.setAttribute('aria-label', 'Copy code');
		copy.title = 'Copy the code';
		copy.innerHTML = COPY_ICON;
		copy.addEventListener('mousedown', (e) => e.preventDefault());
		copy.addEventListener('click', (e) => {
			e.stopPropagation();
			void copyFrom(copy, this.source);
		});
		box.append(pre, copy);
	}

	private table(box: HTMLElement) {
		const t = tableOf(this.source);
		const wrap = document.createElement('div');
		wrap.className = 'cm-live-table-wrap';
		const table = document.createElement('table');
		if (t) {
			const align = (a: string | undefined) => (a === 'Center' ? 'center' : a === 'End' ? 'right' : 'left');
			const row = (cells: string[], head: boolean) => {
				const tr = document.createElement('tr');
				cells.forEach((c, i) => {
					const cell = document.createElement(head ? 'th' : 'td');
					cell.style.textAlign = align(t.aligns[i]);
					buildInline(cell, inlineSegments(c));
					tr.append(cell);
				});
				return tr;
			};
			const thead = document.createElement('thead');
			thead.append(row(t.header, true));
			const tbody = document.createElement('tbody');
			for (const r of t.rows) tbody.append(row(r, false));
			table.append(thead, tbody);
		}
		wrap.append(table);
		box.append(wrap);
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
		box.addEventListener('load', () => view.requestMeasure(), true);
		this.resized = new ResizeObserver(() => view.requestMeasure());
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
		box.addEventListener('mousedown', (e) => {
			if (e.button !== 0) return;
			e.preventDefault();
			const at = view.posAtDOM(box);
			const mark = view.state.sliceDoc(at + 3, at + 4);
			if (mark !== ' ' && mark !== 'x' && mark !== 'X') return;
			const change = { from: at + 3, to: at + 4, insert: mark === ' ' ? 'x' : ' ' };
			// in a list that keeps its ticked at the bottom (done-last), the list written again in its new order
			const doc = view.state.doc;
			const line = doc.lineAt(at);
			const lists = view.plugin(listPlugin)?.lists ?? noteLists(doc.toString());
			const kept = lists.some((l) => isDoneLast(l) && line.number - 1 >= l.firstLine && line.from <= l.end);
			if (!kept) return view.dispatch({ changes: change, userEvent: 'input' });
			const text = doc.toString();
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

class BarWidget extends WidgetType {
	eq() {
		return true;
	}
	toDOM() {
		const s = document.createElement('span');
		s.className = 'cm-live-bar';
		return s;
	}
	ignoreEvent() {
		return false;
	}
}
const bar = Decoration.replace({ widget: new BarWidget() });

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
function itemLine(level: number): Decoration {
	return (itemLines[level] ??= Decoration.line({
		class: 'cm-live-li',
		attributes: { style: `padding-left: ${level * LIST_STEP + LIST_MARK}em; text-indent: -${LIST_MARK}em` }
	}));
}

/** What a line is among the others, for how it is drawn: its list level, if it is an item; in a callout; a heading's room above. */
interface LineContext {
	level: number;
	callout: boolean;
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
	for (const [a, b] of l.marks) out.push((open ? markOf('cm-live-mark') : hidden).range(at + a, at + b));
	for (const s of l.spans) out.push((s.href ? linkOf(s.href) : markOf(`cm-live-${s.look}`)).range(at + s.from, at + s.to));
	// an item of a list, not in a quote: as far in as its level, its bullet, box or number in the room before its words
	const item = !open && ctx.level >= 0 && l.look !== 'quote';
	const indent = item ? /^[ \t]*/.exec(text)![0].length : 0;
	if (item) {
		out.push(itemLine(ctx.level).range(at));
		if (indent > 0) out.push(hidden.range(at, at + indent));
	}
	if (l.bullet != null) {
		if (open) out.push(markOf('cm-live-mark').range(at + l.bullet, at + l.bullet + 1));
		else if (item && !l.todo) {
			let words = l.bullet + 1;
			while (words < text.length && (text[words] === ' ' || text[words] === '\t')) words++;
			out.push(bullets[ctx.level % 2].range(at + l.bullet, at + words));
		} else if (!l.todo) out.push(bullet.range(at + l.bullet, at + l.bullet + 1));
	}
	if (l.todo) {
		// the space after the box is in its room, as a bullet's
		const end = l.todo.at + 5 + (item && text[l.todo.at + 5] === ' ' ? 1 : 0);
		const box = open ? markOf('cm-live-mark') : Decoration.replace({ widget: new BoxWidget(l.todo.done, inlinePlainText(text.slice(l.todo.at + 5)).trim()) });
		out.push(box.range(at + l.todo.at, at + (open ? l.todo.at + 5 : end)));
	}
	if (item && l.bullet == null && !l.todo) {
		const num = numberedLineRe.exec(text);
		if (num) out.push(markOf('cm-live-num').range(at + indent, at + text.length - num[3].length));
	}
	// a callout's ">" go with the space after them: its box has its edge
	for (const q of l.quotes) {
		if (open) out.push(markOf('cm-live-mark').range(at + q, at + q + 1));
		else if (ctx.callout) out.push(hidden.range(at + q, at + q + (text[q + 1] === ' ' ? 2 : 1)));
		else out.push(bar.range(at + q, at + q + 1));
	}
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

function indentWidth(t: string): number {
	let w = 0;
	for (const c of t) {
		if (c === ' ') w++;
		else if (c === '\t') w += 4;
		else break;
	}
	return w;
}

/**
 * The level of each list item, as the preview reads it (markdownBlocks, nested): an item further in than the one above
 * is under it, up to 3; -1 for a line that isn't an item. Asked line after line, each answer is a step; asked out of
 * order, the list is read again from its start above (at most 300 lines up).
 */
function listLevels(doc: Text): (n: number, text: string) => number {
	let stack: number[] = [];
	let next = -1;
	const feed = (t: string): number => {
		if (t.trim() === '') return -1;
		if (!isListText(t)) {
			stack = [];
			return -1;
		}
		const w = indentWidth(t);
		while (stack.length > 0 && stack[stack.length - 1] > w) stack.pop();
		if (stack.length === 0 || stack[stack.length - 1] < w) stack.push(w);
		return Math.min(stack.length - 1, 3);
	};
	return (n, text) => {
		if (n !== next) {
			stack = [];
			let start = n;
			while (start > 0 && n - start < 300) {
				const above = doc.line(start).text;
				if (above.trim() !== '' && !isListText(above)) break;
				start--;
			}
			for (let i = start; i < n; i++) feed(doc.line(i + 1).text);
		}
		next = n + 1;
		return feed(text);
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

class LiveLines {
	decorations: DecorationSet;

	constructor(view: EditorView) {
		this.decorations = this.build(view);
	}

	update(u: ViewUpdate) {
		if (u.docChanged || u.viewportChanged || u.selectionSet || u.transactions.some((t) => t.reconfigured || t.effects.some((e) => e.is(focusEffect) || e.is(redraw) || e.is(foldEffect)))) {
			this.decorations = this.build(u.view);
		}
	}

	build(view: EditorView): DecorationSet {
		const { state } = view;
		const doc = state.doc;
		const { blocks, refs } = state.field(blocksField);
		const open = revealedLines(state);
		const out: Range<Decoration>[] = [];
		const levels = listLevels(doc);
		const inCallout = calloutLines(state);
		let k = 0;
		for (const { from, to } of view.visibleRanges) {
			let pos = from;
			while (pos <= to) {
				const line = doc.lineAt(pos);
				const n = line.number - 1;
				pos = line.to + 1;
				while (k < blocks.length && blocks[k].to < n) k++;
				const b = k < blocks.length && blocks[k].from <= n ? blocks[k] : null;
				if (b && b.closed && drawnAt(state, doc.line(b.from + 1).from)) continue;
				if (b && b.kind !== 'table') {
					// code, a diagram or a formula as it is written, in the typewriter font, on one box with its fences
					const single = b.kind === 'math' && b.from === b.to;
					const fence = !single && (n === b.from || (b.closed && n === b.to));
					let cls = 'cm-live-code';
					if (n === b.from) cls += ' cm-live-code-first';
					if (n === b.to) cls += ' cm-live-code-last';
					out.push(lineOf(cls).range(line.from));
					// a fence faint in its words, not in its line: the box's ground is of the text's colour
					if (fence && line.length > 0) out.push(markOf('cm-live-mark').range(line.from, line.to));
					if (single) {
						// "$$ x $$" on one line: its marks faint
						const a = line.text.indexOf('$$');
						const z = line.text.lastIndexOf('$$');
						if (a >= 0) out.push(markOf('cm-live-mark').range(line.from + a, line.from + a + 2));
						if (z >= a + 2) out.push(markOf('cm-live-mark').range(line.from + z, line.from + z + 2));
					}
					continue;
				}
				const here = open != null && n >= open[0] && n <= open[1];
				// an empty line is a little room between blocks, not a line's height (but the one being written)
				if (line.length === 0 || (line.length < 200 && line.text.trim() === '')) {
					if (!here) out.push(lineOf('cm-live-blank').range(line.from));
					continue;
				}
				if (line.length > 4000) continue;
				const l = liveLine(line.text, refs);
				const heading = l.look === 'h1' || l.look === 'h2' || l.look === 'h3' || l.look === 'h4' ? headingRoom(doc, n) : null;
				decorate(out, l, line.text, line.from, here, { level: levels(n, line.text), callout: inCallout(n), heading });
			}
		}
		return Decoration.set(out, true);
	}
}

const livePlugin = ViewPlugin.fromClass(LiveLines, { decorations: (v) => v.decorations });

/**
 * ↓ or ↑ to the line of a block drawn whole that isn't a table: the cursor goes into it, at its first or its last
 * line, and it is written out. CodeMirror alone would go over it, as over a table. A line wrapped on more than one row
 * is gone through first.
 */
function enterBlock(view: EditorView, down: boolean): boolean {
	const { state } = view;
	const sel = state.selection.main;
	if (!sel.empty) return false;
	const line = state.doc.lineAt(sel.head);
	if (down ? line.number === state.doc.lines : line.number === 1) return false;
	const next = state.doc.line(line.number + (down ? 1 : -1));
	const d = down ? drawnAt(state, next.from) : drawnEndingAt(state, next.to);
	if (!d || d.table) return false;
	const moved = view.moveVertically(sel, down);
	if (moved.head >= line.from && moved.head <= line.to) return false;
	view.dispatch({ selection: { anchor: down ? d.from : d.to }, scrollIntoView: true });
	return true;
}

/**
 * Backspace just after a block drawn whole, and Delete just before it, would break its fence or take it all. A table
 * stays as it is (LiveMarkdown.keptWhole), its editor takes it away; code, a diagram or a formula is written out, the
 * cursor going into it. ↓ and ↑ go into them too (enterBlock).
 */
const keepBlocks = keymap.of([
	{ key: 'ArrowDown', run: (view) => enterBlock(view, true) },
	{ key: 'ArrowUp', run: (view) => enterBlock(view, false) },
	{
		key: 'Backspace',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (!sel.empty || sel.head === 0) return false;
			if (drawnEndingAt(state, sel.head)) return true;
			if (sel.head !== state.doc.lineAt(sel.head).from) return false;
			const d = drawnEndingAt(state, sel.head - 1);
			if (!d) return false;
			if (!d.table) view.dispatch({ selection: { anchor: d.to } });
			return true;
		}
	},
	{
		key: 'Delete',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (!sel.empty || sel.head === state.doc.length) return false;
			if (drawnAt(state, sel.head)) return true;
			if (sel.head !== state.doc.lineAt(sel.head).to) return false;
			const d = drawnAt(state, sel.head + 1);
			if (!d) return false;
			if (!d.table) view.dispatch({ selection: { anchor: d.from } });
			return true;
		}
	}
]);

// ---- the buttons of the lists (LiveLists.kt) ----

/** A list's button, at the end of its first line: the to-dos ticked out of all ([count]), or a handle. */
class ListButtonWidget extends WidgetType {
	constructor(
		readonly count: string | null,
		readonly all: boolean,
		readonly label: string,
		readonly doneLast: boolean
	) {
		super();
	}
	eq(o: ListButtonWidget) {
		return o.count === this.count && o.all === this.all && o.label === this.label && o.doneLast === this.doneLast;
	}
	toDOM(view: EditorView) {
		const b = document.createElement('span');
		b.className = 'cm-live-list' + (this.all ? ' all' : '');
		b.setAttribute('role', 'button');
		b.setAttribute('aria-label', this.label);
		b.title = 'Open the list';
		const icon = (name: string) => {
			const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
			svg.setAttribute('viewBox', '0 0 24 24');
			svg.setAttribute('aria-hidden', 'true');
			// the paths are Icon.svelte's own constants, never text from a note
			svg.innerHTML = PATHS[name];
			b.append(svg);
		};
		// the ticked go to the bottom by themselves
		if (this.doneLast) icon('arrowDown');
		icon(this.count != null ? 'listCheck' : 'grip');
		if (this.count != null) b.append(this.count);
		// as high as the line's first row, the pill in its middle
		const at = document.createElement('span');
		at.className = 'cm-live-list-at';
		at.contentEditable = 'false';
		at.append(b);
		b.addEventListener('mousedown', (e) => {
			if (e.button !== 0) return;
			e.preventDefault();
			e.stopPropagation();
			const line = view.state.doc.lineAt(view.posAtDOM(at)).number - 1;
			const list = view.plugin(listPlugin)?.lists.find((l) => l.firstLine === line);
			const open = view.state.facet(liveHandlers)?.list;
			if (list && open) open(list);
		});
		return at;
	}
	ignoreEvent() {
		return true;
	}
}

const listedLine = Decoration.line({ class: 'cm-live-listed' });

/** The buttons of the lists in sight; the lists are read again from the whole text at each change. */
class ListButtons {
	lists: NoteList[];
	decorations: DecorationSet;

	constructor(view: EditorView) {
		this.lists = noteLists(view.state.doc.toString());
		this.decorations = this.build(view);
	}

	update(u: ViewUpdate) {
		if (u.docChanged) this.lists = noteLists(u.state.doc.toString());
		if (u.docChanged || u.viewportChanged) this.decorations = this.build(u.view);
	}

	build(view: EditorView): DecorationSet {
		const doc = view.state.doc;
		const out: Range<Decoration>[] = [];
		const ranges = view.visibleRanges;
		for (const list of this.lists) {
			if (!hasButton(list)) continue;
			const line = doc.line(list.firstLine + 1);
			if (!ranges.some((r) => line.from <= r.to && line.to >= r.from)) continue;
			const todos = todosOf(list);
			const done = doneOf(list);
			const count = todos > 0 ? `${done}/${todos}` : null;
			const label = (todos > 0 ? `List, ${done} of ${todos} done` : 'Move the list’s items') + (isDoneLast(list) ? ', checked to the bottom' : '');
			out.push(listedLine.range(line.from));
			out.push(Decoration.widget({ widget: new ListButtonWidget(count, todos > 0 && done === todos, label, isDoneLast(list)), side: -1 }).range(line.from));
		}
		return Decoration.set(out, true);
	}
}

const listPlugin = ViewPlugin.fromClass(ListButtons, { decorations: (v) => v.decorations });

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
	// an empty line: about 10 px between the blocks around it, not a line's height
	'.cm-line.cm-live-blank': { lineHeight: '4px', fontSize: '4px' },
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
	'.cm-line.cm-live-callout': {
		background: 'var(--c-bg)',
		color: 'var(--callout-text, #1b1b21)',
		boxShadow: 'inset 4px 0 0 var(--c-accent)',
		paddingLeft: '16px',
		paddingRight: '14px',
		opacity: '1'
	},
	'.cm-line.cm-live-callout-first': { borderTopLeftRadius: '12px', borderTopRightRadius: '12px', paddingTop: '10px' },
	'.cm-line.cm-live-callout-last': { borderBottomLeftRadius: '12px', borderBottomRightRadius: '12px', paddingBottom: '10px' },
	'.cm-live-callout .cm-live-quote': { opacity: '1' },
	'.cm-live-callout .hl, .cm-live-callout .cm-live-highlight': { color: '#1b1b21' },
	// drawn whole: MarkdownBlock's callout
	'.cm-live-callout-wrap': { padding: '4px 0' },
	'.cm-live-callout-box': {
		borderRadius: '12px',
		background: 'var(--c-bg)',
		color: 'var(--callout-text, #1b1b21)',
		boxShadow: 'inset 4px 0 0 var(--c-accent)',
		padding: '10px 14px 10px 16px',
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
		fontWeight: '700',
		fontSize: '0.88em',
		lineHeight: '1.35',
		border: '0',
		background: 'none',
		padding: '0',
		textAlign: 'left',
		width: '100%',
		font: 'inherit'
	},
	'button.cm-live-callout-head': { cursor: 'pointer', fontWeight: '700', fontSize: '0.88em' },
	'.cm-live-callout-head svg': { fill: 'none', stroke: 'currentColor', strokeWidth: '2', strokeLinecap: 'round', strokeLinejoin: 'round', flex: 'none' },
	'.cm-live-callout-title': { minWidth: '0' },
	'.cm-live-callout-chevron': { display: 'flex', transition: 'transform 0.15s ease' },
	'.cm-live-callout-chevron.open': { transform: 'rotate(180deg)' },
	'.cm-live-callout-text p': { margin: '0' },
	'.cm-live-callout-box .hl': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21' },
	'.cm-live-callout-box .b': { fontWeight: '700' },
	'.cm-live-callout-box .i': { fontStyle: 'italic' },
	'.cm-live-callout-box .u': { textDecoration: 'underline' },
	'.cm-live-callout-box .s': { textDecoration: 'line-through' },
	'.cm-live-callout-box .code': { fontFamily: 'var(--code-font)', fontSize: '0.9em' },
	'.cm-live-callout-box a': { color: 'inherit' },
	'a.cm-live-link': { color: 'inherit' },
	'.cm-live-picture': { padding: '4px 0' },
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
	'.cm-line.cm-live-code-first': { borderTopLeftRadius: '10px', borderTopRightRadius: '10px', paddingTop: '6px' },
	'.cm-line.cm-live-code-last': { borderBottomLeftRadius: '10px', borderBottomRightRadius: '10px', paddingBottom: '6px' },
	'.cm-line.cm-live-table': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.85em' },
	'.cm-line.cm-live-rule': {
		backgroundImage: 'linear-gradient(color-mix(in srgb, currentColor 28%, transparent), color-mix(in srgb, currentColor 28%, transparent))',
		backgroundSize: '100% 1.5px',
		backgroundPosition: '0 50%',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-bullet': { display: 'inline-block', width: '0.9em' },
	'.cm-live-bar': {
		display: 'inline-block',
		width: '3px',
		height: '1.25em',
		verticalAlign: '-0.25em',
		borderRadius: '2px',
		background: 'color-mix(in srgb, currentColor 45%, transparent)',
		margin: '0 8px 0 2px'
	},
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
	// a list's button, at the end of its first line: the line keeps room for it
	'.cm-line.cm-live-listed': { position: 'relative', paddingRight: '5em' },
	'.cm-live-list-at': { position: 'absolute', right: '0', top: '0', height: '1lh', display: 'flex', alignItems: 'center', textIndent: '0' },
	'.cm-live-list': {
		height: '24px',
		boxSizing: 'border-box',
		display: 'inline-flex',
		alignItems: 'center',
		gap: '4px',
		padding: '0 8px',
		borderRadius: '12px',
		background: 'color-mix(in srgb, currentColor 10%, transparent)',
		fontSize: '13px',
		fontWeight: '600',
		lineHeight: '1',
		fontVariantNumeric: 'tabular-nums',
		whiteSpace: 'nowrap',
		cursor: 'pointer',
		userSelect: 'none',
		opacity: '0.85'
	},
	'.cm-live-list:hover': { background: 'color-mix(in srgb, currentColor 18%, transparent)', opacity: '1' },
	'.cm-live-list svg': { width: '14px', height: '14px', fill: 'none', stroke: 'currentColor', strokeWidth: '2', strokeLinecap: 'round', strokeLinejoin: 'round' },
	'.cm-live-list.all': { background: 'var(--accent, currentColor)', color: 'var(--on-accent, #fff)', opacity: '1' },
	'.cm-live-formula': { cursor: 'text' },
	'.cm-live-formula:not(.drawn), .cm-live-tex': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.88em' },
	// padding, never a margin: CodeMirror measures what is drawn by its box (see the top)
	'.cm-live-embed': { position: 'relative', padding: '6px 0', cursor: 'text' },
	'.cm-live-embed.cm-live-table': { cursor: 'pointer' },
	'.cm-live-table:hover .cm-live-table-wrap': { boxShadow: '0 0 0 2px color-mix(in srgb, currentColor 22%, transparent)', borderRadius: '8px' },
	'.cm-live-math-preview': { textAlign: 'center', padding: '4px 0 8px', overflowX: 'auto', overflowY: 'hidden' },
	'.cm-live-math-preview .katex-display': { margin: '0' },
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
		top: '12px',
		right: '6px',
		width: '32px',
		height: '32px',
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
	'.cm-live-table-wrap': { overflowX: 'auto' },
	'.cm-live-table table': { borderCollapse: 'collapse', fontSize: '0.85em', minWidth: '100%' },
	'.cm-live-table th': { background: 'color-mix(in srgb, currentColor 12%, transparent)', fontWeight: '700' },
	'.cm-live-table th, .cm-live-table td': { padding: '6px 12px', borderBottom: '1px solid color-mix(in srgb, currentColor 22%, transparent)' },
	'.cm-live-table .hl': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21' },
	'.cm-live-table .b': { fontWeight: '700' },
	'.cm-live-table .i': { fontStyle: 'italic' },
	'.cm-live-table .code': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.9em' },
	'.cm-live-table a': { color: 'inherit' }
});

/** Live, with what it asks the page for. */
export function live(handlers: LiveHandlers): Extension {
	return [
		liveHandlers.of(handlers),
		focusField,
		focusTracker,
		blocksField,
		drawnField,
		hiddenField,
		...(handlers.tasks ? [taskField, caretOffTasks, Prec.high(taskKeys), copyTasksAsTodos] : []),
		calloutsField,
		foldsField,
		calloutDecoField,
		picturesField,
		openLinks,
		livePlugin,
		...(handlers.list ? [listPlugin] : []),
		keepBlocks,
		theme
	];
}
