<script lang="ts">
	import { onDestroy, tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { NOTE_CONTENT_LABELS, NO_TAG, type NoteContent } from '$lib/logic/notes/NoteFilters';
	import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, scopeFrom, sectionHref, type Section } from '$lib/ui/navigation';
	import NoteCard from './NoteCard.svelte';
	import type { NoteQuick } from './NotesViewModel.svelte';

	let { section }: { section: Exclude<Section, 'tasks'> } = $props();

	// the frame keeps the list's view model: coming back from a note finds the cards worked out, and the scroll
	const { app, notesList, openAdd } = shell();
	const vm = notesList();
	/** This screen, to the model: another list screen may come before this one has gone. */
	const me = {};

	const scope = $derived(scopeFrom(page.url));
	const quick = $derived<NoteQuick>({
		pinned: page.url.searchParams.get('pinned') === '1',
		unpinned: page.url.searchParams.get('pinned') === '0',
		project: page.url.searchParams.get('noProject') === '1' ? NO_PROJECT : null,
		open: page.url.searchParams.get('open') === '1',
		archived: page.url.searchParams.get('archived') === '1',
		templates: section === 'notes' && page.url.searchParams.get('templates') === '1',
		tag: page.url.searchParams.get('tag'),
		content: (page.url.searchParams.get('content') as NoteContent | null) ?? 'Any'
	});
	/** The list shown (section, scope, filters): where it was scrolled to is kept under it. */
	let listKey = untrack(() => `${section}${page.url.search}`);
	$effect(() => {
		vm.show(me, section, scope, quick);
		listKey = `${section}${page.url.search}`;
	});
	onDestroy(() => vm.hide(me));
	const s = $derived(vm.uiState);

	function setParam(key: string, value: string | null) {
		const url = new URL(page.url);
		if (value == null) url.searchParams.delete(key);
		else url.searchParams.set(key, value);
		void goto(url.pathname + url.search, { replaceState: true, keepFocus: true, noScroll: true });
	}
	const flip = (key: string, on: boolean) => setParam(key, on ? null : '1');

	// ---- a grid of cards, drawn a row at a time where it is seen ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	let width = $state(1000);
	// the scroller's width less its padding, 240 px a card at least, 16 between
	const columns = $derived(Math.max(1, Math.floor((width - (width > 860 ? 80 : 24) + 16) / (240 + 16))));
	type GridRow = { kind: 'header'; key: string; label: string; first: boolean } | { kind: 'cards'; key: string; notes: NoteHeader[] };
	const rows = $derived.by<GridRow[]>(() => {
		const out: GridRow[] = [];
		const add = (label: string | null, list: NoteHeader[]) => {
			if (list.length === 0) return;
			if (label) out.push({ kind: 'header', key: `h-${label}`, label, first: out.length === 0 });
			for (let i = 0; i < list.length; i += columns) out.push({ kind: 'cards', key: `${label}-${list[i].id}`, notes: list.slice(i, i + columns) });
		};
		const both = s.pinned.length > 0 && s.others.length > 0;
		add(s.pinned.length > 0 ? 'Pinned' : null, s.pinned);
		add(both ? 'Others' : null, s.others);
		return out;
	});
	// the way back to this list (same section, scope and filters) finds it where it was, rows measured as they were
	let restore = untrack(() => (vm.scroll?.key === listKey ? vm.scroll : null));
	let scrollTop = 0;
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scrollEl,
		estimateSize: () => 220,
		overscan: 4,
		initialMeasurementsCache: (restore?.measurements ?? []) as never,
		// the rows drawn first are the ones where the list was: not the top ones, then those
		initialOffset: restore?.offset ?? 0
	});
	$effect(() => {
		const r = rows;
		// setOptions updates the virtualizer's store: read without tracking it, or this effect would run again forever
		untrack(() =>
			$virtualizer.setOptions({
			count: r.length,
			getItemKey: (i) => r[i]?.key ?? i,
			estimateSize: (i) => (r[i]?.kind === 'header' ? 40 : 220)
			})
		);
		if (restore && r.length > 0) {
			const offset = restore.offset;
			restore = null;
			// the scroller follows, once its rows are there; at the top there is nothing to move (nor a layout to force)
			if (offset > 0)
				void tick().then(() => {
					if (scrollEl) scrollEl.scrollTop = offset;
				});
		}
	});
	onDestroy(() => {
		vm.scroll = { key: listKey, offset: scrollTop, measurements: untrack(() => $virtualizer.measurementsCache) };
	});
	// measured together after each batch of rows, so the page is laid out once (measureLater)
	const measure = measureLater((node) => $virtualizer.measureElement(node as HTMLDivElement));

	let filtersOpen = $state(false);
	const ADD_MODE = { notes: 'note', lists: 'list', bookmarks: 'bookmark' } as const;
	/** The templates' library keeps itself through the filters: what they change is in the address with it. */
	const keep = $derived({ templates: quick.templates ? '1' : null });

	/** A new template in the space shown (or the first one), opened to write it (AppViewModel.kt). */
	async function newTemplate() {
		const space = s.space ?? [...s.spaces.values()][0];
		if (!space) return;
		const made = await app.notes.add({ space: space.id, title: 'New template', body: '', pinned: false, projectId: scope.project, type: 'template', archived: false });
		void goto(noteHref(made.id, { edit: '1' }));
	}
