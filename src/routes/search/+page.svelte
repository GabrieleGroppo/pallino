<script lang="ts">
	import { goto } from '$app/navigation';
	import SearchScreen from '$lib/ui/search/SearchScreen.svelte';
	import { phone } from '$lib/ui/phone.svelte';

	// a page of a phone's: a computer searches in the bar at the top of every page
	$effect(() => {
		if (!phone.current) void goto('/home', { replaceState: true });
	});
</script>

{#if phone.current}<SearchScreen />{/if}
