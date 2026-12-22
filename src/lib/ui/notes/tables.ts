import { invertedEffects, isolateHistory, redo, undo } from '@codemirror/commands';
import { EditorSelection, Facet, StateEffect, type EditorState, type Extension, type TransactionSpec } from '@codemirror/state';
import { EditorView, ViewPlugin, WidgetType, runScopeHandlers, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { tableOf } from '$lib/logic/notes/liveMarkdown';
import { tableRow, type ColumnAlign } from '$lib/logic/notes/markdownBlocks';
import { inlineSegments } from '$lib/logic/notes/markdownInline';
import { hunks, textChanges } from '$lib/logic/notes/mergeText';
import { cellWords, changeTable, lineOfRow, pastedCells, placeAt, placeInLine, placeInTable, withCell, type TableChange, type TablePlace } from '$lib/logic/notes/tableEdit';
import type { ContextMenuState, MenuEntry } from '$lib/ui/components/ContextMenu.svelte';
import { wrapMarks } from '$lib/ui/components/wrapMarks';
import { PHONE_QUERY } from '$lib/ui/phone.svelte';
import { build as buildInline } from './Inline.svelte';

/*
 * A table in Live, written in its cells: a click, the arrows or Tab put the cursor in one, that shows its words as they
 * are written while the others stay drawn, as the note's lines do. Enter goes to the cell under it, a new row after the
 * last; an empty last row is left as an empty item of a list is. Its rows and columns have a handle (a menu, and to be
 * moved) and a "+" at the end of each.
 *
 * The text stays the note's Markdown, and the selection the editor's: a cell is open because the cursor is in its words
 * (settle), so undo, the bar's marks, "@" and a change from another tab work in it as anywhere else. The cell itself is
 * a text field, over a copy of its words that gives it its size and says where each character is.
 */

/** A change made in a table's cells: the table stays drawn, also when it is undone and done again. */
export const inCells = StateEffect.define<null>();

/** What a table asks of Live (live.ts). */
export interface TableHost {
	/** The tables drawn whole. */
	tables(state: EditorState): DecorationSet;
	/** Whether words are being selected, the mouse's button still down. */
	held(state: EditorState): boolean;
	/** The table around [pos] shown as it is written, the cursor there. */
	asText(view: EditorView, pos: number): void;
}
const host = Facet.define<TableHost, TableHost | null>({ combine: (v) => v[0] ?? null });

/** The page's menu, and whether one is open (it has the keyboard then, and gives it back). */
export interface TableMenus {
	show(menu: ContextMenuState): void;
	isOpen(): boolean;
}
export const tableMenus = Facet.define<TableMenus, TableMenus | null>({ combine: (v) => v[0] ?? null });

const writable = (state: EditorState) => !state.readOnly && state.facet(EditorView.editable);

interface Span {
	from: number;
	to: number;
}

/** The table drawn whole that [pos] is in, or at an end of. */
function tableAround(state: EditorState, pos: number): Span | null {
	let found: Span | null = null;
	state.facet(host)?.tables(state).between(pos, pos, (from, to) => {
		found = { from, to };
	});
	return found;
}

interface Here {
	table: Span;
	r: number;
	c: number;
	/** The characters selected of the cell's words. */
	anchor: number;
	head: number;
}

/** The cell the selection is in, all of it, in a table drawn whole. [near]: the cell it is known to be in, if it can be. */
function cellHere(state: EditorState, near: { r: number; c: number } | null = null): Here | null {
	if (state.selection.ranges.length !== 1 || !writable(state)) return null;
	const { anchor, head } = state.selection.main;
	const table = tableAround(state, head);
	if (!table || anchor < table.from || anchor > table.to) return null;
	const source = state.sliceDoc(table.from, table.to);
	const h = placeAt(source, head - table.from);
	if (!h) return null;
	// a cell its row is too short for is at the row's end, as the last one it has
	if (near && anchor === head && h.r === near.r && placeInTable(source, { ...near, at: 0 }) === head - table.from) return { table, ...near, anchor: 0, head: 0 };
	const a = anchor === head ? h : placeAt(source, anchor - table.from);
	return a && a.r === h.r && a.c === h.c ? { table, r: h.r, c: h.c, anchor: a.at, head: h.at } : null;
}

/** Whether the cursor is in the cell of a table drawn whole. */
export const inTable = (state: EditorState) => cellHere(state) != null;

/** The transaction that leaves the cursor after the table it is in, on a line of its own; null out of a table. */
export function underTable(state: EditorState): TransactionSpec | null {
	const here = cellHere(state);
	return here && { changes: { from: here.table.to, insert: '\n\n' }, selection: { anchor: here.table.to + 2 } };
}

/** [words] in cell [c] of the row at [line], and the selection in them, in one transaction. */
function writeCell(state: EditorState, line: { from: number; text: string }, c: number, columns: number, words: string, anchor: number, head: number): TransactionSpec {
	const next = withCell(line.text, c, words, columns);
	// spaces before the words aren't in the text
	const lead = words.length - words.trimStart().length;
	const place = (i: number) => line.from + placeInLine(next, c, Math.max(0, i - lead));
	return {
		changes: textChanges(line.text, next).map((x) => ({ ...x, from: x.from + line.from, to: x.to + line.from })),
		selection: EditorSelection.range(place(anchor), place(head)),
		effects: inCells.of(null)
	};
}

// ---- a table drawn ----

const ALIGN: Record<ColumnAlign, string> = { Start: 'left', Center: 'center', End: 'right' };
const DOTS = '<svg viewBox="0 0 16 16" width="16" height="16" aria-hidden="true"><path fill="currentColor" d="M4 7h1.8v1.8H4zM7.1 7h1.8v1.8H7.1zM10.2 7H12v1.8h-1.8z"/></svg>';
const PLUS = '<svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" d="M8 3.5v9M3.5 8h9"/></svg>';

/** The elements of a table: its cells drawn, and what changes its rows and columns. Lines that stay keep their row. */
class TableBox {
	readonly table = document.createElement('table');
	private readonly wrap = document.createElement('div');
	private lines: string[] = [];
	private aligns: ColumnAlign[] = [];
	private tools: { row: HTMLElement; column: HTMLElement; line: HTMLElement } | null = null;
	/** The cell the handles are for. */
	private aimed: HTMLTableCellElement | null = null;

	constructor(
		readonly view: EditorView,
		readonly box: HTMLElement,
		source: string
	) {
		this.wrap.className = 'cm-live-table-wrap';
		this.wrap.append(this.table);
		box.append(this.wrap);
		this.show(source);
		box.addEventListener('mousedown', this.press);
		box.addEventListener('contextmenu', this.context);
		box.addEventListener('pointerover', (e) => {
			if (e.pointerType === 'touch' || !writable(view.state)) return;
			const cell = this.cellOf(e.target);
			if (cell) this.aim(cell);
		});
		box.addEventListener('pointerleave', () => this.aim(this.cells?.openIn(this) ?? null));
		this.wrap.addEventListener('scroll', () => this.place(), { passive: true });
	}

	private get cells() {
		return this.view.plugin(cells);
	}

	get columns() {
		return this.aligns.length;
	}
	get rows() {
		return this.table.rows.length;
	}
	get last() {
		return { r: this.rows - 1, c: this.columns - 1 };
	}

	/** Where the table is in the text. */
	get span(): Span | null {
		if (!this.box.isConnected) return null;
		return tableAround(this.view.state, this.view.posAtDOM(this.box));
	}

	cell(r: number, c: number): HTMLTableCellElement | null {
		return this.table.rows[r]?.cells[c] ?? null;
	}

	private cellOf(target: EventTarget | null): HTMLTableCellElement | null {
		const cell = (target as Element | null)?.closest?.('td, th');
		return cell && this.table.contains(cell) ? (cell as HTMLTableCellElement) : null;
	}

	/** The table as [source] has it: the rows whose line is the same stay as they are, the cell being written too. */
	show(source: string) {
		const lines = source.split('\n');
		const old = this.lines;
		if (lines[1] !== old[1]) {
			this.aligns = tableOf(source)?.aligns ?? [];
			const head = document.createElement('thead');
			const body = document.createElement('tbody');
			head.append(this.row(lines[0], true));
			body.append(...lines.slice(2).map((l) => this.row(l, false)));
			this.table.replaceChildren(head, body);
		} else {
			if (lines[0] !== old[0]) this.patch(this.table.rows[0], lines[0], old[0]);
			const rows = [...this.table.tBodies[0].rows];
			for (const h of hunks(old.slice(2), lines.slice(2))) {
				const many = h.to - h.from;
				for (let i = 0; i < Math.max(many, h.insert.length); i++) {
					if (i < many && i < h.insert.length) this.patch(rows[h.from + i], h.insert[i], old[h.from + i + 2]);
					else if (i < many) rows[h.from + i].remove();
					else this.table.tBodies[0].insertBefore(this.row(h.insert[i], false), rows[h.to] ?? null);
				}
			}
		}
		this.lines = lines;
		if (this.aimed && !this.aimed.isConnected) this.aim(null);
		else this.place();
	}

	private row(line: string, head: boolean) {
		const row = document.createElement('tr');
		const words = tableRow(line);
		this.aligns.forEach((align, c) => {
			const cell = document.createElement(head ? 'th' : 'td');
			cell.style.textAlign = ALIGN[align];
			if (head) cell.scope = 'col';
			draw(cell, words[c]?.text ?? '');
			row.append(cell);
		});
		return row;
	}

	private patch(row: HTMLTableRowElement, line: string, old: string) {
		const now = tableRow(line);
		const was = tableRow(old);
		for (let c = 0; c < this.columns; c++) {
			const text = now[c]?.text ?? '';
			if (text !== (was[c]?.text ?? '') && !this.cells?.isOpen(row.cells[c])) draw(row.cells[c], text);
		}
	}

	/** What cell [r], [c] says, drawn: it was being written. */
	redraw(cell: HTMLTableCellElement) {
		if (!cell.isConnected) return;
		const r = (cell.parentElement as HTMLTableRowElement).rowIndex;
		draw(cell, tableRow(this.lines[lineOfRow(r)] ?? '')[cell.cellIndex]?.text ?? '');
	}

	// ---- the mouse ----

	private press = (e: MouseEvent) => {
		if (!writable(this.view.state)) return;
		const target = e.target as HTMLElement;
		// in the cell being written the browser knows what to do
		if (target.closest('textarea')) return;
		const cell = this.cellOf(target);
		// a link opens with Ctrl, as in the text; the buttons leave the cursor where it is
		if (cell && target.closest('a') && (e.ctrlKey || e.metaKey)) return;
		e.preventDefault();
		if (e.button === 0 && cell) this.cells?.press(this, cell, e);
	};

	private context = (e: MouseEvent) => {
		if (!writable(this.view.state) || e.shiftKey || (e as PointerEvent).pointerType === 'touch') return;
		const cell = this.cellOf(e.target);
		const area = cell?.querySelector('textarea');
		// words selected: the browser's own, to copy them
		if (!cell || (area && area.selectionStart !== area.selectionEnd)) return;
		e.preventDefault();
		this.menu(cell, 'both', { x: e.clientX, y: e.clientY });
	};

	// ---- the handles ----

	private make() {
		const button = (cls: string, label: string, icon: string) => {
			const b = document.createElement('button');
			b.type = 'button';
			b.tabIndex = -1;
			b.className = `cm-table-tool ${cls}`;
			b.setAttribute('aria-label', label);
			b.title = label;
			b.innerHTML = icon;
			this.box.append(b);
			return b;
		};
		const row = button('cm-table-row', 'Row: click for its menu, drag to move it', DOTS);
		const column = button('cm-table-column', 'Column: click for its menu, drag to move it', DOTS);
		button('cm-table-more-rows', 'Add a row', PLUS).addEventListener('click', () => this.cells?.change(this, { do: 'addRow', at: this.rows }, { r: this.rows, c: 0 }));
		button('cm-table-more-columns', 'Add a column', PLUS).addEventListener('click', () => this.cells?.change(this, { do: 'addColumn', at: this.columns }, { r: 0, c: this.columns }));
		const line = document.createElement('div');
		line.className = 'cm-table-drop';
		line.hidden = true;
		this.box.append(line);
		this.drag(row, 'row', line);
		this.drag(column, 'column', line);
		return { row, column, line };
	}

	/** The handles by [cell]'s row and column; none by null. */
	aim(cell: HTMLTableCellElement | null) {
		if (this.aimed === cell) return;
		this.aimed = cell;
		if (cell) this.tools ??= this.make();
		this.box.classList.toggle('cm-table-aimed', cell != null);
		this.place();
	}

	place() {
		const { tools, aimed } = this;
		if (!tools || !aimed) return;
		const box = this.box.getBoundingClientRect();
		const wrap = this.wrap.getBoundingClientRect();
		const cell = aimed.getBoundingClientRect();
		tools.row.style.top = `${cell.top - box.top + cell.height / 2}px`;
		const middle = cell.left + cell.width / 2;
		tools.column.style.left = `${middle - box.left}px`;
		// the column scrolled away takes its handle with it
		tools.column.classList.toggle('away', middle < wrap.left || middle > wrap.right);
	}

	/** [handle] pressed and let go is its menu; dragged, it moves its row or column where the line is. */
	private drag(handle: HTMLElement, what: 'row' | 'column', line: HTMLElement) {
		let from: { x: number; y: number; at: number; cell: HTMLTableCellElement } | null = null;
		let to: number | null = null;
		const along = (e: PointerEvent) => (what === 'row' ? e.clientY : e.clientX);
		const rects = () => (what === 'row' ? [...this.table.rows] : [...this.table.rows[0].cells]).map((el) => {
			const r = el.getBoundingClientRect();
			return what === 'row' ? { start: r.top, end: r.bottom } : { start: r.left, end: r.right };
		});
		const stop = () => {
			from = null;
			to = null;
			line.hidden = true;
			handle.classList.remove('moving');
			window.removeEventListener('keydown', escape, true);
		};
		const escape = (e: KeyboardEvent) => {
			if (e.key !== 'Escape') return;
			e.preventDefault();
			e.stopPropagation();
			stop();
		};
		handle.addEventListener('pointerdown', (e) => {
			const cell = this.aimed;
			if (e.button !== 0 || !cell) return;
			handle.setPointerCapture(e.pointerId);
			from = { x: e.clientX, y: e.clientY, cell, at: what === 'row' ? (cell.parentElement as HTMLTableRowElement).rowIndex : cell.cellIndex };
			window.addEventListener('keydown', escape, true);
		});
		handle.addEventListener('pointermove', (e) => {
			if (!from || (to == null && Math.hypot(e.clientX - from.x, e.clientY - from.y) < 5)) return;
			handle.classList.add('moving');
			const all = rects();
			// between which two it would go, from 0 to how many they are
			const gap = all.filter((r) => (r.start + r.end) / 2 < along(e)).length;
			to = gap > from.at ? gap - 1 : gap;
			const box = this.box.getBoundingClientRect();
			const wrap = this.wrap.getBoundingClientRect();
			const at = gap === 0 ? all[0].start : all[gap - 1].end;
			line.hidden = to === from.at;
			Object.assign(line.style, what === 'row'
				? { top: `${at - box.top - 1}px`, left: `${wrap.left - box.left}px`, width: `${wrap.width}px`, height: '3px' }
				: { left: `${at - box.left - 1}px`, top: `${wrap.top - box.top}px`, height: `${wrap.height}px`, width: '3px' });
		});
		handle.addEventListener('pointerup', () => {
			if (!from) return;
			const { at, cell } = from;
			const target = to;
			stop();
			const r = (cell.parentElement as HTMLTableRowElement | null)?.rowIndex ?? 0;
			if (target == null) this.menu(cell, what);
			else if (target !== at) {
				if (what === 'row') this.cells?.change(this, { do: 'moveRow', at, to: target }, { r: target, c: cell.cellIndex });
				else this.cells?.change(this, { do: 'moveColumn', at, to: target }, { r, c: target });
			}
		});
		handle.addEventListener('pointercancel', stop);
	}

	/** The menu of [cell]'s row, of its column, or of both: at [at], or by the handle. */
	menu(cell: HTMLTableCellElement, of: 'row' | 'column' | 'both', at?: { x: number; y: number }) {
		const menus = this.view.state.facet(tableMenus);
		if (!menus || !cell.isConnected) return;
		const r = (cell.parentElement as HTMLTableRowElement).rowIndex;
		const c = cell.cellIndex;
		const does = (label: string, icon: string, change: TableChange, r2: number, c2: number, danger = false): MenuEntry => ({
			label, icon, danger, onclick: () => this.cells?.change(this, change, { r: r2, c: c2 })
		});
		const row: MenuEntry[] = [
			does('Insert row above', 'arrowUp', { do: 'addRow', at: r }, r, c),
			does('Insert row below', 'arrowDown', { do: 'addRow', at: r + 1 }, r + 1, c),
			...(r > 0 ? [does('Move row up', 'chevronUp', { do: 'moveRow', at: r, to: r - 1 }, r - 1, c)] : []),
			...(r < this.rows - 1 ? [does('Move row down', 'chevronDown', { do: 'moveRow', at: r, to: r + 1 }, r + 1, c)] : []),
			...(this.rows > 1 ? [does('Delete row', 'trash', { do: 'removeRow', at: r }, Math.min(r, this.rows - 2), c, true)] : [])
		];
		const aligned = (label: string, align: ColumnAlign) => ({
			label, on: this.aligns[c] === align, onclick: () => this.cells?.change(this, { do: 'align', at: c, align }, { r, c })
		});
		const column: MenuEntry[] = [
			{ kind: 'chips', label: 'Align', options: [aligned('Left', 'Start'), aligned('Center', 'Center'), aligned('Right', 'End')] },
			does('Insert column left', 'arrowLeft', { do: 'addColumn', at: c }, r, c),
			does('Insert column right', 'arrowRight', { do: 'addColumn', at: c + 1 }, r, c + 1),
			...(c > 0 ? [does('Move column left', 'chevronLeft', { do: 'moveColumn', at: c, to: c - 1 }, r, c - 1)] : []),
			...(c < this.columns - 1 ? [does('Move column right', 'chevronRight', { do: 'moveColumn', at: c, to: c + 1 }, r, c + 1)] : []),
			...(this.columns > 1 ? [does('Delete column', 'trash', { do: 'removeColumn', at: c }, r, Math.min(c, this.columns - 2), true)] : [])
		];
		const rule: MenuEntry = { kind: 'rule' };
		const handle = (of === 'row' ? this.tools?.row : this.tools?.column)?.getBoundingClientRect() ?? cell.getBoundingClientRect();
		menus.show({
			...(at ?? { x: handle.left, y: handle.bottom + 4 }),
			label: { row: 'Row', column: 'Column', both: 'Table' }[of],
			items: [
				...(of === 'column' ? [] : [...row, rule]),
				...(of === 'row' ? [] : [...column, rule]),
				{ label: 'Write as Markdown', icon: 'code', onclick: () => this.cells?.asText(this, { r, c }) },
				{ label: 'Delete table', icon: 'trash', danger: true, onclick: () => this.cells?.remove(this) }
			]
		});
	}
}

function draw(cell: HTMLElement, words: string) {
	buildInline(cell, inlineSegments(words));
}

const boxes = new WeakMap<HTMLElement, TableBox>();

/** A table drawn whole. Its elements stay as its text changes, or the cell being written would lose the cursor. */
export class TableWidget extends WidgetType {
	constructor(readonly source: string) {
		super();
	}
	eq(o: TableWidget) {
		return o.source === this.source;
	}
	get estimatedHeight() {
		return (this.source.split('\n').length - 1) * 36 + 26;
	}
	toDOM(view: EditorView) {
		const box = document.createElement('div');
		box.className = 'cm-live-embed cm-live-table';
		box.setAttribute('role', 'group');
		box.setAttribute('aria-label', 'Table');
		boxes.set(box, new TableBox(view, box, this.source));
		return box;
	}
	updateDOM(dom: HTMLElement) {
		const box = boxes.get(dom);
		box?.show(this.source);
		return box != null;
	}
	destroy(dom: HTMLElement) {
		const box = boxes.get(dom);
		box?.view.plugin(cells)?.gone(box);
	}
	ignoreEvent() {
		return true;
	}
}

// ---- the cell being written ----

/** The place in [text]'s words nearest to [x], [y] of the window. */
function offsetAt(text: Text, length: number, x: number, y: number): number {
	const range = document.createRange();
	const at = (i: number) => {
		range.setStart(text, i);
		range.collapse(true);
		return range.getBoundingClientRect();
	};
	// the last one before the point, in the order they are read
	let lo = 0;
	let hi = length;
	while (lo < hi) {
		const mid = (lo + hi + 1) >> 1;
		const r = at(mid);
		if (r.bottom <= y || (r.top <= y && r.left <= x)) lo = mid;
		else hi = mid - 1;
	}
	if (lo < length) {
		const a = at(lo);
		const b = at(lo + 1);
		if (a.top === b.top && x - a.left > b.left - x) lo++;
	}
	return lo;
}

/** Which character of what [cell] shows is at [x], [y]; null when the browser doesn't say. */
function shownAt(cell: HTMLElement, x: number, y: number): number | null {
	const doc = document as Document & { caretRangeFromPoint?(x: number, y: number): Range | null };
	const place = doc.caretPositionFromPoint?.(x, y);
	const old = place ? null : doc.caretRangeFromPoint?.(x, y);
	const node = place?.offsetNode ?? old?.startContainer;
	if (!node || !cell.contains(node)) return null;
	const range = document.createRange();
	range.setStart(cell, 0);
	range.setEnd(node, place?.offset ?? old!.startOffset);
	return range.toString().length;
}

/** Where in [words] character [k] of [shown] is, the same without its marks. */
function throughMarks(words: string, shown: string, k: number): number {
	if (words === shown) return k;
	let i = 0;
	for (let j = 0; j < k; j++) {
		const next = words.indexOf(shown[j], i);
		if (next < 0) return words.length;
		i = next + 1;
	}
	return i;
}

/** Where the cursor goes in a cell: a character, the end, all its words, or the nearest to [x] on its first or last line. */
type Where = number | 'end' | 'all' | { x: number; line: 'first' | 'last' };

interface OpenCell {
	box: TableBox;
	cell: HTMLTableCellElement;
	area: HTMLTextAreaElement;
	copy: Text;
	/** Whether the keyboard is in it: what takes it out of the page takes the focus silently. */
	focused: boolean;
}

const mac = typeof navigator !== 'undefined' && /Mac|iP/.test(navigator.platform);

class Cells {
	private open: OpenCell | null = null;
	/** The change underway comes from the text field: it has it already. */
	private mine = false;
	/** The cell the selection being made is for, when its place in the text doesn't say it. */
	private want: { r: number; c: number } | null = null;
	private dragging: (() => void) | null = null;
	private ended = false;
	/** Ctrl A was the last key: it selected the cell's words. */
	private asked = false;

	constructor(readonly view: EditorView) {
		document.addEventListener('selectionchange', this.selected);
	}

	destroy() {
		this.ended = true;
		this.dragging?.();
		document.removeEventListener('selectionchange', this.selected);
		this.open = null;
	}

	isOpen(cell: HTMLTableCellElement) {
		return this.open?.cell === cell;
	}
	openIn(box: TableBox) {
		return this.open?.box === box ? this.open.cell : null;
	}
	get area() {
		return this.open?.area ?? null;
	}

	private placeOf(cell: HTMLTableCellElement) {
		return { r: (cell.parentElement as HTMLTableRowElement).rowIndex, c: cell.cellIndex };
	}

	/** After each change: the cell the cursor is in is open, and no other. */
	after(u: ViewUpdate) {
		if (this.mine) this.open?.box.place();
		else if (u.docChanged || u.selectionSet || u.viewportChanged || u.focusChanged || u.transactions.length > 0) {
			this.settle(u.transactions.some((t) => t.scrollIntoView), false, u.transactions.some((t) => t.selection != null));
		}
	}

	/**
	 * The keyboard goes with the cursor: in the cell it is in, or back in the text. [force]: wherever it is now. [told]:
	 * the editor has just been told where its cursor is; otherwise a text field being written in knows better.
	 */
	settle(scroll = false, force = false, told = true) {
		const { view, open } = this;
		if (this.ended) return;
		const active = (view.root as Document).activeElement;
		const writing = open != null && (active === open.area || (open.focused && !open.area.isConnected));
		const menu = !!view.state.facet(tableMenus)?.isOpen();
		const here = view.state.facet(host)?.held(view.state) ? null : cellHere(view.state, this.want ?? (open?.cell.isConnected ? this.placeOf(open.cell) : null));
		if (here && (writing || view.hasFocus || force || (open && menu))) {
			const box = this.boxAt(here.table);
			const cell = box?.cell(here.r, here.c);
			if (box && cell) return this.show(box, cell, here, scroll, writing || view.hasFocus || force, told);
		}
		if (!open) return;
		this.close();
		if (writing) view.focus();
	}

	private boxAt(table: Span): TableBox | null {
		for (const el of this.view.contentDOM.querySelectorAll<HTMLElement>('.cm-live-table')) {
			const box = boxes.get(el);
			if (box && this.view.posAtDOM(el) === table.from) return box;
		}
		return null;
	}

	private lineOf(r: number, table: Span) {
		const { doc } = this.view.state;
		return doc.line(doc.lineAt(table.from).number + lineOfRow(r));
	}

	private show(box: TableBox, cell: HTMLTableCellElement, here: Here, scroll: boolean, focus: boolean, told: boolean) {
		const words = cellWords(this.lineOf(here.r, here.table).text, here.c);
		const old = this.open;
		if (old?.cell !== cell) {
			this.open = this.make(box, cell, words);
			if (focus) this.open.area.focus({ preventScroll: true });
			if (old) this.shut(old);
		}
		const { area, copy } = this.open!;
		// Spaces before and after the words are in the text field only, and what is selected in it reaches the editor a
		// moment later. An update that comes in between (Firefox has one at every key) takes nothing back from it.
		const written = document.activeElement === area && !told;
		const end = area.value.trimEnd().length;
		let after = false;
		if (area.value.trim() !== words) {
			// changed from elsewhere: the cursor after a space just typed stays after it
			after = written && area.selectionStart === area.value.length && area.selectionStart > end && here.head === words.length;
			area.value = words + (after ? area.value.slice(end) : '');
			copy.data = area.value + '\u200b';
		} else if (written) return this.shown(box, cell, scroll);
		const lead = area.value.length - area.value.trimStart().length;
		const place = (i: number) => (after ? area.value.length : lead + i);
		const [anchor, head] = this.selection(area).map((i) => Math.min(Math.max(0, i - lead), words.length));
		if (after || anchor !== here.anchor || head !== here.head) {
			area.setSelectionRange(place(Math.min(here.anchor, here.head)), place(Math.max(here.anchor, here.head)), here.anchor > here.head ? 'backward' : 'forward');
		}
		if (focus && document.activeElement !== area) area.focus({ preventScroll: true });
		this.shown(box, cell, scroll);
	}

	private shown(box: TableBox, cell: HTMLTableCellElement, scroll: boolean) {
		box.aim(cell);
		box.place();
		if (scroll) this.inSight();
	}

	private make(box: TableBox, cell: HTMLTableCellElement, words: string): OpenCell {
		const holder = document.createElement('div');
		holder.className = 'cm-cell';
		const under = document.createElement('div');
		under.className = 'cm-cell-copy';
		under.setAttribute('aria-hidden', 'true');
		const copy = document.createTextNode(words + '\u200b');
		under.append(copy);
		const area = document.createElement('textarea');
		area.rows = 1;
		area.value = words;
		area.spellcheck = true;
		area.enterKeyHint = 'next';
		const { r, c } = this.placeOf(cell);
		const column = box.cell(0, c)?.textContent;
		area.setAttribute('aria-label', r === 0 ? `Header, column ${c + 1}` : `Row ${r}, ${column || `column ${c + 1}`}`);
		holder.append(under, area);
		const open: OpenCell = { box, cell, area, copy, focused: false };
		area.addEventListener('focus', () => (open.focused = true));
		area.addEventListener('blur', () => queueMicrotask(() => this.left(open)));
		area.addEventListener('beforeinput', this.before);
		wrapMarks(area);
		area.addEventListener('input', (e) => this.typed((e as InputEvent).inputType));
		area.addEventListener('keydown', this.key);
		area.addEventListener('paste', this.paste);
		cell.replaceChildren(holder);
		return open;
	}

	/**
	 * The keyboard went elsewhere: the cell is drawn again, unless a menu of it has it for a moment. Gone with its row, or
	 * the window left for another, it is still the one being written.
	 */
	private left(open: OpenCell) {
		if (!open.area.isConnected || document.activeElement === open.area || !document.hasFocus()) return;
		open.focused = false;
		if (this.open === open && !this.view.state.facet(tableMenus)?.isOpen()) this.close();
	}

	close() {
		const { open } = this;
		this.open = null;
		if (open) this.shut(open);
	}
	private shut(open: OpenCell) {
		open.box.redraw(open.cell);
		if (this.open?.box !== open.box) open.box.aim(null);
	}

	/** [box] is no more in the page (drawn anew): the keyboard goes back to the text, and from there to its cell. */
	gone(box: TableBox) {
		const { open } = this;
		if (open?.box !== box) return;
		this.open = null;
		if (!open.focused) return;
		queueMicrotask(() => {
			const now = document.activeElement;
			if (!this.ended && (!now || now === document.body || now === open.area)) this.view.focus();
		});
	}

	/** The cell being written in sight, clear of the bar under the note. */
	inSight() {
		this.open?.cell.scrollIntoView({ block: 'nearest', inline: 'nearest' });
	}

	// ---- from the text field to the text ----

	private typed(type: string) {
		const { open, view } = this;
		if (!open || !writable(view.state)) return;
		const { area, copy, cell, box } = open;
		if (/[\r\n]/.test(area.value)) {
			// dropped with its lines: a cell has one
			const [from, to] = [area.selectionStart, area.selectionEnd];
			area.value = area.value.replace(/[\r\n]/g, ' ');
			area.setSelectionRange(from, to);
		}
		copy.data = area.value + '\u200b';
		const table = box.span;
		if (!table) return;
		const { r, c } = this.placeOf(cell);
		const line = this.lineOf(r, table);
		const [anchor, head] = this.selection(area);
		const userEvent = type.startsWith('delete') ? 'delete.backward' : type.startsWith('insertFrom') ? 'input.paste' : 'input.type';
		this.own({ ...writeCell(view.state, line, c, box.columns, area.value, anchor, head), userEvent });
	}

	private selection(area: HTMLTextAreaElement): [number, number] {
		const [from, to] = [area.selectionStart, area.selectionEnd];
		return area.selectionDirection === 'backward' ? [to, from] : [from, to];
	}

	private own(spec: TransactionSpec) {
		this.mine = true;
		try {
			this.view.dispatch(spec);
		} finally {
			this.mine = false;
		}
	}

	/** The cursor moved in the text field: the editor's goes with it. */
	private selected = () => {
		const { open, view } = this;
		if (!open || document.activeElement !== open.area) return;
		const table = open.box.span;
		if (!table) return;
		const { r, c } = this.placeOf(open.cell);
		const line = this.lineOf(r, table);
		const { area } = open;
		const lead = area.value.length - area.value.trimStart().length;
		const [anchor, head] = this.selection(area).map((i) => line.from + placeInLine(line.text, c, Math.max(0, i - lead)));
		const now = view.state.selection;
		if (now.ranges.length === 1 && now.main.anchor === anchor && now.main.head === head) return;
		this.own({ selection: { anchor, head }, userEvent: 'select' });
	};

	// ---- going from a cell to another, and out ----

	/** The cursor in cell [r], [c] of [box]. */
	go(box: TableBox, r: number, c: number, where: Where) {
		const table = box.span;
		if (!table) return;
		const source = this.view.state.sliceDoc(table.from, table.to);
		const words = cellWords(this.lineOf(r, table).text, c);
		const place = (at: number) => table.from + placeInTable(source, { r, c, at });
		const head = place(typeof where === 'number' ? where : typeof where === 'string' ? words.length : 0);
		this.select({ selection: { anchor: where === 'all' ? place(0) : head, head }, userEvent: 'select' }, { r, c });
		if (typeof where === 'object' && this.open) {
			const { area, copy } = this.open;
			const box = copy.parentElement!.getBoundingClientRect();
			const i = offsetAt(copy, area.value.length, where.x, where.line === 'first' ? box.top + 2 : box.bottom - 2);
			area.setSelectionRange(i, i);
			this.selected();
		}
		this.inSight();
	}

	/** [spec] done, and the cell its selection is in opened: [want], when its row is too short to say it. */
	private select(spec: TransactionSpec, want: { r: number; c: number } | null) {
		this.want = want;
		try {
			this.view.dispatch(spec);
			this.settle(false, true);
		} finally {
			this.want = null;
		}
	}

	/** Out of the table, over it (-1) or under it (1), at [x]; a line is made where there is none. */
	private leave(box: TableBox, way: -1 | 1, x: number | null, also: { from: number; to: number } | null = null) {
		const { view } = this;
		const table = box.span;
		if (!table) return;
		const { doc } = view.state;
		const edge = way < 0 ? table.from : table.to;
		if (edge === (way < 0 ? 0 : doc.length)) {
			const anchor = way < 0 ? 0 : edge + 1 - (also ? also.to - also.from : 0);
			view.dispatch({ changes: [...(also ? [also] : []), { from: edge, insert: '\n' }], selection: { anchor }, effects: inCells.of(null), userEvent: 'input', annotations: isolateHistory.of('full'), scrollIntoView: true });
			return;
		}
		const line = doc.lineAt(edge + way);
		let anchor = way < 0 ? line.to : line.from;
		if (x != null) {
			const block = view.lineBlockAt(anchor);
			const y = view.documentTop + (way < 0 ? block.bottom - 8 : block.top + 8);
			anchor = Math.min(Math.max(view.posAtCoords({ x, y }, false), line.from), line.to);
		}
		if (also) anchor -= way > 0 ? also.to - also.from : 0;
		view.dispatch({ changes: also ?? [], selection: { anchor }, effects: also ? inCells.of(null) : [], scrollIntoView: true, userEvent: also ? 'delete' : 'select' });
	}

	/** Into the table that starts at [from], on its first row or its last, at [x]. */
	enter(from: number, row: 'first' | 'last', x: number | null): boolean {
		const table = tableAround(this.view.state, from);
		if (!table) return false;
		const box = this.boxAt(table);
		if (!box) {
			this.view.dispatch({ selection: { anchor: row === 'first' ? table.from : table.to }, scrollIntoView: true });
			return true;
		}
		const r = row === 'first' ? 0 : box.last.r;
		const cells = [...box.table.rows[r].cells];
		const c = x == null ? (row === 'first' ? 0 : box.last.c) : Math.max(0, cells.findLastIndex((el) => el.getBoundingClientRect().left <= x));
		this.go(box, r, c, x == null ? (row === 'first' ? 0 : 'end') : { x, line: row });
		return true;
	}

	/** The table of [box] changed, in one step, and the cursor in the cell [to] of it. */
	change(box: TableBox, change: TableChange, to: { r: number; c: number }, at: number | 'end' = 'end') {
		const table = box.span;
		if (!table || !writable(this.view.state)) return;
		const source = this.view.state.sliceDoc(table.from, table.to);
		const next = changeTable(source, change);
		const lines = next.split('\n');
		const words = cellWords(lines[lineOfRow(to.r)] ?? '', to.c);
		this.select({
			changes: textChanges(source, next).map((x) => ({ ...x, from: x.from + table.from, to: x.to + table.from })),
			selection: { anchor: table.from + placeInTable(next, { ...to, at: at === 'end' ? words.length : at }) },
			effects: inCells.of(null),
			userEvent: 'input',
			annotations: isolateHistory.of('full')
		}, to);
		this.inSight();
	}

	/** The table goes, the cursor where it was. */
	remove(box: TableBox) {
		const table = box.span;
		if (!table || !writable(this.view.state)) return;
		this.close();
		this.view.focus();
		this.view.dispatch({ changes: table, selection: { anchor: table.from }, effects: inCells.of(null), userEvent: 'delete', annotations: isolateHistory.of('full'), scrollIntoView: true });
	}

	asText(box: TableBox, { r, c }: { r: number; c: number }) {
		const { view } = this;
		const table = box.span;
		if (!table) return;
		const pos = table.from + placeInTable(view.state.sliceDoc(table.from, table.to), { r, c, at: 0 });
		this.close();
		view.state.facet(host)?.asText(view, pos);
	}

	// ---- the mouse ----

	/** A cell pressed: the cursor where it is, and what is dragged from there selected. */
	press(box: TableBox, cell: HTMLTableCellElement, e: MouseEvent) {
		const drawn = cell.querySelector('.katex') == null;
		const k = drawn ? shownAt(cell, e.clientX, e.clientY) : null;
		const shown = cell.textContent ?? '';
		const { r, c } = this.placeOf(cell);
		const table = box.span;
		if (!table) return;
		const words = cellWords(this.lineOf(r, table).text, c);
		this.go(box, r, c, k == null ? 'end' : throughMarks(words, shown, k));
		const { open } = this;
		if (!open || open.cell !== cell) return;
		const { area, copy } = open;
		const at = (m: MouseEvent) => {
			const over = copy.parentElement!.getBoundingClientRect();
			return offsetAt(copy, area.value.length, m.clientX, Math.min(Math.max(m.clientY, over.top + 1), over.bottom - 1));
		};
		if (!drawn || k == null) {
			const i = at(e);
			area.setSelectionRange(i, i);
		}
		const start = area.selectionStart;
		this.dragging?.();
		const move = (m: MouseEvent) => {
			if (!(m.buttons & 1) || this.open !== open) return this.dragging?.();
			if (Math.hypot(m.clientX - e.clientX, m.clientY - e.clientY) < 3) return;
			const i = at(m);
			area.setSelectionRange(Math.min(start, i), Math.max(start, i), i < start ? 'backward' : 'forward');
		};
		const stop = () => {
			window.removeEventListener('mousemove', move, true);
			window.removeEventListener('mouseup', stop, true);
			this.dragging = null;
		};
		this.dragging = stop;
		window.addEventListener('mousemove', move, true);
		window.addEventListener('mouseup', stop, true);
	}

	// ---- the keyboard ----

	/** Whether the cursor is on the first line of the cell's words, or on the last: a long cell goes on more than one. */
	private onEdge(edge: 'first' | 'last'): { x: number } | null {
		const { area, copy } = this.open!;
		const range = document.createRange();
		const at = (i: number) => {
			range.setStart(copy, i);
			range.collapse(true);
			return range.getBoundingClientRect();
		};
		const here = at(area.selectionStart);
		const end = at(edge === 'first' ? 0 : area.value.length);
		return edge === 'first' ? (here.top < end.bottom ? { x: here.left } : null) : here.bottom > end.top ? { x: here.left } : null;
	}

	private enterKey() {
		const { box, cell } = this.open!;
		const { r, c } = this.placeOf(cell);
		if (r < box.last.r) return this.go(box, r + 1, c, 'end');
		const table = box.span;
		if (!table) return;
		const line = this.lineOf(r, table);
		// an empty row at the end is left, as an empty item ends its list
		if (r > 0 && tableRow(line.text).every((x) => x.text === '')) return this.leave(box, 1, null, { from: line.from - 1, to: line.to });
		this.change(box, { do: 'addRow', at: r + 1 }, { r: r + 1, c });
	}

	/** Backspace with nothing before it: an empty row goes, and the whole table once nothing is in it. */
	private backspace(): boolean {
		const { box, cell } = this.open!;
		const { r, c } = this.placeOf(cell);
		const table = box.span;
		if (!table || c > 0) return false;
		const empty = (n: number) => tableRow(this.lineOf(n, table).text).every((x) => x.text === '');
		if (r === 0 && Array.from({ length: box.rows }, (_, i) => i).every(empty)) this.remove(box);
		else if (r > 0 && empty(r)) this.change(box, { do: 'removeRow', at: r }, { r: r - 1, c: box.last.c });
		else return false;
		return true;
	}

	private key = (e: KeyboardEvent) => {
		const { open, view } = this;
		if (!open || e.isComposing || e.keyCode === 229) return;
		const done = () => {
			e.preventDefault();
			e.stopPropagation();
		};
		const { area, box, cell } = open;
		const { r, c } = this.placeOf(cell);
		const mod = mac ? e.metaKey : e.ctrlKey;
		if (e.key === 'Control' || e.key === 'Meta' || e.key === 'Shift') return;
		// "selectionchange" comes a moment later: a quick key would act on the selection of before
		this.selected();
		const again = this.asked;
		this.asked = false;
		if (mod && !e.altKey) {
			const key = e.key.toLowerCase();
			if (key === 'z' || (key === 'y' && !mac)) {
				done();
				(key === 'y' || e.shiftKey ? redo : undo)(view);
			} else if (key === 'a') {
				// the cell's words first; the whole note when it is asked again
				done();
				this.asked = !again || area.selectionStart > 0 || area.selectionEnd < area.value.length;
				if (this.asked) area.select();
				else view.dispatch({ selection: { anchor: 0, head: view.state.doc.length }, userEvent: 'select' });
			} else if (/^[biufg]$/.test(key) || (mac ? /^arrow(up|down)$/ : /^(home|end)$/).test(key)) {
				if (runScopeHandlers(view, e, 'editor')) done();
			}
			return;
		}
		if (e.key === 'ContextMenu' || (e.shiftKey && e.key === 'F10')) {
			done();
			const at = cell.getBoundingClientRect();
			return box.menu(cell, 'both', { x: at.left + 8, y: at.bottom });
		}
		if (e.altKey || e.metaKey || e.ctrlKey) return;
		const { last } = box;
		if (e.key === 'Tab') {
			done();
			const n = r * box.columns + c + (e.shiftKey ? -1 : 1);
			if (n < 0) return;
			if (n > last.r * box.columns + last.c) return this.change(box, { do: 'addRow', at: r + 1 }, { r: r + 1, c: 0 });
			// its words selected, as Tab does from a field to another
			return this.go(box, Math.floor(n / box.columns), n % box.columns, 'all');
		}
		if (e.key === 'Enter') {
			done();
			return this.enterKey();
		}
		const empty = area.selectionStart === area.selectionEnd;
		if (e.shiftKey || !empty) return;
		if (e.key === 'Backspace') {
			if (area.selectionStart === 0 && this.backspace()) done();
		} else if (e.key === 'ArrowLeft') {
			if (area.selectionStart > 0) return;
			done();
			if (c > 0) this.go(box, r, c - 1, 'end');
			else if (r > 0) this.go(box, r - 1, last.c, 'end');
			else if (box.span!.from > 0) this.leave(box, -1, null);
		} else if (e.key === 'ArrowRight') {
			if (area.selectionEnd < area.value.length) return;
			done();
			if (c < last.c) this.go(box, r, c + 1, 0);
			else if (r < last.r) this.go(box, r + 1, 0, 0);
			else if (box.span!.to < view.state.doc.length) this.leave(box, 1, null);
		} else if (e.key === 'ArrowUp') {
			const at = this.onEdge('first');
			if (!at) return;
			done();
			if (r > 0) this.go(box, r - 1, c, { x: at.x, line: 'last' });
			else this.leave(box, -1, at.x);
		} else if (e.key === 'ArrowDown') {
			const at = this.onEdge('last');
			if (!at) return;
			done();
			if (r < last.r) this.go(box, r + 1, c, { x: at.x, line: 'first' });
			else this.leave(box, 1, at.x);
		}
	};

	/** What a phone's keyboard asks without a key, and the browser's own menu: Enter, undo. */
	private before = (event: Event) => {
		const e = event as InputEvent;
		if (e.inputType === 'insertLineBreak' || e.inputType === 'insertParagraph') {
			e.preventDefault();
			if (this.open) this.enterKey();
		} else if (e.inputType === 'historyUndo' || e.inputType === 'historyRedo') {
			e.preventDefault();
			(e.inputType === 'historyUndo' ? undo : redo)(this.view);
		}
	};

	private paste = (e: ClipboardEvent) => {
		const text = e.clipboardData?.getData('text/plain');
		const { open } = this;
		if (!open || !text) return;
		e.preventDefault();
		e.stopPropagation();
		const cells = pastedCells(text);
		if (cells) {
			const { r, c } = this.placeOf(open.cell);
			this.change(open.box, { do: 'fill', at: r, column: c, cells }, { r: r + cells.length - 1, c: c + cells[cells.length - 1].length - 1 });
			return;
		}
		const { area } = open;
		area.setRangeText(text.trim().replace(/\s*[\r\n]+\s*/g, ' '), area.selectionStart, area.selectionEnd, 'end');
		this.typed('insertFromPaste');
	};
}

const cells = ViewPlugin.fromClass(Cells, {
	eventHandlers: {
		focus() {
			// a click that gave it the focus puts the cursor where it is, first
			queueMicrotask(() => this.settle());
		},
		mousedown(e, view) {
			return e.button === 0 && underLast(view, e.clientY) && (e.preventDefault(), true);
		}
	}
});

/** A click in the room under a note that ends with a table: a line under it, to write on. */
export function underLast(view: EditorView, y: number): boolean {
	const { state } = view;
	const end = state.doc.length;
	const table = writable(state) ? tableAround(state, end) : null;
	if (!table || table.to !== end || y < view.documentTop + view.lineBlockAt(table.from).bottom) return false;
	view.dispatch({ changes: { from: end, insert: '\n' }, selection: { anchor: end + 1 }, effects: inCells.of(null), userEvent: 'input', annotations: isolateHistory.of('full'), scrollIntoView: true });
	view.focus();
	return true;
}

/** The cell being written in sight again: the keyboard of a phone came up over it. */
export const cellInSight = (view: EditorView) => view.plugin(cells)?.area && view.plugin(cells)!.inSight();

/** The cursor in the table that starts at [from]. */
export const enterTable = (view: EditorView, from: number, row: 'first' | 'last', x: number | null = null) => view.plugin(cells)?.enter(from, row, x) ?? false;

/** [text] in the cell the cursor is in, in place of what is selected; false out of a table. */
export function writeInCell(view: EditorView, text: string, userEvent = 'input'): boolean {
	const { state } = view;
	const here = cellHere(state);
	if (!here) return false;
	const { doc } = state;
	const line = doc.line(doc.lineAt(here.table.from).number + lineOfRow(here.r));
	const words = cellWords(line.text, here.c);
	const put = text.replace(/\s*[\r\n]+\s*/g, ' ');
	const [from, to] = [Math.min(here.anchor, here.head), Math.max(here.anchor, here.head)];
	const columns = tableRow(doc.line(doc.lineAt(here.table.from).number + 1).text).length;
	const at = from + put.length;
	view.dispatch({ ...writeCell(state, line, here.c, columns, words.slice(0, from) + put + words.slice(to), at, at), userEvent, scrollIntoView: true });
	return true;
}

const theme = EditorView.theme({
	'.cm-live-embed.cm-live-table': { padding: '10px 0 18px', cursor: 'default' },
	'.cm-live-table-wrap': { overflowX: 'auto' },
	// a column is as wide as its longest word (what doesn't fit scrolls), but for an address that would fill the page
	'.cm-live-table table': { borderCollapse: 'collapse', fontSize: '0.85em', minWidth: '100%', wordBreak: 'normal' },
	'.cm-live-table th': { background: 'color-mix(in srgb, currentColor 12%, transparent)', fontWeight: '700' },
	'.cm-live-table th, .cm-live-table td': {
		padding: '6px 12px', height: 'calc(1.55em + 12px)', boxSizing: 'border-box', minWidth: '56px', maxWidth: 'min(26em, 62vw)', overflowWrap: 'break-word',
		borderBottom: '1px solid color-mix(in srgb, currentColor 22%, transparent)'
	},
	'.cm-content[contenteditable=true] .cm-live-table :is(th, td)': { cursor: 'text' },
	'.cm-live-table .hl': { background: 'var(--highlight, #ffe07a)', color: '#1b1b21' },
	'.cm-live-table .b': { fontWeight: '700' },
	'.cm-live-table .i': { fontStyle: 'italic' },
	'.cm-live-table .code': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '0.9em' },
	'.cm-live-table a': { color: 'inherit' },
	// the cell being written: its words, over a copy of them that has their size
	'.cm-live-table :is(th, td):has(> .cm-cell)': {
		boxShadow: 'inset 0 0 0 2px var(--main, #4d92f2)', borderRadius: '3px',
		// clear of the bar that floats over the note's foot
		scrollMargin: '48px 24px 110px'
	},
	'.cm-cell': { display: 'grid', whiteSpace: 'pre-wrap', overflowWrap: 'break-word' },
	'.cm-cell > *': { gridArea: '1 / 1', minWidth: '0' },
	'.cm-cell-copy': { visibility: 'hidden' },
	'.cm-cell textarea': {
		display: 'block', width: '100%', height: '100%', margin: '0', padding: '0', border: '0', outline: '0', resize: 'none', overflow: 'hidden',
		background: 'none', color: 'inherit', font: 'inherit', letterSpacing: 'inherit', textAlign: 'inherit', whiteSpace: 'inherit', overflowWrap: 'inherit',
		caretColor: 'currentColor', borderRadius: '0', boxShadow: 'none'
	},
	// as large as the field is there (app.css)
	'@supports (-webkit-touch-callout: none)': { '.cm-cell': { fontSize: '16px' } },
	'.cm-table-tool': {
		position: 'absolute', display: 'grid', placeItems: 'center', padding: '0', border: '0', borderRadius: '6px', zIndex: '3',
		background: 'color-mix(in srgb, currentColor 14%, var(--ground, Canvas))', color: 'inherit', cursor: 'pointer', touchAction: 'none', userSelect: 'none',
		opacity: '0', pointerEvents: 'none', transition: 'opacity 0.12s'
	},
	'.cm-table-aimed .cm-table-tool': { opacity: '0.75', pointerEvents: 'auto' },
	'.cm-table-aimed .cm-table-tool:hover, .cm-table-tool.moving': { opacity: '1', background: 'color-mix(in srgb, currentColor 24%, var(--ground, Canvas))' },
	'.cm-table-tool.away': { visibility: 'hidden' },
	'.cm-table-row': { left: '-5px', width: '12px', height: '22px', transform: 'translateY(-50%)' },
	'.cm-table-row svg': { transform: 'rotate(90deg)' },
	'.cm-table-column': { top: '3px', width: '26px', height: '12px', transform: 'translateX(-50%)' },
	'.cm-table-tool.moving': { cursor: 'grabbing' },
	'.cm-table-more-rows': { left: '0', right: '0', bottom: '1px', height: '15px' },
	'.cm-table-more-columns': { top: '10px', bottom: '18px', right: '-19px', width: '15px' },
	'.cm-table-drop': { position: 'absolute', zIndex: '4', borderRadius: '2px', background: 'var(--main, #4d92f2)', pointerEvents: 'none' },
	// no room beside the text of a phone: a column comes from the menu of the one before it
	['@media ' + PHONE_QUERY]: { '.cm-table-more-columns': { display: 'none' }, '.cm-table-row': { width: '16px', height: '28px' }, '.cm-table-column': { width: '34px', height: '16px', top: '0' } }
});

/** The tables of Live written in their cells. */
export function tables(asks: TableHost): Extension {
	return [
		host.of(asks),
		cells,
		EditorView.updateListener.of((u) => u.view.plugin(cells)?.after(u)),
		// a space at a cell's end changes no text: with its effect alone it would be a step of Ctrl Z that does nothing
		invertedEffects.of((tr) => (tr.docChanged ? tr.effects.filter((e) => e.is(inCells)) : [])),
		// a key that came before the cell had the keyboard
		EditorView.inputHandler.of((view, _from, _to, text) => writeInCell(view, text, 'input.type')),
		theme
	];
}
