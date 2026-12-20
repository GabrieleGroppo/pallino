<script lang="ts">
	import Chip from './Chip.svelte';
	import Icon from './Icon.svelte';

	/** The ⋯ of a header: where else the page leads, or what else it does, in a list that drops under it. */
	let { items, label: name, align }: { items: { label: string; icon: string; href?: string; onclick?: () => void }[]; label?: string; align?: 'trigger' } = $props();

	let open = $state(false);
	const label = $derived(name ?? `More: ${items.map((i) => i.label.toLowerCase()).join(', ')}`);
</script>

<svelte:window
	onkeydown={(e) => {
		if (e.key === 'Escape') open = false;
	}}
/>

<div class="wrap">
	<Chip round icon="more" {label} onclick={() => (open = !open)} />
	{#if open}
		<!-- a touch outside closes it, and does nothing to what is under the finger -->
		<button class="cover" aria-label="Close" tabindex="-1" onclick={() => (open = false)}></button>
		<div class="menu" class:anchored={align === 'trigger'} role="menu">
			{#each items as item (item.label)}
				{#if item.href}
					<a role="menuitem" href={item.href} onclick={() => (open = false)}><Icon name={item.icon} />{item.label}</a>
				{:else}
					<button
						role="menuitem"
						onclick={() => {
							open = false;
							item.onclick?.();
						}}><Icon name={item.icon} />{item.label}</button
					>
				{/if}
			{/each}
		</div>
	{/if}
</div>

<style>
	.wrap {
		position: relative;
	}
	/* on the computer, as tall as the chips beside it */
	@media (min-width: 861px) {
		.wrap :global(.chip.round) {
			width: 36px;
			height: 36px;
		}
	}
	.cover {
		position: fixed;
		inset: 0;
		z-index: 9;
		border: 0;
		background: none;
	}
	.menu {
		position: fixed;
		right: 16px;
		margin-top: 8px;
		z-index: 10;
		min-width: 210px;
		padding: 8px;
		border-radius: 18px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
	}
	.menu.anchored {
		position: absolute;
		top: 100%;
		right: 0;
	}

	.menu button {
		border: 0;
		background: none;
		color: inherit;
		text-align: left;
	}
	.menu a,
	.menu button {
		display: flex;
		align-items: center;
		gap: 14px;
		min-height: 48px;
		padding: 0 14px;
		border-radius: 12px;
		font-size: 16px;
		text-decoration: none;
	}
	.menu a:active,
	.menu button:active {
		background: var(--chip);
	}
	@media (hover: hover) {
		.menu a:hover,
		.menu button:hover {
			background: var(--chip);
		}
	}
	.menu :global(.ico) {
		color: var(--muted);
	}
</style>
