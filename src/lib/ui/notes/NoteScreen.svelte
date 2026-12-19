<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { shell } from '$lib/ui/context';
	import { sectionHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import NotePane from './NotePane.svelte';

	let { id }: { id: NoteId } = $props();
	const { app, notesList, tint } = shell();

	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => app.notes.observeNoteHeaders().subscribe((v) => (notes = v)));
	const me = $derived(notes.find((n) => n.id === id));
	const spaces = $derived(shell().vm.uiState.spaces);

	/** The list it was opened from, with its tab, space and filters (the templates have theirs); or all the notes. */
	function listHref(): string {
		const template = me?.type === 'template';
		const last = notesList().scroll?.key;
		if (last != null && (new URLSearchParams(last).get('templates') === '1') === template) return `/notes${last}`;
		return sectionHref('notes', { space: null, project: null }, { templates: template ? '1' : null });
	}

	let leaving = false;
	function back() {
		if (leaving) return;
		leaving = true;
		if (page.state.fromNotes) history.back();
		else void goto(listHref(), { replaceState: true });
	}

	// a note just made (a template used, a new template) opens ready to write
	const startEditing = page.url.searchParams.get('edit') === '1';

	// the frame around it is in its space's colour
	const space = $derived(spaces.find((r) => r.space.id === me?.space)?.space ?? null);
	$effect(() => tint(space));
	onDestroy(() => tint(null));
</script>

<svelte:head><title>{me?.title ?? 'Note'} · Pallino</title></svelte:head>

<div class="area" style={spaceStyle(space)}>
	<NotePane {id} {startEditing} onback={back} />
</div>

<style>
	.area {
		flex: 1;
		min-height: 0;
		display: flex;
		justify-content: center;
		margin: 12px 12px 12px 0;
		border-radius: var(--radius-page);
		/* the note's own grey (NotePane, data-quiet); in high colour with its space's colour for edge */
		background: var(--backdrop);
		overflow: hidden;
	}
	:global(:root:not([data-colour='low'])) .area {
		border: 3px solid var(--main);
	}
	@media (max-width: 860px) {
		/* a page of its own, to the edges, as on Android: on the note's grey (NotePane, data-quiet) */
		.area,
		:global(:root:not([data-colour='low'])) .area {
			margin: 0;
			border-radius: 0;
			border: 0;
			background: var(--backdrop);
		}
	}
</style>