</script>

<PageHeader title={s.title} subtitle={s.loaded ? s.subtitle : ''}>
	{#snippet actions()}
		{#if quick.templates}
			<Chip icon="plus" onclick={newTemplate}>New template</Chip>
		{:else}
			<Chip icon="pin" pressed={quick.pinned} onclick={() => flip('pinned', quick.pinned)}>Pinned</Chip>
			{#if section !== 'bookmarks'}<Chip pressed={quick.open} onclick={() => flip('open', quick.open)}>With unchecked items</Chip>{/if}
			<Chip icon="archive" pressed={quick.archived} onclick={() => flip('archived', quick.archived)}>Archived</Chip>
		{/if}
		{#if section === 'notes'}<Chip icon="layers" pressed={quick.templates} onclick={() => goto(sectionHref('notes', scope, { templates: quick.templates ? null : '1' }))}>Templates</Chip>{/if}
		<Chip solid icon="filters" badge={(quick.tag != null ? 1 : 0) + (quick.content !== 'Any' ? 1 : 0) + (quick.unpinned ? 1 : 0) + (quick.project != null ? 1 : 0)} onclick={() => (filtersOpen = true)}>Filters</Chip>
	{/snippet}
</PageHeader>

<div class="panel">
	<div
		class="scroller"
		bind:this={scrollEl}
		bind:clientWidth={width}
		onscroll={(e) => (scrollTop = e.currentTarget.scrollTop)}
		data-ready={s.loaded ? 'true' : undefined}
	>
		{#if s.loaded && rows.length === 0}
			<div class="empty">
				<p>
					{quick.pinned || quick.unpinned || quick.project != null || quick.open || (quick.archived && !quick.templates) || quick.tag || quick.content !== 'Any'
						? 'Nothing matches these filters.'
						: quick.templates
							? 'No templates here yet: make one with New template, or save a note as a template from its menu.'
							: `No ${section} here yet.`}
				</p>
				{#if quick.templates}<button onclick={newTemplate}>New template</button>
				{:else if !quick.archived}<button onclick={() => openAdd(ADD_MODE[section])}>Add one</button>{/if}
			</div>
		{/if}
		<div class="sizer" style:height={`${$virtualizer.getTotalSize()}px`}>
			{#each $virtualizer.getVirtualItems() as item (item.key)}
				{@const row = rows[item.index]}
				{#if row}
					<div class="item" data-index={item.index} use:measure style:transform={`translateY(${item.start}px)`}>
						{#if row.kind === 'header'}
							<h2 class:first={row.first}>{row.label}</h2>
						{:else}
							<div class="grid" style:grid-template-columns={`repeat(${columns}, minmax(0, 1fr))`}>
								{#each row.notes as n (n.id)}
									<NoteCard
										note={n}
										space={s.spaces.get(n.space)}
										project={n.projectId ? s.projects.get(n.projectId) : undefined}
										showSpace={scope.space == null}
									/>
								{/each}
							</div>
						{/if}
					</div>
				{/if}
			{/each}
		</div>
	</div>
</div>

<Dialog open={filtersOpen} label="Filters" onclose={() => (filtersOpen = false)} width={460}>
	<div class="sheet">
		<h2>Filters</h2>
		{#if !quick.templates}<label
			>Pinned<select
				value={quick.pinned ? '1' : quick.unpinned ? '0' : ''}
				onchange={(e) => setParam('pinned', e.currentTarget.value || null)}
			>
				<option value="">Any</option>
				<option value="1">Pinned</option>
				<option value="0">Not pinned</option>
			</select></label
		>{/if}
		{#if !scope.project}
			<label
				>Project<select
					value={quick.project === NO_PROJECT ? 'none' : ''}
					onchange={(e) => {
						const v = e.currentTarget.value;
						if (v === 'none') setParam('noProject', '1');
						else if (v === '') setParam('noProject', null);
						else void goto(sectionHref(section, { space: s.space?.id ?? null, project: v as never }, keep), { replaceState: true });
					}}
				>
					<option value="">Any</option>
					<option value="none">No project</option>
					{#each [...s.projects.values()].filter((p) => !s.space || p.space === s.space.id) as p (p.id)}<option value={p.id}>{p.name}</option>{/each}
				</select></label
			>
		{/if}
		<label
			>Tag<select value={quick.tag ?? '\u0000'} onchange={(e) => setParam('tag', e.currentTarget.value === '\u0000' ? null : e.currentTarget.value)}>
				<option value={'\u0000'}>Any</option>
				<option value={NO_TAG}>No tags</option>
				{#each s.tags as t (t)}<option value={t}>#{t}</option>{/each}
			</select></label
		>
		{#if section !== 'bookmarks' && !quick.templates}
			<label
				>Checklist<select value={quick.content} onchange={(e) => setParam('content', e.currentTarget.value === 'Any' ? null : e.currentTarget.value)}>
					{#each Object.entries(NOTE_CONTENT_LABELS) as [k, label] (k)}<option value={k}>{label}</option>{/each}
				</select></label
			>
		{/if}
		<footer>
			<button class="ghost" onclick={() => goto(sectionHref(section, scope, keep), { replaceState: true })}>Reset</button>
			<button class="primary" onclick={() => (filtersOpen = false)}>Done</button>
		</footer>
	</div>
</Dialog>

<style>
	.panel {
		flex: 1;
		min-height: 0;
		background: var(--surface);
		border-radius: var(--radius-page) 0 0 0;
		display: flex;
		flex-direction: column;
	}
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding: 28px 40px 40px;
		scrollbar-width: thin;
	}
	.sizer {
		position: relative;
		width: 100%;
	}
	.item {
		position: absolute;
		top: 0;
		left: 0;
		width: 100%;
		padding-bottom: 16px;
	}
	.grid {
		display: grid;
		gap: 16px;
		align-items: start;
	}
	h2 {
		margin: 14px 0 0;
		font-size: 16px;
		font-weight: 700;
	}
	h2.first {
		margin-top: 0;
	}
	.empty {
		padding: 64px 24px;
		text-align: center;
		color: var(--muted);
		font-size: 16px;
	}
	.empty button {
		border: 0;
		background: var(--chip);
		border-radius: 999px;
		padding: 10px 18px;
	}
	.sheet {
		padding: 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	.sheet h2 {
		margin: 0;
		font-size: 22px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	select {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 9px 12px;
		font-size: 15px;
		color: var(--text);
	}
	footer {
		display: flex;
		justify-content: flex-end;
		gap: 10px;
	}
	footer button {
		height: 44px;
		padding: 0 22px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
	}
	.ghost {
		background: var(--chip);
	}
	.primary {
		background: var(--accent);
		color: var(--on-accent);
	}
	@media (max-width: 860px) {
		.scroller {
			padding: 20px 12px 32px;
		}
	}
</style>
