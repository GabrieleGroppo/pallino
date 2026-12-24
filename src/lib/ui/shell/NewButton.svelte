<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { Section } from '$lib/ui/navigation';

	/** A phone's +, over the bar: a new one of what the page is of. Round for a task, squared for a note. */
	let { section }: { section: Section } = $props();
	const { line, newNote } = shell();
</script>

<button class="round-new" class:note={section === 'notes'} aria-label={section === 'notes' ? 'New note' : 'New task'} onclick={() => (section === 'notes' ? newNote() : line.open())}>
	<Icon name="plus" size={25} strokeWidth={2.3} />
</button>

<style>
	.round-new {
		position: absolute;
		right: 16px;
		bottom: 16px;
		z-index: 5;
		width: 56px;
		height: 56px;
		border: 0;
		border-radius: 50%;
		background: var(--accent);
		color: var(--on-accent);
		box-shadow: var(--shadow-float);
		display: grid;
		place-items: center;
	}
	.note {
		border-radius: 16px;
	}
</style>
