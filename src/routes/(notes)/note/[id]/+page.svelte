<script lang="ts">
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import NoteScreen from '$lib/ui/notes/NoteScreen.svelte';

	const id = $derived(page.params.id as NoteId);
</script>

{#key id}
	<NoteScreen {id} />
{/key}
