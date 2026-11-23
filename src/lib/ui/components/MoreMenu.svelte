<script lang="ts">
	import Chip from './Chip.svelte';
	import Icon from './Icon.svelte';

	/** The ⋯ of a phone's header: where else the page leads, in a list that drops under it. */
	let { items }: { items: { label: string; icon: string; href: string }[] } = $props();

	let open = $state(false);
	const label = $derived(`More: ${items.map((i) => i.label.toLowerCase()).join(', ')}`);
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
		<div class="menu" role="menu">
			{#each items as item (item.href)}
				<a role="menuitem" href={item.href} onclick={() => (open = false)}><Icon name={item.icon} />{item.label}</a>
			{/each}
		</div>
	{/if}
</div>

<style>
	.wrap {
		position: relative;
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
	a {
		display: flex;
		align-items: center;
		gap: 14px;
		min-height: 48px;
		padding: 0 14px;
		border-radius: 12px;
		font-size: 16px;
		text-decoration: none;
	}
	a:active {
		background: var(--chip);
	}
	.menu :global(.ico) {
		color: var(--muted);
	}
</style>
