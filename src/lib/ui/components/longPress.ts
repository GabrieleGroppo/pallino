import { MediaQuery } from 'svelte/reactivity';

/** A screen used with a finger, not a mouse: a long press is the right click there, and dragging is the board's own. */
export const touch = new MediaQuery('pointer: coarse', false);

/** A finger held still on an element, and where: what a long press is on. */
export interface Hold {
	el: HTMLElement;
	x: number;
	y: number;
}

export interface LongPress {
	/** What can be held: a row, a card. */
	selector: string;
	/** The finger held still long enough on one of them: its menu, as a right click. */
	onpress: (hold: Hold) => void;
	/** The finger moving after that (the page doesn't scroll then): a card dragged. */
	onmove?: (x: number, y: number, hold: Hold) => void;
	/** The finger lifted after a press ([cancelled] when the browser took it back). */
	onrelease?: (x: number, y: number, hold: Hold, cancelled: boolean) => void;
}

/** How long a finger stays still for a long press (Android's is 400–500 ms), and how far it may move meanwhile. */
const HOLD_MS = 450;
const SLOP = 10;

/**
 * The long press of a phone, as the right click of the computer (an action on a list): a finger held still on an element
 * of [selector] calls [onpress], with a short vibration where there is one; it then has the finger, which no longer
 * scrolls the page, and the click it would make is not one. The browser's own menu (Android's, iOS's callout) isn't
 * shown on those elements: the items should also be `-webkit-touch-callout: none; user-select: none` there.
 */
export function longPress(node: HTMLElement, params: LongPress) {
	let p = params;
	let timer: ReturnType<typeof setTimeout> | null = null;
	let start: { x: number; y: number; el: HTMLElement; id: number } | null = null;
	let held: Hold | null = null;

	const clear = () => {
		if (timer != null) clearTimeout(timer);
		timer = null;
	};

	function down(e: PointerEvent) {
		if (e.pointerType === 'mouse' || !e.isPrimary) return;
		const el = (e.target as Element | null)?.closest<HTMLElement>(p.selector);
		if (!el || !node.contains(el)) return;
		start = { x: e.clientX, y: e.clientY, el, id: e.pointerId };
		clear();
		timer = setTimeout(() => {
			timer = null;
			if (!start) return;
			held = { el: start.el, x: start.x, y: start.y };
			navigator.vibrate?.(12);
			p.onpress(held);
		}, HOLD_MS);
	}

	function move(e: PointerEvent) {
		if (!start || e.pointerId !== start.id) return;
		if (held) p.onmove?.(e.clientX, e.clientY, held);
		else if (Math.hypot(e.clientX - start.x, e.clientY - start.y) > SLOP) {
			// a scroll, not a press
			clear();
			start = null;
		}
	}

	function up(e: PointerEvent) {
		if (!start || e.pointerId !== start.id) return;
		clear();
		const h = held;
		start = null;
		held = null;
		if (!h) return;
		p.onrelease?.(e.clientX, e.clientY, h, e.type === 'pointercancel');
		swallowClick(h.el);
	}

	/** Once the press is held, the finger is the press's: the page doesn't scroll under it. */
	function touchmove(e: TouchEvent) {
		if (held && e.cancelable) e.preventDefault();
	}

	/** Android's long press is a contextmenu event: the browser's menu would come over the app's. */
	function contextmenu(e: Event) {
		if (touch.current && (e.target as Element | null)?.closest(p.selector)) e.preventDefault();
	}

	node.addEventListener('pointerdown', down);
	node.addEventListener('pointermove', move);
	node.addEventListener('pointerup', up);
	node.addEventListener('pointercancel', up);
	node.addEventListener('touchmove', touchmove, { passive: false });
	node.addEventListener('contextmenu', contextmenu);
	return {
		update(next: LongPress) {
			p = next;
		},
		destroy() {
			clear();
			node.removeEventListener('pointerdown', down);
			node.removeEventListener('pointermove', move);
			node.removeEventListener('pointerup', up);
			node.removeEventListener('pointercancel', up);
			node.removeEventListener('touchmove', touchmove);
			node.removeEventListener('contextmenu', contextmenu);
		}
	};
}

/** Where a long press's menu goes: under what was held, out from under the finger (above it, where there is no room). */
export function underHeld(h: Hold): Hold {
	const r = h.el.getBoundingClientRect();
	return { el: h.el, x: h.x, y: r.bottom + 6 };
}

/**
 * The click a finger may make on [el] as it is lifted after a long press: not one (it would open what was held). A tap
 * on its menu, right after, is one.
 */
function swallowClick(el: HTMLElement) {
	const stop = (e: Event) => {
		if (!el.contains(e.target as Node)) return;
		e.preventDefault();
		e.stopPropagation();
	};
	addEventListener('click', stop, { capture: true });
	setTimeout(() => removeEventListener('click', stop, { capture: true }), 400);
}
