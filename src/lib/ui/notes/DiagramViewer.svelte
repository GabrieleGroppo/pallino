<script lang="ts">
	import { onMount } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import type { DrawnDiagram } from './diagrams';

	/**
	 * A diagram on the whole screen, on its page's colour (it is transparent): the wheel or two fingers make it larger
	 * around where they are, a drag moves it, a click or Esc closes it (PictureViewer in NotePictures.kt).
	 */
	let {
		picture,
		what,
		background,
		ink,
		onclose
	}: { picture: DrawnDiagram; what: string; background: string; ink: string; onclose: () => void } = $props();

	const MAX = 8;
	let el = $state<HTMLDialogElement>();
	let scale = $state(1);
	let x = $state(0);
	let y = $state(0);

	onMount(() => el?.showModal());

	/** [factor] times as large, the point at ([px], [py]) of the screen staying under the pointer. */
	function zoom(factor: number, px = window.innerWidth / 2, py = window.innerHeight / 2) {
		const to = Math.min(MAX, Math.max(1, scale * factor));
		const k = to / scale;
		const cx = px - window.innerWidth / 2;
		const cy = py - window.innerHeight / 2;
		scale = to;
		x = to === 1 ? 0 : cx - (cx - x) * k;
		y = to === 1 ? 0 : cy - (cy - y) * k;
	}

	function wheel(e: WheelEvent) {
		e.preventDefault();
		zoom(Math.exp(-e.deltaY * (e.deltaMode === 1 ? 0.05 : 0.002)), e.clientX, e.clientY);
	}

	function key(e: KeyboardEvent) {
		if (e.key === '+' || e.key === '=') zoom(1.25);
		else if (e.key === '-') zoom(0.8);
		else if (e.key === '0') zoom(0);
		else return;
		e.preventDefault();
	}

	// ---- one finger (or the mouse) moves it, two make it larger ----
	const fingers = new Map<number, { x: number; y: number }>();
	let moved = false;

	function down(e: PointerEvent) {
		if (fingers.size === 0) moved = false;
		fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
	}
	function move(e: PointerEvent) {
		const was = fingers.get(e.pointerId);
		if (!was) return;
		const now = { x: e.clientX, y: e.clientY };
		const other = [...fingers].find(([id]) => id !== e.pointerId)?.[1];
		if (other) {
			const before = Math.hypot(was.x - other.x, was.y - other.y);
			const after = Math.hypot(now.x - other.x, now.y - other.y);
			if (before > 0) zoom(after / before, (now.x + other.x) / 2, (now.y + other.y) / 2);
			moved = true;
		} else {
			// a hand that shakes is still a click
			if (!moved && Math.hypot(now.x - was.x, now.y - was.y) < 4) return;
			moved = true;
			if (scale > 1) {
				x += now.x - was.x;
				y += now.y - was.y;
			}
		}
		fingers.set(e.pointerId, now);
	}
	function up(e: PointerEvent) {
		if (!fingers.delete(e.pointerId)) return;
		if (e.type === 'pointerup' && fingers.size === 0 && !moved && e.button === 0) el?.close();
	}
</script>

<dialog bind:this={el} aria-label={what} style:background style:color={ink} {onclose} onkeydown={key}>
	<!-- svelte-ignore a11y_no_static_element_interactions (the keyboard has Esc, + and -, and the button) -->
	<div class="area" class:larger={scale > 1} onwheel={wheel} onpointerdown={down} onpointermove={move} onpointerup={up} onpointercancel={up}>
		<img
			src={picture.src}
			alt={what}
			draggable="false"
			style:--w={`${picture.width}px`}
			style:aspect-ratio={picture.width / picture.height}
			style:--ratio={picture.width / picture.height}
			style:transform={`translate(${x}px, ${y}px) scale(${scale})`}
		/>
	</div>
	<button class="close" aria-label="Close" title="Close" onclick={() => el?.close()}><Icon name="close" /></button>
</dialog>

<style>
	dialog {
		width: 100vw;
		height: 100dvh;
		max-width: none;
		max-height: none;
		margin: 0;
		padding: 0;
		border: 0;
		overflow: hidden;
		outline: none;
	}
	.area {
		width: 100%;
		height: 100%;
		display: flex;
		align-items: center;
		justify-content: center;
		overflow: hidden;
		touch-action: none;
		user-select: none;
		cursor: zoom-out;
	}
	.area.larger {
		cursor: grab;
	}
	/* as large as the screen takes; a small one no more than three times its size */
	img {
		width: min(94vw, calc(90dvh * var(--ratio)), calc(var(--w) * 3));
		height: auto;
		flex: none;
	}
	.close {
		position: absolute;
		top: calc(16px + var(--safe-top));
		right: 16px;
		width: 44px;
		height: 44px;
		border: 0;
		border-radius: 50%;
		background: color-mix(in srgb, currentColor 14%, transparent);
		color: inherit;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.close:hover {
		background: color-mix(in srgb, currentColor 24%, transparent);
	}
</style>
