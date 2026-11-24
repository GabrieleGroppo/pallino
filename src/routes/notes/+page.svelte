<script lang="ts">
	import { page } from '$app/state';
	import { kindFrom } from '$lib/ui/navigation';
	import NotesScreen from '$lib/ui/notes/NotesScreen.svelte';

	const kind = $derived(kindFrom(page.url));
</script>

<NotesScreen {kind} />
