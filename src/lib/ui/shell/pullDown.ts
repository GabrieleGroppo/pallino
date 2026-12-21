/** How far a finger goes down before it counts (ui/common/PullDown.kt). */
export const PULL_DISTANCE = 72;

/**
 * A finger pulling [node] down calls [onpull], once for each pull, when it has gone far enough: from what doesn't scroll,
 * or from the top of what does. One that starts further down is scrolling, and one that goes sideways moves a row of chips;
 * neither do a field, a handle to drag, and a page with a menu or a sheet over it. Returns how to stop.
 */
export function pullDown(node: HTMLElement, onpull: () => void): () => void {
	let from: { x: number; y: number; scrolls: HTMLElement[] } | null = null;

	function start(e: TouchEvent) {
		from = null;
		const target = e.target;
		if (e.touches.length !== 1 || !(target instanceof Element)) return;
		if (target.closest('input, textarea, select, [contenteditable=true], [data-handle], dialog')) return;
		const scrolls: HTMLElement[] = [];
		for (let el: Element | null = target; el && el !== node; el = el.parentElement) {
			if (el instanceof HTMLElement && el.scrollHeight > el.clientHeight) scrolls.push(el);
		}
		if (scrolls.some((el) => el.scrollTop > 0)) return;
		from = { x: e.touches[0].clientX, y: e.touches[0].clientY, scrolls };
	}

	function move(e: TouchEvent) {
		if (!from) return;
		const down = e.touches[0].clientY - from.y;
		const aside = Math.abs(e.touches[0].clientX - from.x);
		if (e.touches.length !== 1 || down < -8 || (aside > 24 && aside > down) || from.scrolls.some((el) => el.scrollTop > 0)) {
			from = null;
			return;
		}
		if (down < PULL_DISTANCE || aside > down / 2) return;
		from = null;
		// a long press on the way has opened the menu of a row: the finger is on that
		if (!document.querySelector('dialog[open], [role=menu]')) onpull();
	}

	const end = () => (from = null);
	node.addEventListener('touchstart', start, { passive: true });
	node.addEventListener('touchmove', move, { passive: true });
	node.addEventListener('touchend', end);
	node.addEventListener('touchcancel', end);
	return () => {
		node.removeEventListener('touchstart', start);
		node.removeEventListener('touchmove', move);
		node.removeEventListener('touchend', end);
		node.removeEventListener('touchcancel', end);
	};
}
