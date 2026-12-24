<script lang="ts">
	import { shell } from '$lib/ui/context';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** The projects a "#" being typed may be, or the people an "@" may: a click puts one on the line. */
	let { onback }: { onback: () => void } = $props();
	const { vm, line } = shell();
</script>

<div class="row" role="group" aria-label="What it may be">
	{#each line.typed as s (s.label)}
		{@const space = vm.pool.space(s.space)}
		<button
			type="button"
			class:tinted={space}
			style={space ? spaceStyle(space) : undefined}
			onpointerdown={(e) => e.preventDefault()}
			onclick={() => {
				line.text = `${s.line} `;
				onback();
			}}>{s.label}</button
		>
	{/each}
</div>

<style>
	.row {
		display: flex;
		flex-wrap: wrap;
		gap: 7px;
	}
	button {
		height: 34px;
		padding: 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		font-size: 14px;
		font-weight: 600;
		white-space: nowrap;
		flex: none;
	}
	.tinted {
		background: var(--tint);
		color: var(--ink);
	}
	button:hover,
	button:focus-visible {
		box-shadow: inset 0 0 0 2px currentColor;
	}
	@media (max-width: 860px) {
		.row {
			flex-wrap: nowrap;
			overflow-x: auto;
			scrollbar-width: none;
		}
		button {
			height: 42px;
			font-size: 15px;
		}
	}
</style>
