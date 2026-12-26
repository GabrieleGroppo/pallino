import { isolateHistory } from '@codemirror/commands';
import { EditorView, ViewPlugin, type ViewUpdate } from '@codemirror/view';
import { moveParts, noteParts, type NotePart } from '$lib/logic/notes/noteParts';
import { PHONE_QUERY } from '$lib/ui/phone.svelte';
import { blockMenu, blockPick, pickBlock } from './blockPick';

interface Range {
	first: number;
	last: number;
}

/** How far the pointer goes, in pixels, before a press on the handle is a drag. */
const DRAG = 4;

/**
 * One floating handle outside contentDOM, that never changes line widths or the clipboard. Dragged it moves its block; a
 * click selects it, with its menu (blockPick.ts).
 */
class MoveHandle {
	private readonly phone = matchMedia(PHONE_QUERY);
	private readonly scroller: HTMLElement;
	private readonly handle = document.createElement('button');
	private readonly shade = document.createElement('div');
	private readonly line = document.createElement('div');
	private readonly preview = document.createElement('div');
	private parts: NotePart[] | null = null;
	private source: Range | null = null;
	private pointer: number | null = null;
	private target = -1;
	private frame = 0;
	private x = 0;
	private y = 0;

	constructor(private readonly view: EditorView) {
		this.scroller = view.dom.closest<HTMLElement>('[data-scroller]') ?? view.scrollDOM;
		this.handle.className = 'cm-moveHandle';
		this.handle.type = 'button';
		this.handle.tabIndex = -1;
		this.handle.title = 'Drag to move, click to select';
		this.handle.setAttribute('aria-label', 'Move text');
		this.shade.className = 'cm-moveSource';
		this.line.className = 'cm-moveLine';
		this.preview.className = 'cm-movePreview';
		this.preview.setAttribute('aria-hidden', 'true');
		this.handle.onpointerdown = this.start;
		this.handle.onpointerup = this.drop;
		this.handle.onlostpointercapture = this.cancel;
		this.phone.addEventListener('change', this.configure);
		this.configure();
	}

	private configure = () => {
		this.cancel();
		if (this.phone.matches) {
			this.detach();
			return;
		}
		this.view.scrollDOM.append(this.handle, this.shade, this.line, this.preview);
		this.scroller.addEventListener('pointermove', this.move);
		this.scroller.addEventListener('pointerleave', this.hide);
		this.scroller.addEventListener('scroll', this.hide);
	};

	private detach() {
		this.scroller.removeEventListener('pointermove', this.move);
		this.scroller.removeEventListener('pointerleave', this.hide);
		this.scroller.removeEventListener('scroll', this.hide);
		for (const el of [this.handle, this.shade, this.line, this.preview]) el.remove();
	}

	update(update: ViewUpdate) {
		if (update.docChanged) this.parts = null;
		if (update.docChanged || update.state.readOnly || update.transactions.some((t) => t.reconfigured)) {
			if (this.pointer != null) this.cancel();
			else this.hide();
		} else if (update.selectionSet) this.hide();
		// what is over it can become taller or shorter (a picture, a font): it stays by its block, under the pointer
		else if (update.geometryChanged && this.pointer == null && this.source) this.place();
	}

	destroy() {
		this.cancel();
		this.detach();
		this.phone.removeEventListener('change', this.configure);
	}

	private hide = () => {
		if (this.pointer != null || !this.source) return;
		this.source = null;
		this.handle.hidden = true;
	};

