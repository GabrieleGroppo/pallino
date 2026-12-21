<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import type { Place } from './places';

	/** One of Pallino's places: its icon, white, on a small tile of its colour. */
	let { place, size = 24 }: { place: Place; size?: number } = $props();
</script>

<span class="tile" aria-hidden="true" style:--size={`${size}px`} style:background={place.colour}><Icon name={place.icon} size={Math.round(size * 0.62)} /></span>

<style>
	.tile {
		flex: none;
		display: grid;
		place-items: center;
		width: var(--size);
		height: var(--size);
		border-radius: calc(var(--size) * 0.3);
		color: #fff;
	}
</style>
