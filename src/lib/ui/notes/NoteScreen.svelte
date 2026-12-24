<script lang="ts">
	import type { Snippet } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref } from '$lib/ui/navigation';
	import NotePane from './NotePane.svelte';

	let { id }: { id: NoteId } = $props();
	const { line } = shell();

	let leaving = false;
	function back() {
		if (leaving) return;
		leaving = true;
		void goto(placeHref('notes', line.place), { replace: true });
	}

	// a note just made opens ready to write
	const startEditing = page.url.searchParams.get('edit') === '1';
</script>

{#snippet header(actions: Snippet, onback: () => void)}
	<header>
		<button class="back" aria-label="Back to the notes" title="Back (Esc)" onclick={onback}><Icon name="back" size={21} /></button>
		<span></span>
		{@render actions()}
	</header>
{/snippet}

<NotePane {id} {startEditing} {header} onback={back} />

<style>
	header {
		display: flex;
		align-items: center;
		gap: 4px;
		padding: calc(8px + var(--safe-top)) 14px 4px;
		flex: none;
	}
	span {
		flex: 1;
	}
	.back {
		width: 42px;
		height: 42px;
		border: 0;
		border-radius: 50%;
		background: none;
		display: grid;
		place-items: center;
	}
	.back:hover {
		background: var(--chip);
	}
</style>
