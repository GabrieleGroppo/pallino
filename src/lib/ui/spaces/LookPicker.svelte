<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { PALETTES, PALETTE_NAMES } from '$lib/ui/theme/palettes';
	import SpaceIcon from './SpaceIcon.svelte';

	/** Each colour with its shape, to choose a space's: the ones other spaces have aren't there to take. */
	let {
		value,
		others,
		disabled = false,
		onpick
	}: { value: number; others: Pick<Space, 'palette' | 'name'>[]; disabled?: boolean; onpick: (palette: number) => void } = $props();

	const holder = (i: number) => others.find((s) => s.palette === i)?.name;

	/** The arrows go to the next one that can be taken, as in any group of choices. */
	function onkeydown(e: KeyboardEvent) {
		const step = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key];
		if (!step) return;
		e.preventDefault();
		const free = [...(e.currentTarget as HTMLElement).querySelectorAll<HTMLButtonElement>('button:enabled')];
		const at = free.indexOf(document.activeElement as HTMLButtonElement);
		const next = free[(at + step + free.length) % free.length];
		next?.focus();
		next?.click();
	}
</script>

<div class="looks" role="radiogroup" aria-label="Colour and shape" tabindex="-1" {onkeydown}>
	{#each PALETTES as _, i (i)}
		{@const on = value === i}
		{@const has = on ? undefined : holder(i)}
		<button
			type="button"
			role="radio"
			aria-checked={on}
			aria-label={has ? `${PALETTE_NAMES[i]}, ${has} has it` : PALETTE_NAMES[i]}
			title={has ? `${has} has it` : PALETTE_NAMES[i]}
			disabled={has != null || (disabled && !on)}
			tabindex={on ? 0 : -1}
			onclick={() => !disabled && !on && onpick(i)}><SpaceIcon space={{ palette: i }} {on} size={30} /></button
		>
	{/each}
</div>

<style>
	.looks {
		display: grid;
		grid-template-columns: repeat(8, minmax(0, 48px));
		margin-left: -8px;
		outline: none;
	}
	button {
		height: 48px;
		border: 0;
		padding: 0;
		border-radius: 14px;
		background: none;
		display: grid;
		place-items: center;
	}
	button:hover:enabled {
		background: var(--chip);
	}
	button[aria-checked='true'] {
		background: var(--chip);
		box-shadow: inset 0 0 0 2px var(--text);
	}
	button:disabled {
		opacity: 0.25;
	}
</style>
