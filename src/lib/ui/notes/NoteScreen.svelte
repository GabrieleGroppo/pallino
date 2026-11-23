<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, sectionHref } from '$lib/ui/navigation';
	import { paletteOf, spaceStyle } from '$lib/ui/theme/palettes';
	import NotePane from './NotePane.svelte';

	/**
	 * A note on its own page (the design's "Note"): centred on the dark frame, expanded to the edges, or full screen
	 * without the sidebar; or two notes side by side, with a handle between them.
	 */
	let { id, other }: { id: NoteId; other: NoteId | null } = $props();
	const { app, notesList, tint } = shell();

	type View = 'center' | 'wide' | 'full';
	const view = $derived<View>((page.url.searchParams.get('view') as View | null) ?? 'center');
	let focus = $state<'left' | 'right'>('left');
	let ratio = $state(0.5);
	let pickerOpen = $state(false);
	let query = $state('');
	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => app.notes.observeNoteHeaders().subscribe((v) => (notes = v)));
	const me = $derived(notes.find((n) => n.id === id));
	const spaces = $derived(shell().vm.uiState.spaces);

	function setView(v: View) {
		void goto(noteHref(id, { view: v === 'center' ? null : v, with: other }), { replaceState: true, keepFocus: true, noScroll: true });
	}

	function back() {
		// the list it was opened from, with its tab, space and filters (the templates have theirs); or all the notes
		const template = me?.type === 'template';
		const last = notesList().scroll?.key;
		if (last != null && (new URLSearchParams(last).get('templates') === '1') === template) void goto(`/notes${last}`);
		else void goto(sectionHref('notes', { space: null, project: null }, { templates: template ? '1' : null }));
	}
	// a note just made (a template used, a new template) opens ready to write
	const startEditing = page.url.searchParams.get('edit') === '1';

	// the frame around it is in its space's colour
	const space = $derived(spaces.find((r) => r.space.id === me?.space)?.space ?? null);
	$effect(() => tint(space));
	onDestroy(() => tint(null));

	// full screen hides the frame
	$effect(() => {
		document.documentElement.dataset.fullscreen = view === 'full' && !other ? 'true' : 'false';
		return () => void (document.documentElement.dataset.fullscreen = 'false');
	});

	const candidates = $derived(
		notes
			.filter((n) => n.id !== id && n.type !== 'template' && !n.archived && n.title.toLowerCase().includes(query.trim().toLowerCase()))
			.slice(0, 50)
	);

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
	<div class="area {view}" style={spaceStyle(space)} style:--pane-bg={paletteOf(space).main}>
		<NotePane {id} {view} {startEditing} onview={setView} onback={back} onsideBySide={() => (pickerOpen = true)} />
	</div>
{/if}

<Dialog open={pickerOpen} label="Open a note side by side" onclose={() => (pickerOpen = false)} width={520}>
	<div class="picker">
		<h2>Side by side with…</h2>
		<label class="field"
			><Icon name="search" size={18} /><!-- svelte-ignore a11y_autofocus --><input
				bind:value={query}
				autofocus
				placeholder="A note's title"
				aria-label="Find a note"
			/></label
		>
		<ul>
			{#each candidates as n (n.id)}
				{@const sp = spaces.find((s) => s.space.id === n.space)?.space}
				<li>
					<button
						onclick={() => {
							pickerOpen = false;
							void goto(noteHref(id, { with: n.id }));
						}}
					>
						<span class="dot" style:background={paletteOf(sp).main}></span>{n.title}<span class="sub">{sp?.name ?? ''}</span>
					</button>
				</li>
			{/each}
		</ul>
	</div>
</Dialog>

<style>
	.area {
		flex: 1;
		min-height: 0;
		display: flex;
		justify-content: center;
		margin: 12px 12px 12px 0;
		border-radius: var(--radius-page);
		background: var(--frame-deep);
		padding: 28px;
		overflow: hidden;
	}
	.area.wide {
		padding: 0;
		background: var(--pane-bg);
	}
	.area.full {
		margin: 0;
		padding: 0;
		border-radius: 0;
		background: var(--pane-bg);
	}
	/* the note's own grey, around a wide or full-screen note in low colour */
	:global(:root[data-colour='low']) .area.wide,
	:global(:root[data-colour='low']) .area.full {
		background: var(--backdrop);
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
	.picker {
		padding: 22px 24px;
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	h2 {
		margin: 0;
		font-size: 21px;
	}
	.field {
		display: flex;
		align-items: center;
		gap: 10px;
		background: var(--chip);
		border-radius: 14px;
		padding: 0 14px;
		height: 46px;
		color: var(--muted);
	}
	.field input {
		flex: 1;
		border: 0;
		background: none;
		outline: none;
		font-size: 16px;
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		max-height: 50vh;
		overflow-y: auto;
	}
	li button {
		width: 100%;
		display: flex;
		align-items: center;
		gap: 10px;
		border: 0;
		background: none;
		padding: 10px 12px;
		border-radius: 12px;
		text-align: left;
		font-size: 15px;
	}
	li button:hover {
		background: var(--chip);
	}
	.dot {
		width: 10px;
		height: 10px;
		border-radius: 50%;
		flex: none;
	}
	.sub {
		margin-left: auto;
		color: var(--faint);
		font-size: 13px;
	}
	@media (max-width: 860px) {
		/* a page of its own, to the edges, as on Android */
		.area,
		.area.wide,
		.area.full {
			margin: 0;
			padding: 0;
			border-radius: 0;
			background: var(--pane-bg);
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
