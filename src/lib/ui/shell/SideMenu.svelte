<script lang="ts">
	import type { Snippet } from 'svelte';

	/**
	 * A phone's side menu, over the page from its left edge. As a native <dialog> it has the keyboard, and Esc and the
	 * phone's Back close it; so do a touch outside it, a finger that moves it back to the left, and a link chosen in it.
	 */
	let { open, onclose, children }: { open: boolean; onclose: () => void; children: Snippet } = $props();

	let el = $state<HTMLDialogElement>();
	/** On the screen: open, or on its way out. */
	let shown = $state(false);
	/** A key was pressed in it: the button that has the focus again shows it. */
	let keys = false;

	$effect(() => {
		if (!open || !el) return;
		shown = true;
		drag = 0;
		keys = false;
		if (!el.open) el.showModal();
	});

	/** Out of the screen: the page is under the finger again. */
	function gone() {
		if (open) return;
		shown = false;
		el?.close();
		// the browser gives the focus back to the menu's button: Safari rings it even for a finger
		const back = document.activeElement;
		if (keys || !(back instanceof HTMLElement) || back === document.body) return;
		back.style.outline = 'none';
		back.addEventListener('blur', () => back.style.removeProperty('outline'), { once: true });
	}

	// ---- it follows the finger back to the left ----
	let drag = $state(0);
	let dragging = $state(false);
	let from: { x: number; y: number; at: number } | null = null;

	function down(e: PointerEvent) {
		if (e.pointerType !== 'mouse' && e.isPrimary && open) from = { x: e.clientX, y: e.clientY, at: e.timeStamp };
	}
	function move(e: PointerEvent) {
		if (!from || !e.isPrimary) return;
		const x = e.clientX - from.x;
		if (!dragging) {
			// a finger going up or down scrolls the list: that is the browser's, and it says pointercancel
			if (x > -8 || Math.abs(x) < Math.abs(e.clientY - from.y)) return;
			dragging = true;
			el?.setPointerCapture(e.pointerId);
		}
		drag = Math.min(0, x);
	}
	function up(e: PointerEvent) {
		if (!from) return;
		const quick = drag / Math.max(1, e.timeStamp - from.at) < -0.4;
		if (dragging && e.type === 'pointerup' && (drag < -100 || (quick && drag < -24))) onclose();
		else drag = 0;
		from = null;
		dragging = false;
	}
</script>

<!-- svelte-ignore a11y_no_noninteractive_element_interactions (a touch outside it; Esc is the dialog's) -->
<!-- svelte-ignore a11y_click_events_have_key_events -->
<dialog
	bind:this={el}
	aria-label="Menu"
	class:leaving={shown && !open}
	class:dragging
	style:--drag={drag ? `${drag}px` : undefined}
	oncancel={(e) => {
		e.preventDefault();
		onclose();
	}}
	onclose={() => {
		// the event comes a moment after: the menu may be open again
		if (el?.open) return;
		shown = false;
		onclose();
	}}
	onanimationend={(e) => {
		if (e.target === el && !e.pseudoElement) gone();
	}}
	onkeydown={() => (keys = true)}
	onpointerdown={down}
	onpointermove={move}
	onpointerup={up}
	onpointercancel={up}
	onclick={(e) => {
		const at = e.target as Element;
		// the backdrop (the dialog itself, outside its content), or a link, that goes where it says
		if (at === el || at.closest('a')) onclose();
	}}
>
	{#if shown}{@render children()}{/if}
</dialog>

<style>
	dialog {
		position: fixed;
		inset: 0 auto 0 0;
		width: min(328px, calc(100vw - 56px));
		height: var(--screen);
		max-height: none;
		margin: 0;
		padding: 0;
		border: 0;
		border-radius: 0 28px 28px 0;
		background: var(--frame);
		color: var(--frame-text);
		overflow: hidden;
		outline: none;
		box-shadow: 0 0 40px rgba(0, 0, 0, 0.4);
		transform: translateX(var(--drag, 0));
		transition: transform 0.2s ease;
	}
	dialog.dragging {
		transition: none;
	}
	/* a finger up and down scrolls; to the sides it is the menu's */
	dialog,
	dialog :global(*) {
		touch-action: pan-y;
	}
	dialog[open] {
		animation: come 0.24s cubic-bezier(0.2, 0.8, 0.2, 1);
	}
	dialog[open]::backdrop {
		background: var(--scrim);
		animation: fade 0.24s ease-out;
	}
	dialog[open].leaving {
		animation: go 0.18s ease-in forwards;
	}
	dialog[open].leaving::backdrop {
		animation: fade-out 0.18s ease-in forwards;
	}
	@keyframes come {
		from {
			transform: translateX(-100%);
		}
	}
	@keyframes go {
		to {
			transform: translateX(-100%);
		}
	}
	@keyframes fade {
		from {
			opacity: 0;
		}
	}
	@keyframes fade-out {
		to {
			opacity: 0;
		}
	}
</style>
