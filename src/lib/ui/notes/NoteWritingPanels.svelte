<script lang="ts">
	import type { NoteWriting } from './NoteWriting.svelte';

	/** The panel of a note being written (NoteWriting): a list's, loaded when one opens. */
	let { writing }: { writing: NoteWriting } = $props();
</script>

{#if writing.listPanel}
	{#await import('$lib/ui/notes/ListPanel.svelte') then { default: ListPanel }}
		{#key writing.listPanel}
			<ListPanel list={writing.listPanel} ondone={writing.fromListPanel} />
		{/key}
	{/await}
{/if}
