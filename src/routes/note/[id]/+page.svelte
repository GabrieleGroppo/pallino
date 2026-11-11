<script lang="ts">
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import NoteScreen from '$lib/ui/notes/NoteScreen.svelte';

	const id = $derived(page.params.id as NoteId);
	const other = $derived((page.url.searchParams.get('with') as NoteId | null) || null);
</script>

{#key id}
	<NoteScreen {id} {other} />
{/key}
