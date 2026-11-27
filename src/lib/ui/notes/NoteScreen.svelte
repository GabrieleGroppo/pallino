<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto, replaceState } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { shell } from '$lib/ui/context';
	import { noteHref, sectionHref } from '$lib/ui/navigation';
	import { paletteOf, spaceStyle } from '$lib/ui/theme/palettes';
	import NotePane from './NotePane.svelte';
	import SideBySideDialog from './SideBySideDialog.svelte';

	/**
	 * A note on its own page (the design's "Note"), to its edges; or two notes side by side, with a handle between them. On
	 * the computer a note chosen in the list opens over it instead (NoteQuickView.svelte).
	 */
	let { id, other }: { id: NoteId; other: NoteId | null } = $props();
	const { app, notesList, tint } = shell();

	let focus = $state<'left' | 'right'>('left');
	let ratio = $state(0.5);
	let pickerOpen = $state(false);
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

	function back() {
		void goto(listHref());
	}

	/** Over that list, in the quick view; the address stays the note's, as when it is opened from its card. */
	async function quickView(editing: boolean) {
		await goto(listHref(), { replaceState: true, state: { note: { id, full: false, edit: editing } } });
		replaceState(noteHref(id), page.state);
	}
	// a note just made (a template used, a new template) opens ready to write
	const startEditing = page.url.searchParams.get('edit') === '1';

	// the frame around it is in its space's colour
	const space = $derived(spaces.find((r) => r.space.id === me?.space)?.space ?? null);
	$effect(() => tint(space));
	onDestroy(() => tint(null));

	// the handle between two notes: a drag, or the arrow keys
	let splitEl = $state<HTMLDivElement>();
	function drag(e: PointerEvent) {
		const el = splitEl;
		if (!el) return;
		const rect = el.getBoundingClientRect();
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
		const move = (ev: PointerEvent) => (ratio = Math.min(0.8, Math.max(0.2, (ev.clientX - rect.left) / rect.width)));
		const up = () => {
			window.removeEventListener('pointermove', move);
			window.removeEventListener('pointerup', up);
		};
		window.addEventListener('pointermove', move);
		window.addEventListener('pointerup', up);
	}
</script>

<svelte:head><title>{me?.title ?? 'Note'} · Pallino</title></svelte:head>

{#if other}
	<div class="split-area" bind:this={splitEl}>
		<div class="half" role="group" style:flex-basis={`${ratio * 100}%`} onfocusin={() => (focus = 'left')} onpointerdown={() => (focus = 'left')}>
			{#key id}
				<NotePane
					{id}
					split
					focused={focus === 'left'}
					onback={back}
					onclose={() => goto(noteHref(other))}
					onkeep={() => goto(noteHref(id))}
				/>
			{/key}
		</div>
		<!-- svelte-ignore a11y_no_noninteractive_tabindex, a11y_no_noninteractive_element_interactions (a focusable separator, as WAI-ARIA has it) -->
		<div
			class="handle"
			role="separator"
			aria-orientation="vertical"
			aria-label="Resize notes"
			aria-valuenow={Math.round(ratio * 100)}
			aria-valuemin={20}
			aria-valuemax={80}
			tabindex="0"
			onpointerdown={drag}
			onkeydown={(e) => {
				if (e.key === 'ArrowLeft') ratio = Math.max(0.2, ratio - 0.05);
				if (e.key === 'ArrowRight') ratio = Math.min(0.8, ratio + 0.05);
			}}
		>
			<span></span>
		</div>
		<div class="half" role="group" style:flex-basis={`${(1 - ratio) * 100}%`} onfocusin={() => (focus = 'right')} onpointerdown={() => (focus = 'right')}>
			{#key other}
				<NotePane
					id={other}
					split
					focused={focus === 'right'}
					onback={back}
					onclose={() => goto(noteHref(id))}
					onkeep={() => goto(noteHref(other))}
				/>
			{/key}
		</div>
	</div>
{:else}
	<div class="area" style={spaceStyle(space)} style:--pane-bg={paletteOf(space).main}>
		<NotePane {id} {startEditing} onview={(_, editing) => quickView(editing)} onback={back} onsideBySide={() => (pickerOpen = true)} />
	</div>
{/if}

<SideBySideDialog {id} open={pickerOpen} onclose={() => (pickerOpen = false)} />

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
	.split-area {
		flex: 1;
		min-height: 0;
		display: flex;
		margin: 12px 12px 12px 0;
		background: var(--frame-deep);
		border-radius: var(--radius-page);
		padding: 14px;
	}
	.half {
		min-width: 0;
		display: flex;
		flex-grow: 1;
		flex-shrink: 1;
	}
	.handle {
		flex: 0 0 18px;
		display: flex;
		align-items: center;
		justify-content: center;
		cursor: col-resize;
		touch-action: none;
	}
	.handle span {
		width: 4px;
		height: 44px;
		border-radius: 999px;
		background: var(--frame-outline);
	}
	.handle:hover span,
	.handle:focus-visible span {
		background: var(--frame-title);
	}
	@media (max-width: 860px) {
		/* a page of its own, to the edges, as on Android: in high colour in its space's colour */
		.area,
		:global(:root:not([data-colour='low'])) .area {
			margin: 0;
			border-radius: 0;
			border: 0;
			background: var(--pane-bg);
		}
		:global(:root[data-colour='low']) .area {
			background: var(--backdrop);
		}
		.split-area {
			flex-direction: column;
			margin: 0;
			border-radius: 0;
		}
		.handle {
			display: none;
		}
	}
</style>
