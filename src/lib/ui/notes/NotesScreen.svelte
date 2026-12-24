<script lang="ts">
	import { tick, untrack, type Snippet } from 'svelte';
	import { goto } from '$app/navigation';
	import type { NoteId } from '$lib/data/ids';
	import { NO_NOTE_FILTERS, tagLabel } from '$lib/logic/notes/NoteFilters';
	import { notesSaid, noteWhenLabel } from '$lib/logic/pool/labels';
	import { placeHref, noteHref } from '$lib/ui/navigation';
	import Icon from '$lib/ui/components/Icon.svelte';
	import VirtualLines from '$lib/ui/components/VirtualLines.svelte';
	import { shell } from '$lib/ui/context';
	import { phone } from '$lib/ui/phone.svelte';
	import ListTop from '$lib/ui/pool/ListTop.svelte';
	import NoteRow from './NoteRow.svelte';

	/** Notes: what was written, the last first. An open note ([id]) is beside it, or on a phone in its place. */
	let { id, children }: { id: NoteId | null; children: Snippet } = $props();
	const { vm, notesList, openAdd } = shell();
	const list = notesList();

	const place = $derived(vm.place);
	const shown = $derived(!phone.current || id == null);
	const projects = $derived(vm.pool.tagsIn(place).filter((t) => t.key === place.tag || list.projects.has(t.key)));

	let filtersOpen = $state(false);
	// loaded the first time it opens, then kept
	let FiltersPanel = $state<typeof import('./NoteFiltersPanel.svelte').default | null>(null);
	$effect(() => {
		if (filtersOpen && !FiltersPanel) void import('./NoteFiltersPanel.svelte').then((m) => (FiltersPanel = m.default));
	});

	// another place, another list: from its top
	/** How tall the lines are. */
	const size = $derived.by(() => {
		const [title, note] = phone.current ? [49, 64] : [53, 60];
		return (l: { kind: 'title' | 'note' }) => (l.kind === 'title' ? title : note);
	});
	let drawn = $state<ReturnType<typeof VirtualLines>>();
	let before = untrack(() => place);
	$effect(() => {
		if (place === before) return;
		if (place.space !== before.space || place.tag !== before.tag) drawn?.toTop();
		before = place;
	});

	// a note left goes back to its row, where the keyboard goes on from
	let left: string | null = null;
	$effect(() => {
		const from = left;
		left = id;
		if (id != null || from == null || phone.current) return;
		void tick().then(() => {
			if (document.activeElement == null || document.activeElement === document.body) {
				document.querySelector<HTMLElement>(`[data-note="${CSS.escape(from)}"]`)?.focus({ preventScroll: true });
			}
		});
	});

	async function today() {
		const note = await list.todayNote();
		if (note) await goto(noteHref(note, { edit: '1' }));
	}

	/** The arrows go through the notes; Enter opens the one they are on, as any link. */
	function onkeydown(e: KeyboardEvent) {
		const el = e.target as HTMLElement;
		if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey || document.querySelector('dialog[open]')) return;
		if (el.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.closest('[data-note-page], [role="toolbar"]')) return;
		const step = { j: 1, ArrowDown: 1, k: -1, ArrowUp: -1 }[e.key];
		if (!step) return;
		const notes = list.lines.flatMap((l, i) => (l.kind === 'note' ? [{ key: l.key, i }] : []));
		if (notes.length === 0) return;
		e.preventDefault();
		const at = notes.findIndex((n) => n.key === (el.closest<HTMLElement>('[data-note]')?.dataset.note ?? id));
		const next = notes[Math.min(notes.length - 1, Math.max(0, at < 0 ? 0 : at + step))];
		drawn?.show(next.i);
		requestAnimationFrame(() => document.querySelector<HTMLElement>(`[data-note="${CSS.escape(next.key)}"]`)?.focus({ preventScroll: true }));
	}
</script>

<svelte:head>{#if id == null}<title>Notes · Pallino</title>{/if}</svelte:head>
<svelte:window {onkeydown} />

{#snippet empty()}
	{#if list.loaded}
		<div class="nothing-here">
			{#if list.filtering}
				<p>No note is like that here.</p>
				<button class="pill" onclick={() => list.clearFilters()}>Take the filters off</button>
			{:else}
				<p>Nothing here yet.</p>
				{#if !phone.current}<button class="pill" onclick={() => openAdd()}>Start a note</button>{/if}
			{/if}
		</div>
	{/if}
{/snippet}

<div class="page" class:beside={id != null}>
	{#if shown}
		<div class="column">
			<ListTop
				section="notes"
				said={notesSaid(list.here.length)}
				chipsLabel="Notes"
				filtering={list.filters !== NO_NOTE_FILTERS && list.filtering}
				onfilters={() => (filtersOpen = true)}
			>
				{#snippet chips()}
					<button class="pill today" onclick={() => void today()} title="The note of today, made if it isn’t there"><Icon name="edit" size={16} />Today</button>
					{#if list.filters.tag != null}
						<button class="pill" aria-pressed="true" onclick={() => (list.filters = { ...list.filters, tag: null })}>{tagLabel(list.filters.tag)}</button>
					{/if}
					{#if list.someToDo}
						{@const on = list.filters.content === 'Open'}
						<button class="pill" aria-pressed={on} onclick={() => (list.filters = { ...list.filters, content: on ? 'Any' : 'Open' })}>To do</button>
					{/if}
					{#if list.someDiary}<button class="pill" aria-pressed={list.diary} onclick={() => (list.diary = !list.diary)}>Diary</button>{/if}
					{#each projects as t (t.key)}
						{@const on = t.key === place.tag}
						<a class="pill" class:on aria-current={on ? 'true' : undefined} href={placeHref('notes', { space: place.space, tag: on ? null : t.key })}>#{t.slug}</a>
					{/each}
				{/snippet}
			</ListTop>
			<VirtualLines
				bind:this={drawn}
				lines={list.lines}
				{size}
				label="Notes"
				role="list"
				start={list.scroll}
				onscroll={(top) => (list.scroll = top)}
				{empty}
			>
				{#snippet row(l)}
					{#if l.kind === 'title'}
						<h2>{noteWhenLabel(l.when, vm.today)}<span aria-label={notesSaid(l.count)}>{l.count}</span></h2>
					{:else}
						{@const { note, projects } = l.listed}
						<div role="listitem">
							<NoteRow {note} space={vm.pool.space(note.space)} projects={place.tag == null ? projects : []} today={vm.today} selected={note.id === id} />
						</div>
					{/if}
				{/snippet}
			</VirtualLines>
		</div>
	{/if}
	{#if id != null}<div class="note" data-note-page>{@render children()}</div>{/if}
</div>

{#if FiltersPanel}<FiltersPanel open={filtersOpen} {list} onclose={() => (filtersOpen = false)} />{/if}

<style>
	.page {
		flex: 1;
		min-height: 0;
		display: flex;
	}
	.column {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.note {
		flex: 1;
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
	}
	@media (min-width: 861px) {
		.beside .column {
			flex: 0 0 clamp(270px, 28vw, 380px);
			--workspace-gutter: 16px;
			border-right: 1px solid var(--line);
		}
	}
	.today {
		border-radius: 11px;
		background: var(--accent);
		color: var(--on-accent);
		padding-left: 11px;
	}
	.today:hover {
		background: var(--accent);
		filter: brightness(1.12);
	}
	a.on {
		background: var(--accent);
		color: var(--on-accent);
		font-weight: 600;
	}
</style>
