<script lang="ts">
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import NotesScreen from '$lib/ui/notes/NotesScreen.svelte';

	// the list stays as notes are opened from it: it is here, over their pages
	let { children } = $props();
	const id = $derived((page.params.id as NoteId | undefined) ?? null);
</script>

<NotesScreen {id} {children} />