	private move = (e: PointerEvent) => {
		if (this.pointer != null) {
			if (e.pointerId === this.pointer) {
				if (this.target < 0 && Math.hypot(e.clientX - this.x, e.clientY - this.y) < DRAG) return;
				this.x = e.clientX;
				this.y = e.clientY;
				this.aim();
			}
			return;
		}
		if (e.buttons || e.pointerType === 'touch' || this.view.composing) return this.hide();
		if (e.target === this.handle) return;
		const bounds = this.view.contentDOM.getBoundingClientRect();
		const height = e.clientY - this.view.documentTop;
		if (e.clientX < bounds.left - 38 || e.clientX > bounds.right || height < 0) return this.hide();
		const block = this.view.lineBlockAtHeight(height);
		if (height > block.bottom) return this.hide();

		// Lazy, once per document version. Typing alone never scans the note.
		const parts = this.parts ??= noteParts(this.view.state.doc.toString());
		const index = parts.findIndex((part) => part.to >= block.from);
		if (index < 0 || parts[index].from > block.to) return this.hide();
		const selection = this.view.state.selection.main;
		let first = index, last = index;
		if (!selection.empty && selection.from <= parts[index].to && selection.to > parts[index].from) {
			while (first > 0 && selection.from <= parts[first - 1].to) first--;
			while (last + 1 < parts.length && selection.to > parts[last + 1].from) last++;
		}
		if (this.source?.first === first && this.source.last === last) return;
		this.source = { first, last };
		this.place();
		this.handle.hidden = false;
	};

	/** The handle by the first line of its block. */
	private place() {
		const head = this.view.lineBlockAt(this.parts![this.source!.first].from);
		this.handle.style.top = head.top + Math.min(12, Math.max(0, (head.height - 26) / 2)) + 'px';
	}

	private start = (e: PointerEvent) => {
		if (e.button !== 0 || this.pointer != null || !this.parts || !this.source) return;
		e.preventDefault();
		const { first, last } = this.source;
		const from = this.parts[first].from, to = this.parts[last].to;
		const top = this.view.lineBlockAt(from).top;
		this.shade.style.top = top + 'px';
		this.shade.style.height = this.view.lineBlockAt(to).bottom - top + 'px';
		this.shade.hidden = false;
		this.preview.textContent = this.view.state.doc.sliceString(from, Math.min(from + 100, to));
		this.pointer = e.pointerId;
		this.x = e.clientX;
		this.y = e.clientY;
		this.handle.setPointerCapture(e.pointerId);
		this.handle.classList.add('moving');
		window.addEventListener('keydown', this.escape, true);
		window.addEventListener('blur', this.cancel);
	};

	private aim() {
		const parts = this.parts!, source = this.source!;
		const height = this.y - this.view.documentTop;
		const block = this.view.lineBlockAtHeight(height);
		let at = parts.findIndex((part) => part.to >= block.from);
		if (at < 0) at = parts.length;
		else {
			const top = this.view.lineBlockAt(parts[at].from).top;
			const bottom = this.view.lineBlockAt(parts[at].to).bottom;
			// A drop on the middle of a neighbour swaps it with the dragged text.
			if (height > (top + bottom) / 2 + (at > source.last ? -2 : 2)) at++;
		}
		this.target = at;
		const same = at >= source.first && at <= source.last + 1;
		this.line.hidden = same;
		if (!same) {
			const edge = at <= source.first ? this.view.lineBlockAt(parts[at].from).top : this.view.lineBlockAt(parts[at - 1].to).bottom;
			this.line.style.top = edge + 'px';
		}
		this.preview.hidden = false;
		this.preview.style.left = Math.min(this.x + 14, window.innerWidth - 300) + 'px';
		this.preview.style.top = Math.min(this.y + 12, window.innerHeight - 42) + 'px';
		if (!this.frame) this.frame = requestAnimationFrame(this.scroll);
	}

	private scroll = () => {
		this.frame = 0;
		const bounds = this.scroller.getBoundingClientRect();
		const delta = Math.min(0, this.y - bounds.top - 48) || Math.max(0, this.y - bounds.bottom + 86);
		if (!delta) return;
		const before = this.scroller.scrollTop;
		this.scroller.scrollTop += Math.sign(delta) * Math.min(18, Math.ceil(Math.abs(delta) / 4));
		if (this.scroller.scrollTop !== before) this.aim();
	};

