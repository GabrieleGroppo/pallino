<script lang="ts">
	import type { NoteWriting } from './NoteWriting.svelte';

	/** The panels of a note being written (NoteWriting): a table's editor and a list's, each loaded when one opens. */
	let { writing }: { writing: NoteWriting } = $props();
</script>

{#if writing.panel}
	{#await import('$lib/ui/notes/EmbedPanel.svelte') then { default: EmbedPanel }}
		{#key writing.panel}
			<EmbedPanel embed={writing.panel.embed} ondone={(source, info) => writing.fromPanel(source, info)} ondelete={() => writing.fromPanel(null)} />
		{/key}
	{/await}
{/if}

{#if writing.listPanel}
	{#await import('$lib/ui/notes/ListPanel.svelte') then { default: ListPanel }}
		{#key writing.listPanel}
			<ListPanel list={writing.listPanel} ondone={writing.fromListPanel} />
		{/key}
	{/await}
{/if}
