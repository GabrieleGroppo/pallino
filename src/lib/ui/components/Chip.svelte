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
		color: #fff;
		font-size: 15px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.chip:hover {
		background: rgba(255, 255, 255, 0.06);
	}
	.chip[aria-pressed='true'] {
		background: #fff;
		border-color: #fff;
		color: #1b1b21;
	}
	.solid {
		border: 0;
		background: var(--frame-strong);
		padding: 0 18px;
	}
	.solid:hover {
		background: #55555f;
	}
	.badge {
		min-width: 20px;
		height: 20px;
		border-radius: 999px;
		background: #fff;
		color: #1b1b21;
		font-size: 12px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 0 6px;
	}
</style>
