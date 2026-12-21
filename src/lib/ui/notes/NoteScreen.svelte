<script lang="ts">
	import { onDestroy, type Snippet } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { shell } from '$lib/ui/context';
	import { ALL, sectionHref, type Scope } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import PhoneNoteBar from '$lib/ui/shell/PhoneNoteBar.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import NotePane from './NotePane.svelte';

	let { id }: { id: NoteId } = $props();
	const { app, tint } = shell();

	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => app.notes.observeNoteHeaders().subscribe((v) => (notes = v)));
	const me = $derived(notes.find((n) => n.id === id));
	const spaces = $derived(shell().vm.uiState.spaces);
	const space = $derived(spaces.find((r) => r.space.id === me?.space)?.space ?? null);
	const parent = $derived<Scope>(me && space
		? { space: space.id, project: me.projectId, inbox: me.projectId == null }
		: ALL);
	const library = $derived(me?.type === 'template' ? 'Templates' : me?.archived ? 'Archive' : undefined);

	function listHref(): string {
		return sectionHref('notes', parent, {
			templates: library === 'Templates' ? '1' : null,
			archived: library === 'Archive' ? '1' : null
		});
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
	$effect(() => tint(space));
	onDestroy(() => tint(null));
</script>

<svelte:head><title>{me?.title ?? 'Note'} · Pallino</title></svelte:head>

{#snippet header(actions: Snippet, onback: () => void)}
	<WorkspaceBar scope={parent} {library} title={me?.title || 'Note'} {actions} {onback}>
		{#snippet phoneBar(at)}<PhoneNoteBar {...at} title={me?.title || 'Note'} {actions} {onback} />{/snippet}
	</WorkspaceBar>
{/snippet}

<div class="area" style={spaceStyle(space)}>
	<NotePane {id} {startEditing} {header} onback={back} />
</div>

<style>
	.area {
		flex: 1;
		min-height: 0;
		display: flex;
		flex-direction: column;
		background: var(--surface);
	}
</style>
