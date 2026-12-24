<script lang="ts">
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { shell } from '$lib/ui/context';

	// a page of earlier versions: things are looked for on the line, over the tasks and the notes
	const { line } = shell();
	$effect(() => {
		const words = page.url.searchParams.get('q')?.trim();
		if (words) line.write(words);
		void goto('/tasks', { replace: true });
	});
</script>
