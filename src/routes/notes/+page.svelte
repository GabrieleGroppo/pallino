<script lang="ts">
	import { page } from '$app/state';
	import { kindFrom } from '$lib/ui/navigation';
	import NotesScreen from '$lib/ui/notes/NotesScreen.svelte';

	const kind = $derived(kindFrom(page.url));
	const title = $derived(kind === 'lists' ? 'Lists' : kind === 'bookmarks' ? 'Bookmarks' : 'Notes');
</script>

<svelte:head><title>{title} · Pallino</title></svelte:head>
<NotesScreen {kind} />
