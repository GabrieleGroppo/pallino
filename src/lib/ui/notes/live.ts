import { EditorState, Facet, Prec, StateEffect, StateField, Transaction, type Extension, type Line, type Range, type Text } from '@codemirror/state';
import { isolateHistory } from '@codemirror/commands';
import { Decoration, EditorView, ViewPlugin, WidgetType, keymap, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { keepsBlocks, liveBlocks, liveLine, type LiveBlock, type LiveLine } from '$lib/logic/notes/liveMarkdown';
import { bulletLineRe, headingLineRe, noteReferences, numberedLineRe } from '$lib/logic/notes/markdownBlocks';
import { captionPicture, imageLineRe, pictureWidth, resizePicture, unescapeCaption } from '$lib/logic/notes/noteImages';
import { indentWidth, itemsOver, nextItem, pictureLevel, pictureStep } from '$lib/logic/notes/pictureIndent';
import { hasListTools, isDoneLast, isDoneLastLine, isItemLine, noteLists, tickedTodo, type NoteList } from '$lib/logic/notes/noteLists';
import { TASK_REF_OPEN, caretOffTaskLines, refsAsTodosIn, taskRefs } from '$lib/logic/notes/noteTaskRefs';
import type { TaskId } from '$lib/data/ids';
import { mount, unmount } from 'svelte';
import NoteTaskBlock from './NoteTaskBlock.svelte';
import NotePicture from './NotePicture.svelte';
import { picturesContext, type NotePictures } from './pictures';
import type { NoteTaskActions } from './noteTasks';
import { inlinePlainText, NO_REFERENCES, type References } from '$lib/logic/notes/markdownInline';
import { pickedBlock } from './blockPick';
import { remeasure } from './steady';
import { textOf } from './docText';

/*
 * Live (ui/notes/LiveMarkdownLook.kt, LiveEmbeds.kt): the note drawn as it is written, in CodeMirror's decorations.
 * The text stays the one written; what LiveMarkdown says a line holds is drawn over it: its marks out of sight (faint
 * on the lines with the cursor, while the editor has the focus), a bullet's "•", a to-do's box to tick, a quote's bar,
 * a rule's line. Code blocks keep their editor lines and typography even while locked.
 *
 * Locked (EditorView.editable false) it is the note's only view to read: no line shows its marks, whatever the
 * selection; a click opens a link, ticks a to-do, and changes nothing else.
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

/** Whether [tr] can have changed the blocks, or the links the note defines. */
function structural(tr: Transaction): boolean {
	const lines = lineChanges(tr);
	return !lines || lines.some(({ before, after }) => !keepsBlocks(before, after));
}

const blocksField = StateField.define<Blocks>({
	create: readBlocks,
	update: (v, tr) => (tr.docChanged && structural(tr) ? readBlocks(tr.state) : v)
});

/** What is drawn by itself drawn again: its look changed. */
const redraw = StateEffect.define<null>();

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

/** The task lines of the text, out of code: drawn whole, whatever the cursor does (it never stops on one). */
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
			const block = state.field(blocksField).blocks.find((b) => b.from === line.number - 1);
			if (!block?.closed) return;
			void copyFrom(button, block.to > block.from + 1 ? state.sliceDoc(line.to + 1, state.doc.line(block.to).to) : '');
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

/** How far in a quote's words are, from its line (3px) or from the words of the quote it is in. */
const QUOTE = 18;
/** Where the ">" being written starts, just past the line. */
const QUOTE_EDGE = 4;
const quoteLines = new Map<string, Decoration>();
/** A line of [depth] quotes: all its rows start [hang] px before its words but the ones it wraps on. */
function quoteLine(depth: number, hang: number): Decoration {
	const key = `${depth} ${hang}`;
	let d = quoteLines.get(key);
	if (!d) quoteLines.set(key, (d = Decoration.line({ class: 'cm-live-quoted', attributes: { style: `--quote-room: ${depth * QUOTE}px; text-indent: ${-hang}px` } })));
	return d;
}
const quoteMarksShown = new Map<string, Decoration>();
/** A ">" being written, with its space, [width] px wide whatever the font: its [chars] in the typewriter one. */
function quoteMark(width: number, chars: number): Decoration {
	const key = `${width} ${chars}`;
	let d = quoteMarksShown.get(key);
	if (!d) quoteMarksShown.set(key, (d = Decoration.mark({ class: 'cm-live-mark cm-live-quote-mark', attributes: { style: `letter-spacing: calc(${width / chars}px - 1ch)` } })));
	return d;
}

/**
 * The quotes line [text] at [at] is in, by their ">" ([marks]): one line down all its rows, and its words, wrapped ones
 * too, beside it. The ">" are out of sight, or between the line and the words when [open]; nothing moves as they come.
 */
function decorateQuote(out: Range<Decoration>[], text: string, at: number, marks: number[], open: boolean) {
	if (marks.length === 0) return;
	out.push(quoteLine(marks.length, open ? marks.length * QUOTE - QUOTE_EDGE : 0).range(at));
	const last = marks.length - 1;
	const end = marks[last] + (text[marks[last] + 1] === ' ' ? 2 : 1);
	if (!open) {
		out.push(hidden.range(at, at + end));
		return;
	}
	if (marks[0] > 0) out.push(hidden.range(at, at + marks[0]));
	marks.forEach((m, i) => {
		const next = i === last ? end : marks[i + 1];
		out.push(quoteMark(QUOTE - (i === last ? QUOTE_EDGE : 0), next - m).range(at + m, at + next));
	});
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
const itemLine = (level: number): Decoration =>
	(itemLines[level] ??= Decoration.line({
		class: 'cm-live-li',
		attributes: { style: `padding-left: ${level * LIST_STEP + LIST_MARK}em; text-indent: -${LIST_MARK}em` }
	}));

/** What a line is among the others, for how it is drawn: its list level, if it is an item; a heading's room above. */
interface LineContext {
	level: number;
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
		const num = numberedLineRe.exec(text);
		if (num) out.push(markOf('cm-live-num').range(at + indent, at + text.length - num[3].length));
	}
	decorateQuote(out, text, at, l.quotes, open);
}

const isListText = (t: string) => bulletLineRe.test(t) || numberedLineRe.test(t);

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
		const w = indentWidth(t);
		if (!isListText(t)) {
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
				const above = doc.line(start).text;
				if (above.trim() !== '' && !isListText(above) && !(indentWidth(above) > 0 && imageLineRe.test(above))) break;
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
		if (u.docChanged || u.viewportChanged || (u.selectionSet && drawnAlone(u.view).length > 0) || u.transactions.some((t) => revealChanged(t) || t.effects.some((e) => e.is(focusEffect) || e.is(redraw)))) {
			this.decorations = this.build(u.view);
		}
	}

	build(view: EditorView): DecorationSet {
		const { state } = view;
		const doc = state.doc;
		const { blocks, refs } = state.field(blocksField);
		const open = state.field(reveal).line;
		const out: Range<Decoration>[] = [];
		const levels = listLevels(doc);
		let k = 0;
		/** A line of code block [b]. */
		const codeLine = (line: Line, b: LiveBlock) => {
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
			if (line.length > 0) out.push((fence ? markOf(quiet ? 'cm-live-code-fence-hidden' : 'cm-live-mark') : codeWords).range(line.from, line.to));
			if (first && b.closed) out.push(codeCopy.range(line.from));
		};
		for (const { from, to } of [...view.visibleRanges, ...drawnAlone(view)].sort((a, b) => a.from - b.from)) {
			let pos = from;
			while (pos <= to) {
				const line = doc.lineAt(pos);
				const n = line.number - 1;
				pos = line.to + 1;
				while (k < blocks.length && blocks[k].to < n) k++;
				const b = k < blocks.length && blocks[k].from <= n ? blocks[k] : null;
				if (b) {
					codeLine(line, b);
					continue;
				}
				const here = n === open;
				if (line.length === 0 || (line.length < 200 && line.text.trim() === '')) {
					out.push(lineOf('cm-live-blank').range(line.from));
					continue;
				}
				if (line.length > 4000) {
					// only that it is a quote
					decorateQuote(out, line.text, line.from, liveLine(line.text.slice(0, 200)).quotes, here);
					continue;
				}
				const l = liveLine(line.text, refs);
				const heading = l.look === 'h1' || l.look === 'h2' || l.look === 'h3' || l.look === 'h4' ? headingRoom(doc, n) : null;
				decorate(out, l, line.text, line.from, here, { level: levels(n, line.text), heading });
			}
		}
		return Decoration.set(out, true);
	}
}

