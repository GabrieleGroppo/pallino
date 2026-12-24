<script lang="ts">
	import { NOTE_CONTENT_LABELS, NO_NOTE_FILTERS, anyNoteFilter, sameNoteFilters, suggestedName, tagLabel, type NoteContent } from '$lib/logic/notes/NoteFilters';
	import { notesSaid } from '$lib/logic/pool/labels';
	import Choices from '$lib/ui/components/Choices.svelte';
	import { shell } from '$lib/ui/context';
	import FilterPanel from '$lib/ui/pool/FilterPanel.svelte';
	import type { NotesViewModel } from './NotesViewModel.svelte';

	/** Notes can be narrowed by the to-dos in them; a tag is there only while a filter kept before has one. */
	let { open, list, onclose }: { open: boolean; list: NotesViewModel; onclose: () => void } = $props();
	const { toast } = shell();
	const f = $derived(list.filters);
	const contents = (Object.keys(NOTE_CONTENT_LABELS) as NoteContent[]).filter((c) => c !== 'Any').map((value) => ({ value, label: NOTE_CONTENT_LABELS[value] }));
</script>

<FilterPanel
	{open}
	kept={list.kept.map((k) => ({ id: k.id, name: k.name, on: sameNoteFilters(k.filters, f) }))}
	on={anyNoteFilter(f)}
	suggested={suggestedName(f)}
	show={list.shown.length === 0 ? 'Close' : `Show ${notesSaid(list.shown.length)}`}
	onpick={(id) => {
		const picked = list.kept.find((k) => k.id === id)!.filters;
		list.filters = sameNoteFilters(picked, f) ? NO_NOTE_FILTERS : picked;
	}}
	onreset={() => (list.filters = NO_NOTE_FILTERS)}
	onkeep={(name) => list.keep(name)}
	onrename={(id, name) => list.renameKept(id, name)}
	ondelete={(id) => {
		const undo = list.dropKept(id);
		toast('Filter deleted', undo);
	}}
	{onclose}
>
	<Choices title="What is in them" value={f.content} choices={contents} onpick={(content) => (list.filters = { ...f, content: f.content === content ? 'Any' : content })} />
	{#if f.tag != null}<Choices title="Tag" value={f.tag} choices={[{ value: f.tag, label: tagLabel(f.tag) }]} onpick={() => (list.filters = { ...f, tag: null })} />{/if}
</FilterPanel>
