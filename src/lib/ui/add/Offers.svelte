<script lang="ts">
	import { shell } from '$lib/ui/context';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** What the word being typed may be, on a phone: a tap puts one in its place. */
	let { onback }: { onback: () => void } = $props();
	const { vm, add } = shell();
</script>

<div class="row" role="group" aria-label="What it may be">
	{#each add.offers?.items ?? [] as o, i (o.key)}
		{@const space = vm.pool.space(o.space)}
		<button
			type="button"
			class:tinted={space}
			style={space ? spaceStyle(space) : undefined}
			onpointerdown={(e) => e.preventDefault()}
			onclick={() => {
				add.take(i);
				onback();
			}}>{o.label}</button
		>
	{/each}
</div>

<style>
	.row {
		display: flex;
		gap: 7px;
		overflow-x: auto;
		scrollbar-width: none;
	}
	button {
		height: 42px;
		padding: 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		font-size: 15px;
		font-weight: 600;
		white-space: nowrap;
		flex: none;
	}
	.tinted {
		background: var(--tint);
		color: var(--ink);
	}
</style>