	private drop = (e: PointerEvent) => {
		if (this.pointer !== e.pointerId || !this.parts || !this.source) return;
		const { first, last } = this.source;
		const bounds = this.scroller.getBoundingClientRect();
		const parts = this.parts, target = this.target;
		const under = this.handle.getBoundingClientRect();
		this.cancel();
		if (target < 0) {
			pickBlock(this.view, { from: parts[first].from, to: parts[last].to });
			// under the block, that stays in sight; by the handle when its end is far
			const end = this.view.documentTop + this.view.lineBlockAt(parts[last].to).bottom + 8;
			const far = end - under.bottom > 260 || end > innerHeight - 160;
			this.view.state.facet(blockMenu)[0]?.(this.view, { x: under.left, y: far ? under.bottom + 4 : end });
			return;
		}
		if (e.clientY < bounds.top || e.clientY > bounds.bottom || e.clientX < bounds.left || e.clientX > bounds.right) return;
		const move = moveParts(this.view.state.doc.toString(), parts, first, last, target);
		if (!move) return;
		const sel = this.view.state.selection.main;
		const from = parts[first].from, to = parts[last].to;
		const shift = (pos: number) => move.start + Math.max(0, Math.min(to, pos) - from);
		const selection = sel.from <= to && sel.to >= from
			? { anchor: shift(sel.anchor), head: shift(sel.head) }
			: { anchor: move.start };
		this.view.dispatch({
			changes: move.changes, selection, userEvent: 'move.note', annotations: isolateHistory.of('full')
		});
		this.view.focus();
	};

	private escape = (e: KeyboardEvent) => {
		if (e.key !== 'Escape') return;
		e.preventDefault();
		e.stopPropagation();
		this.cancel();
	};

	private cancel = () => {
		if (this.pointer != null && this.handle.hasPointerCapture(this.pointer)) this.handle.releasePointerCapture(this.pointer);
		this.pointer = null;
		this.target = -1;
		cancelAnimationFrame(this.frame);
		this.frame = 0;
		window.removeEventListener('keydown', this.escape, true);
		window.removeEventListener('blur', this.cancel);
		this.handle.classList.remove('moving');
		this.line.hidden = this.shade.hidden = this.preview.hidden = true;
		this.source = null;
		this.handle.hidden = true;
	};
}

export const moveHandle = [
	blockPick(),
	ViewPlugin.fromClass(MoveHandle),
	EditorView.baseTheme({
		'.cm-moveHandle': {
			position: 'absolute', left: '-31px', width: '24px', height: '26px', zIndex: '4',
			background: 'transparent', border: 'none', borderRadius: '6px', padding: '4px 6px',
			color: 'var(--faint)', cursor: 'grab', touchAction: 'none', userSelect: 'none'
		},
		'.cm-moveHandle::before': {
			content: '""', display: 'block', width: '12px', height: '18px',
			background: 'radial-gradient(circle, currentColor 1.4px, transparent 1.7px) 0 0 / 6px 6px'
		},
		'.cm-moveHandle:hover, .cm-moveHandle.moving': { color: 'var(--text)', background: 'var(--chip)' },
		'.cm-moveHandle.moving': { cursor: 'grabbing' },
		'.cm-moveSource, .cm-moveLine, .cm-movePreview': { position: 'absolute', pointerEvents: 'none', zIndex: '3' },
		'.cm-moveSource': { left: '-5px', right: '-5px', borderRadius: '6px', background: 'color-mix(in srgb, var(--main) 12%, transparent)' },
		'.cm-moveLine': { left: '-5px', right: '-5px', height: '2px', marginTop: '-1px', background: 'var(--main)' },
		'.cm-moveLine::before': { content: '""', position: 'absolute', top: '-3px', left: '-3px', width: '8px', height: '8px', borderRadius: '50%', background: 'inherit' },
		'.cm-movePreview': {
			position: 'fixed', maxWidth: '280px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis',
			background: 'var(--elevated)', color: 'var(--text)', font: '13px/1.5 var(--note-font)',
			boxShadow: 'var(--shadow-float)', borderRadius: '8px', padding: '6px 12px'
		}
	})
];
