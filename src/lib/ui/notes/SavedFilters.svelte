<script lang="ts">
	import type { SavedNoteFilter } from '$lib/data/settings/SavedNoteFilters';
	import Chip from '$lib/ui/components/Chip.svelte';

	/**
	 * The filters kept (SavedFilters.kt): a click applies one, or takes it off. They are made, renamed and deleted in
	 * Filters, at the top of the page, not here.
	 */
	let { saved, applied, onpick }: { saved: SavedNoteFilter[]; applied: SavedNoteFilter | null; onpick: (f: SavedNoteFilter) => void } = $props();
</script>

{#if saved.length > 0}
	<div class="saved" role="group" aria-label="Saved filters">
		{#each saved as f (f.id)}
			<Chip pressed={f.id === applied?.id} icon="filters" onclick={() => onpick(f)}>{f.name}</Chip>
		{/each}
	</div>
{/if}

<style>
	.saved {
		display: flex;
		align-items: center;
		gap: 8px;
		flex: none;
	}
</style>
