<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { paletteOf } from '$lib/ui/theme/palettes';

	/** A space's mark: its initial on its colour; for all of them, Pallino's own. */
	let { space, size = 28 }: { space: Pick<Space, 'name' | 'palette'> | null; size?: number } = $props();
	const initial = $derived([...(space?.name.trim() ?? '')][0]?.toLocaleUpperCase() ?? '?');
</script>

{#if space}
	<span class="tile" aria-hidden="true" style:--size={`${size}px`} style:background={paletteOf(space).main}>{initial}</span>
{:else}
	<img class="tile" src="/icons/logo.svg" alt="" width={size} height={size} style:--size={`${size}px`} />
{/if}

<style>
	.tile {
		width: var(--size);
		height: var(--size);
		border-radius: calc(var(--size) * 0.3);
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		color: #fff;
		font-size: calc(var(--size) * 0.5);
		font-weight: 700;
		line-height: 1;
	}
	/* on the frame in the space's own colour the tile keeps its edge */
	:global([data-tint] .side) .tile {
		box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.14);
	}
</style>
