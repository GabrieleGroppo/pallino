<script lang="ts">
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { shell } from '$lib/ui/context';

	// a page of earlier versions: the search opens over any page
	const { search, openSearch } = shell();
	$effect(() => {
		const words = page.url.searchParams.get('q')?.trim();
		if (words) search.text = words;
		void goto('/tasks', { replace: true }).then(openSearch);
	});
</script>