const livePlugin = ViewPlugin.fromClass(LiveLines, { decorations: (v) => v.decorations });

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
	if (!doc.sliceString(doc.line(first).from, doc.line(last).to).split('\n').some(isItemLine)) return [];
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
	'.cm-live-link': { textDecoration: 'underline', textUnderlineOffset: '2px' },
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
	'.cm-line.cm-live-rule': {
		backgroundImage: 'linear-gradient(color-mix(in srgb, currentColor 28%, transparent), color-mix(in srgb, currentColor 28%, transparent))',
		backgroundSize: '100% 1.5px',
		backgroundPosition: '0 50%',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-bullet': { display: 'inline-block', width: '0.9em' },
	// one line for each quote, down every row, those of one line of text and those of the next
	'.cm-line.cm-live-quoted': {
		paddingLeft: 'var(--quote-room)',
		backgroundImage: 'repeating-linear-gradient(to right, color-mix(in srgb, currentColor 45%, transparent) 0 3px, transparent 3px 18px)',
		backgroundSize: 'var(--quote-room) 100%',
		backgroundRepeat: 'no-repeat'
	},
	'.cm-live-quote-mark': { fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', lineHeight: '1' },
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
	'.cm-live-box.done': { background: 'currentColor' },
	// the tick is the page's colour, whatever the theme: on a dark page the box is light
	'.cm-live-box.done::after': {
		content: '""',
		display: 'block',
		height: '100%',
		background: 'var(--surface)',
		mask:
			"url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath d='M6 12.5l4 4 8-9' fill='none' stroke='white' stroke-width='3.2' stroke-linecap='round' stroke-linejoin='round'/%3E%3C/svg%3E\") center / 100% no-repeat"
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
		hiddenField,
		...(handlers.tasks ? [taskField, caretOffTasks, Prec.high(taskKeys), copyTasksAsTodos] : []),
		picturesField,
		selectPicture,
		EditorView.editorAttributes.compute([picturesField, 'selection'], (state) => ({
			class: isPictureSelection(state) ? 'cm-picture-selected' : ''
		})),
		Prec.high(pictureKeys),
		openLinks,
		livePlugin,
		...(handlers.list ? [listPlugin] : []),
		theme
	];
}
