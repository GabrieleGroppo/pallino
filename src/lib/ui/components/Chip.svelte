<script lang="ts">
	import type { Snippet } from 'svelte';
	import Icon from './Icon.svelte';

	/** A filter in the dark header: outlined, filled when on. [solid] is the "Filters" button's look. */
	let {
		pressed = undefined,
		icon = undefined,
		solid = false,
		badge = 0,
		onclick,
		children
	}: { pressed?: boolean; icon?: string; solid?: boolean; badge?: number; onclick: () => void; children: Snippet } = $props();
</script>

<button class="chip" class:solid aria-pressed={pressed} {onclick}>
	{#if icon}<Icon name={icon} size={18} />{/if}
	{@render children()}
	{#if badge > 0}<span class="badge">{badge}</span>{/if}
</button>

<style>
	.chip {
		height: 44px;
		padding: 0 16px;
		border-radius: 999px;
		border: 1.5px solid var(--frame-outline);
		background: transparent;
		color: var(--frame-title);
		font-size: 15px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.chip:hover {
		background: var(--frame-hover);
	}
	.chip[aria-pressed='true'] {
		background: var(--frame-pill);
		border-color: var(--frame-pill);
		color: var(--frame-on-pill);
	}
	.solid {
		border: 0;
		background: var(--frame-strong);
		padding: 0 18px;
	}
	.solid:hover {
		background: var(--frame-strong-hover);
	}
	.badge {
		min-width: 20px;
		height: 20px;
		border-radius: 999px;
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-size: 12px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 0 6px;
	}
</style>
