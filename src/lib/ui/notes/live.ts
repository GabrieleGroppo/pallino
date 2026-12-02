import { Facet, StateEffect, StateField, type EditorState, type Extension, type Range, type Transaction } from '@codemirror/state';
import { Decoration, EditorView, ViewPlugin, WidgetType, keymap, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { blockEmbed, formulaStarted, liveBlocks, liveLine, tableOf, type Embed, type LiveBlock, type LiveLine } from '$lib/logic/notes/liveMarkdown';
import { noteReferences } from '$lib/logic/notes/markdownBlocks';
import { inlinePlainText, inlineSegments, NO_REFERENCES, type References } from '$lib/logic/notes/markdownInline';
import { build as buildInline } from './Inline.svelte';
import { drawDiagram, lookOf } from './diagrams';
import { drawFormula } from './math';

/*
 * Live (ui/notes/LiveMarkdownLook.kt, LiveEmbeds.kt): the note drawn as it is written, in CodeMirror's decorations.
 * The text stays the one written; what LiveMarkdown says a line holds is drawn over it: its marks out of sight (faint
 * on the lines with the cursor, while the editor has the focus), a bullet's "•", a to-do's box to tick, a quote's bar,
 * a rule's line. Code blocks, diagrams, formulas and tables are drawn whole, the cursor going over them; a click opens
 * one in its editor (EmbedPanel). One being written (its fence just closed, the cursor on it) stays as it is written
 * until the cursor leaves it.
 *
 * Only the lines in sight are decorated, so a note of 150 KB types as a short one; the blocks are found in the whole
 * text, once for each change.
 */

/** What Live asks the note's page for. */
export interface LiveHandlers {
	/** A part drawn whole, clicked: to its editor. */
	open(embed: Embed): void;
	/** "$$" typed: a new formula, its marks from [at], on lines of its own ([alone]) or in the line. */
	formula(at: number, alone: boolean): void;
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

/** The lines with the cursor (from 0, both included), or null while the editor hasn't the focus. */
function revealedLines(state: EditorState): [number, number] | null {
	if (!state.field(focusField)) return null;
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

function embedOf(state: EditorState, b: LiveBlock): Embed {
	const doc = state.doc;
	return blockEmbed(
		doc.sliceString(0, doc.line(b.to + 1).to),
		b,
		(n) => doc.line(n + 1).from,
		(n) => doc.line(n + 1).to
	);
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

/**
 * The closed blocks drawn whole. With the cursor on one: one being written (the text changed there, or it was shown
 * as written already) stays as it is written; one drawn stays drawn, the cursor going over it.
 */
function drawn(state: EditorState, before: DecorationSet | null, tr: Transaction | null): DecorationSet {
	const { blocks } = state.field(blocksField);
	const lines = revealedLines(state);
	const doc = state.doc;
	const out: Range<Decoration>[] = [];
	for (const b of blocks) {
		if (!b.closed) continue;
		const start = doc.line(b.from + 1).from;
		const end = doc.line(b.to + 1).to;
		if (lines && lines[0] <= b.to && lines[1] >= b.from) {
			let was = false;
			before?.between(start, end, (f, t) => {
				if (f === start && t === end) was = true;
			});
			if (!was || (tr?.docChanged && changedIn(tr, start, end))) continue;
		}
		const e = embedOf(state, b);
		out.push(Decoration.replace({ widget: new EmbedWidget(e.kind, e.source, e.info), block: true }).range(start, end));
	}
	return Decoration.set(out);
}

const redraw = StateEffect.define<null>();

const drawnField = StateField.define<DecorationSet>({
	create: (state) => drawn(state, null, null),
	update(value, tr) {
		const focus = tr.effects.some((e) => e.is(focusEffect) || e.is(redraw));
		if (!tr.docChanged && !tr.selection && !focus) return value;
		return drawn(tr.state, value.map(tr.changes), tr);
	},
	provide: (f) => [EditorView.decorations.from(f), EditorView.atomicRanges.of((view) => view.state.field(f))]
});

/** The block drawn whole from [start], if any. */
function drawnAt(state: EditorState, start: number): { from: number; to: number } | null {
	let found: { from: number; to: number } | null = null;
	state.field(drawnField).between(start, start, (from, to) => {
		if (from === start) found = { from, to };
	});
	return found;
}

/** A part drawn whole, opened in its editor: its block is the one starting at [pos]. */
function openBlockAt(view: EditorView, pos: number) {
	const handlers = view.state.facet(liveHandlers);
	if (!handlers) return;
	const line = view.state.doc.lineAt(pos).number - 1;
	const b = view.state.field(blocksField).blocks.find((x) => x.from === line);
	if (b) handlers.open(embedOf(view.state, b));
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
		box.title = 'Click to edit';
		box.addEventListener('mousedown', (e) => {
			if ((e.target as HTMLElement).closest('.cm-live-copy') || e.button !== 0) return;
			e.preventDefault();
			openBlockAt(view, view.posAtDOM(box));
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

	private diagram(box: HTMLElement, view: EditorView) {
		const shown = document.createElement('pre');
		shown.textContent = this.source;
		box.append(shown);
		// the colours of what it is on, once it is in the page
		requestAnimationFrame(() => {
			if (!box.isConnected) return;
			void drawDiagram(this.source, lookOf(box)).then((d) => {
				if (d?.kind !== 'drawn' || !box.isConnected) return;
				const img = document.createElement('img');
				img.src = d.src;
				img.alt = 'Diagram';
				img.width = d.width;
				img.height = d.height;
				shown.replaceWith(img);
				view.requestMeasure();
			});
		});
	}

	ignoreEvent() {
		return true;
	}
}

// ---- what is drawn in a line ----

class BulletWidget extends WidgetType {
	eq() {
		return true;
	}
	toDOM() {
		const s = document.createElement('span');
		s.className = 'cm-live-bullet';
		s.textContent = '•';
		return s;
	}
	ignoreEvent() {
		return false;
	}
}
const bullet = Decoration.replace({ widget: new BulletWidget() });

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
			view.dispatch({ changes: { from: at + 3, to: at + 4, insert: mark === ' ' ? 'x' : ' ' }, userEvent: 'input' });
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

/** A formula in a line, drawn whole: a click opens it in its editor. */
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
			if (e.button !== 0) return;
			e.preventDefault();
			const at = view.posAtDOM(s);
			const line = view.state.doc.lineAt(at);
			const f = liveLine(line.text, view.state.field(blocksField).refs).formulas.find((x) => line.from + x.from === at);
			if (!f) return;
			const marks = line.text.startsWith('$$', f.from) ? 2 : 1;
			view.state.facet(liveHandlers)?.open({
				kind: 'formula',
				start: line.from + f.from,
				end: line.from + f.to,
				innerStart: line.from + f.from + marks,
				innerEnd: line.from + f.to - marks,
				source: f.latex,
				info: ''
			});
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

/** [l]'s decorations, line [text] from [at]: its marks faint when [open] (the cursor on it), else out of sight. */
function decorate(out: Range<Decoration>[], l: LiveLine, text: string, at: number, open: boolean, touching: [number, number] | null, formulas: Range<Decoration>[]) {
	if (l.look && !(l.look === 'rule' && open)) out.push(lineOf(`cm-live-${l.look}`).range(at));
	for (const [a, b] of l.marks) out.push((open ? markOf('cm-live-mark') : hidden).range(at + a, at + b));
	for (const s of l.spans) out.push(markOf(`cm-live-${s.look}`).range(at + s.from, at + s.to));
	if (l.bullet != null) out.push(bullet.range(at + l.bullet, at + l.bullet + 1));
	if (l.todo) {
		const box = open ? markOf('cm-live-mark') : Decoration.replace({ widget: new BoxWidget(l.todo.done, inlinePlainText(text.slice(l.todo.at + 5)).trim()) });
		out.push(box.range(at + l.todo.at, at + l.todo.at + 5));
	}
	for (const q of l.quotes) out.push((open ? markOf('cm-live-mark') : bar).range(at + q, at + q + 1));
	for (const f of l.formulas) {
		const from = at + f.from;
		const to = at + f.to;
		// written out only where the selection takes in some of it: a cursor before or after it leaves it drawn
		if (touching && touching[0] < to && touching[1] > from) continue;
		const d = Decoration.replace({ widget: new FormulaWidget(f.latex) }).range(from, to);
		out.push(d);
		formulas.push(d);
	}
}

class LiveLines {
	decorations: DecorationSet;
	formulas: DecorationSet = Decoration.none;

	constructor(view: EditorView) {
		this.decorations = this.build(view);
	}

	update(u: ViewUpdate) {
		if (u.docChanged || u.viewportChanged || u.selectionSet || u.transactions.some((t) => t.effects.some((e) => e.is(focusEffect) || e.is(redraw)))) {
			this.decorations = this.build(u.view);
		}
	}

	build(view: EditorView): DecorationSet {
		const { state } = view;
		const doc = state.doc;
		const { blocks, refs } = state.field(blocksField);
		const open = revealedLines(state);
		const sel = state.selection.main;
		const touching: [number, number] | null = open ? [sel.from, sel.to] : null;
		const out: Range<Decoration>[] = [];
		const formulas: Range<Decoration>[] = [];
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
				if (b && (b.kind === 'code' || b.kind === 'diagram')) {
					// code as it is written, in the typewriter font, on one box with its fences
					const fence = n === b.from || (b.closed && n === b.to);
					let cls = 'cm-live-code';
					if (n === b.from) cls += ' cm-live-code-first';
					if (n === b.to) cls += ' cm-live-code-last';
					if (fence) cls += ' cm-live-fence';
					out.push(lineOf(cls).range(line.from));
					continue;
				}
				// a formula's lines as they are written
				if (b && b.kind === 'math') continue;
				if (line.length > 4000 || line.length === 0) continue;
				decorate(out, liveLine(line.text, refs), line.text, line.from, open != null && n >= open[0] && n <= open[1], touching, formulas);
			}
		}
		this.formulas = Decoration.set(formulas, true);
		return Decoration.set(out, true);
	}
}

const livePlugin = ViewPlugin.fromClass(LiveLines, {
	decorations: (v) => v.decorations,
	provide: (p) => EditorView.atomicRanges.of((view) => view.plugin(p)?.formulas ?? Decoration.none)
});

/** The block drawn whole that ends at [end], if any. */
function drawnEndingAt(state: EditorState, end: number): { from: number; to: number } | null {
	let found: { from: number; to: number } | null = null;
	state.field(drawnField).between(end, end, (from, to) => {
		if (to === end) found = { from, to };
	});
	return found;
}

/**
 * Backspace just after a block drawn whole, and Delete just before it, would break its fence or take it all: nothing
 * happens, and the block stays (LiveMarkdown.keptWhole). Its editor takes it away.
 */
const keepBlocks = keymap.of([
	{
		key: 'Backspace',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (!sel.empty || sel.head === 0) return false;
			if (drawnEndingAt(state, sel.head)) return true;
			return sel.head === state.doc.lineAt(sel.head).from && drawnEndingAt(state, sel.head - 1) != null;
		}
	},
	{
		key: 'Delete',
		run(view) {
			const { state } = view;
			const sel = state.selection.main;
			if (!sel.empty || sel.head === state.doc.length) return false;
			if (drawnAt(state, sel.head)) return true;
			return sel.head === state.doc.lineAt(sel.head).to && drawnAt(state, sel.head + 1) != null;
		}
	}
]);

/** "$$" typed: its formula's editor opens (NoteEmbeds.formulaStarted). The text is read only when it ends in them. */
const dollars = EditorView.updateListener.of((u) => {
	if (!u.docChanged || !u.transactions.some((t) => t.isUserEvent('input.type'))) return;
	const handlers = u.state.facet(liveHandlers);
	if (!handlers) return;
	const head = u.state.selection.main.head;
	if (!u.state.selection.main.empty || u.state.sliceDoc(head - 2, head) !== '$$') return;
	const started = formulaStarted(u.startState.doc.toString(), u.state.doc.toString(), head);
	if (started) queueMicrotask(() => handlers.formula(started.at, started.alone));
});

/** Draws the parts again: their look changed (the theme, the colour). */
export function redrawLive(view: EditorView) {
	view.dispatch({ effects: redraw.of(null) });
}

const theme = EditorView.baseTheme({
	'.cm-live-h1': { fontSize: '1.45em', fontWeight: '700', lineHeight: '1.3' },
	'.cm-live-h2': { fontSize: '1.2em', fontWeight: '700' },
	'.cm-live-h3': { fontSize: '1.05em', fontWeight: '700' },
	'.cm-live-h4': { fontWeight: '700', opacity: '0.8' },
	'.cm-live-mark': { opacity: '0.38' },
	'.cm-live-faint': { opacity: '0.55' },
	'.cm-live-bold': { fontWeight: '700' },
	'.cm-live-italic': { fontStyle: 'italic' },
	'.cm-live-underline, .cm-live-link': { textDecoration: 'underline', textUnderlineOffset: '2px' },
	'.cm-live-strike': { textDecoration: 'line-through' },
	'.cm-live-highlight': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21', borderRadius: '2px' },
	'span.cm-live-code': {
		fontFamily: "ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace",
		fontSize: '0.9em',
		background: 'color-mix(in srgb, currentColor 12%, transparent)',
		borderRadius: '6px',
		padding: '1px 3px'
	},
	'.cm-live-tag': { fontWeight: '700', background: 'color-mix(in srgb, currentColor 12%, transparent)', borderRadius: '6px', padding: '0 3px' },
	'.cm-live-quote': { opacity: '0.9' },
	'.cm-live-done': { opacity: '0.6', textDecoration: 'line-through' },
	'.cm-line.cm-live-code': {
		fontFamily: "ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace",
		fontSize: '0.8em',
		lineHeight: '1.6',
		background: 'color-mix(in srgb, currentColor 7%, transparent)',
		padding: '0 12px'
	},
	'.cm-line.cm-live-code-first': { borderTopLeftRadius: '10px', borderTopRightRadius: '10px', paddingTop: '6px' },
	'.cm-line.cm-live-code-last': { borderBottomLeftRadius: '10px', borderBottomRightRadius: '10px', paddingBottom: '6px' },
	'.cm-line.cm-live-fence': { color: 'color-mix(in srgb, currentColor 45%, transparent)' },
	'.cm-line.cm-live-table': { fontFamily: "ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace", fontSize: '0.85em' },
	'.cm-line.cm-live-rule': {
		backgroundImage: 'linear-gradient(color-mix(in srgb, currentColor 28%, transparent), color-mix(in srgb, currentColor 28%, transparent))',
		backgroundSize: '100% 1.5px',
		backgroundPosition: '0 50%',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-bullet': { display: 'inline-block', width: '0.9em', fontWeight: '700' },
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
	'.cm-live-formula': { cursor: 'pointer' },
	'.cm-live-formula:not(.drawn)': { fontFamily: 'ui-monospace, monospace', fontSize: '0.9em' },
	'.cm-live-embed': { position: 'relative', margin: '6px 0', cursor: 'pointer', borderRadius: '12px' },
	'.cm-live-embed:hover': { boxShadow: '0 0 0 2px color-mix(in srgb, currentColor 22%, transparent)' },
	'.cm-live-embed pre': {
		margin: '0',
		padding: '12px 44px 12px 14px',
		borderRadius: '12px',
		background: 'color-mix(in srgb, currentColor 10%, transparent)',
		overflowX: 'auto',
		fontFamily: "ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace",
		fontSize: '0.75em',
		lineHeight: '1.5',
		whiteSpace: 'pre'
	},
	'.cm-live-copy': {
		position: 'absolute',
		top: '6px',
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
	'.cm-live-table .code': { fontFamily: 'ui-monospace, monospace', fontSize: '0.9em' },
	'.cm-live-table a': { color: 'inherit' }
});

/** Live, with what it asks the page for. */
export function live(handlers: LiveHandlers): Extension {
	return [liveHandlers.of(handlers), focusField, focusTracker, blocksField, drawnField, livePlugin, keepBlocks, dollars, theme];
}
