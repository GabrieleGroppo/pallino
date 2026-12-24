<script lang="ts" module>
	export interface SmallChoice {
		label: string;
		on?: boolean;
		quiet?: boolean;
		disabled?: boolean;
		/** Drawn before its name: a space's shape. */
		space?: Space | null;
		icon?: string;
		onpick: () => void;
	}
</script>

<script lang="ts">
	import { onMount } from 'svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';

	/**
	 * The small menu of a chip, by it ([anchor]) and inside the window. It doesn't take the cursor from what is being
	 * written, unless it was opened with the keyboard ([keys]): then the arrows are its own, and Esc gives it back.
	 */
	let {
		anchor,
		label,
		choices,
		keys = false,
		up = false,
		onclose
	}: { anchor: HTMLElement; label: string; choices: SmallChoice[]; keys?: boolean; /** Over the chip, not under it. */ up?: boolean; onclose: () => void } = $props();

	let box = $state<HTMLDivElement>();
	let at = $state({ x: 0, y: 0 });

	onMount(() => {
		const r = anchor.getBoundingClientRect();
		const { offsetWidth: w, offsetHeight: h } = box!;
		const under = r.bottom + 6;
		const over = r.top - h - 6;
		at = { x: Math.max(8, Math.min(r.left, innerWidth - w - 8)), y: up ? Math.max(8, over) : under + h > innerHeight - 8 && over >= 8 ? over : under };
		if (keys) (box!.querySelector<HTMLElement>('[aria-checked="true"]') ?? box!.querySelector<HTMLElement>('button'))?.focus();
	});

	function onkeydown(e: KeyboardEvent) {
		// its keys are its own: not the page's, nor the surface's
		e.stopPropagation();
		if (e.key === 'Escape' || e.key === 'Tab') {
			e.preventDefault();
			// closed, it has no anchor any more
			const from = anchor;
			onclose();
			from.focus();
			return;
		}
		const all = [...box!.querySelectorAll<HTMLElement>('button:not(:disabled)')];
		const i = all.indexOf(document.activeElement as HTMLElement);
		const to = { ArrowDown: i + 1, ArrowUp: i - 1 + all.length, Home: 0, End: all.length - 1 }[e.key];
		if (to == null) return;
		e.preventDefault();
		all[to % all.length]?.focus();
	}
</script>

<svelte:window
	onkeydowncapture={(e) => {
		// Esc closes it, wherever the cursor is, and nothing else with it
		if (e.key !== 'Escape' || box?.contains(e.target as Node)) return;
		e.stopPropagation();
		e.preventDefault();
		onclose();
	}}
	onpointerdown={(e) => {
		const t = e.target as Node;
		if (!box?.contains(t) && !anchor.contains(t)) onclose();
	}}
	onresize={() => {
		// a phone's keyboard going away isn't a reason to
		if (keys) onclose();
	}}
/>

<div bind:this={box} class="menu" role="menu" tabindex="-1" aria-label={label} style:left={`${at.x}px`} style:top={`${at.y}px`} {onkeydown}>
	{#each choices as c (c.label)}
		<!-- the cursor stays where it is written -->
		<button type="button" role={c.on == null ? 'menuitem' : 'menuitemradio'} aria-checked={c.on} class:quiet={c.quiet} disabled={c.disabled} onpointerdown={(e) => e.preventDefault()} onclick={c.onpick}>
			{#if c.space}<SpaceIcon space={c.space} size={18} />{:else if c.icon}<Icon name={c.icon} size={18} />{/if}
			<span>{c.label}</span>
			{#if c.on}<Icon name="check" size={17} />{/if}
		</button>
	{/each}
</div>

<style>
	.menu {
		position: fixed;
		z-index: 60;
		min-width: 168px;
		max-width: min(320px, calc(100vw - 16px));
		max-height: min(340px, calc(100dvh - 16px));
		overflow-y: auto;
		padding: 6px;
		border-radius: 16px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
	}
	button {
		min-height: 38px;
		padding: 0 12px;
		border: 0;
		border-radius: 10px;
		background: none;
		font-size: 15px;
		text-align: left;
		display: flex;
		align-items: center;
		gap: 10px;
		flex: none;
	}
	button span {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	button:hover,
	button:focus-visible {
		background: var(--chip);
		outline: none;
	}
	button[aria-checked='true'] {
		font-weight: 700;
	}
	.quiet {
		color: var(--muted);
	}
	button:disabled {
		color: var(--faint);
	}
	@media (max-width: 860px) {
		button {
			min-height: 46px;
			font-size: 16px;
		}
	}
</style>
