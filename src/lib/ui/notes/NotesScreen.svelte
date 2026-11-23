<script lang="ts">
	import { onDestroy, tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { NOTE_CONTENT_LABELS, NO_TAG, type NoteContent } from '$lib/logic/notes/NoteFilters';
	import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Choices from '$lib/ui/components/Choices.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { kindParam, noteHref, scopeFrom, sectionHref, type NoteKind } from '$lib/ui/navigation';
	import { phone, titleGone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import NoteCard from './NoteCard.svelte';
	import type { NoteQuick } from './NotesViewModel.svelte';

	/** Notes, or one [kind] of them: lists and bookmarks are notes too, its tabs filter them. */
	let { kind }: { kind: NoteKind } = $props();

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
		templates: page.url.searchParams.get('templates') === '1',
		tag: page.url.searchParams.get('tag'),
		content: (page.url.searchParams.get('content') as NoteContent | null) ?? 'Any'
	});
	/** The list shown (kind, scope, filters): where it was scrolled to is kept under it. */
	let listKey = untrack(() => page.url.search);
	$effect(() => {
		vm.show(me, kind, scope, quick);
		listKey = page.url.search;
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
	const ANY_TAG = '\u0000';

	/** The checklist filter; "With unchecked items" is the header's button too, and one of the two says it. */
	function setContent(content: NoteContent) {
		const url = new URL(page.url);
		url.searchParams.delete('open');
		if (content === 'Any') url.searchParams.delete('content');
		else url.searchParams.set('content', content);
		void goto(url.pathname + url.search, { replaceState: true, keepFocus: true, noScroll: true });
	}

	// ---- a grid of cards, drawn a row at a time where it is seen ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	let width = $state(1000);
	// the scroller's width less its padding, 236 px a card at least, 14 between; on a phone two, as on Android
	const columns = $derived(phone.current ? Math.max(2, Math.floor((width - 32 + 10) / (220 + 10))) : Math.max(1, Math.floor((width - 56 + 14) / (236 + 14))));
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
	const ADD_MODE = { all: 'note', notes: 'note', lists: 'list', bookmarks: 'bookmark' } as const;
	const KINDS: { id: NoteKind; label: string; icon: string }[] = [
		{ id: 'all', label: 'All', icon: 'all' },
		{ id: 'notes', label: 'Notes', icon: 'notes' },
		{ id: 'lists', label: 'Lists', icon: 'lists' },
		{ id: 'bookmarks', label: 'Bookmarks', icon: 'bookmark' }
	];
	/** The kind, the archive and the templates' library keep themselves through the filters: the address has them all. */
	const keep = $derived({ kind: kindParam(kind), archived: quick.archived ? '1' : null, templates: quick.templates ? '1' : null });
	const filterCount = $derived(
		(quick.tag != null ? 1 : 0) +
			(quick.content !== 'Any' ? 1 : 0) +
			(quick.unpinned ? 1 : 0) +
			(quick.project != null ? 1 : 0) +
			// on a phone these two are in Filters only
			(phone.current ? (quick.pinned ? 1 : 0) + (quick.open ? 1 : 0) : 0)
	);
	const spaceProjects = $derived(s.space ? [...s.projects.values()].filter((p) => p.space === s.space!.id) : []);
	let menuOpen = $state(false);

	// ---- the header of a phone, its title going as the notes scroll ----
	let collapsed = $state(false);
	let scrolled = $state(false);
	function onscroll(e: Event) {
		const el = e.currentTarget as HTMLElement;
		scrollTop = el.scrollTop;
		collapsed = titleGone(el, collapsed);
		scrolled = el.scrollTop > 400;
	}

	/** A new template in the space shown (or the first one), opened to write it (AppViewModel.kt). */
	async function newTemplate() {
		const space = s.space ?? [...s.spaces.values()][0];
		if (!space) return;
		const made = await app.notes.add({ space: space.id, title: 'New template', body: '', pinned: false, projectId: scope.project, type: 'template', archived: false });
		void goto(noteHref(made.id, { edit: '1' }));
	}
</script>

<svelte:window
	onpointerdown={(e) => {
		if (menuOpen && !(e.target as HTMLElement).closest?.('.menu-wrap')) menuOpen = false;
	}}
/>

<PageHeader title={s.title} subtitle={s.loaded ? s.subtitle : ''} {collapsed}>
	{#snippet tabs()}
		{#if quick.templates}
			<Chip icon="plus" onclick={newTemplate}>New template</Chip>
		{:else}
			{#each KINDS as k (k.id)}
				<Chip
					icon={k.id === 'all' ? undefined : k.icon}
					pressed={kind === k.id}
					count={s.loaded ? s.kinds[k.id] : undefined}
					onclick={() => setParam('kind', kindParam(k.id))}>{k.label}</Chip
				>
			{/each}
		{/if}
	{/snippet}
	{#snippet actions()}
		{#if phone.current}
			<Chip round icon="filters" label={filterCount > 0 ? 'Filters (active)' : 'Filters'} badge={filterCount} onclick={() => (filtersOpen = true)} />
			{#if quick.templates || quick.archived}
				<Chip round icon="close" label={quick.templates ? 'Close templates' : 'Close the archive'} onclick={() => goto(sectionHref('notes', scope))} />
			{:else}
				<div class="menu-wrap">
					<Chip round icon="more" label="More: templates, archive, trash" onclick={() => (menuOpen = !menuOpen)} />
					{#if menuOpen}
						<div class="menu" role="menu">
							<a role="menuitem" href={sectionHref('notes', scope, { templates: '1' })} onclick={() => (menuOpen = false)}><Icon name="template" />Templates</a>
							<a role="menuitem" href={sectionHref('notes', scope, { archived: '1' })} onclick={() => (menuOpen = false)}><Icon name="archive" />Archive</a>
							<a role="menuitem" href="/trash"><Icon name="trash" />Trash</a>
						</div>
					{/if}
				</div>
			{/if}
		{:else}
			{#if !quick.templates}
				<Chip icon="pin" pressed={quick.pinned} onclick={() => flip('pinned', quick.pinned)}>Pinned</Chip>
				{#if kind !== 'bookmarks'}<Chip icon="listCheck" pressed={quick.open} onclick={() => flip('open', quick.open)}>With unchecked items</Chip>{/if}
			{/if}
			<Chip solid icon="filters" badge={filterCount} onclick={() => (filtersOpen = true)}>Filters</Chip>
		{/if}
	{/snippet}
	{#snippet rows()}
		{#if phone.current && (spaceProjects.length > 0 || s.tags.length > 0)}
			<div class="more scroll-row" role="group" aria-label="Projects and tags">
				{#if spaceProjects.length > 0}
					<Chip small pressed={scope.project == null} onclick={() => goto(sectionHref('notes', { space: scope.space, project: null }, keep))}>All projects</Chip>
					{#each spaceProjects as p (p.id)}
						<Chip small pressed={scope.project === p.id} onclick={() => goto(sectionHref('notes', { space: scope.space, project: p.id }, keep))}>{p.name}</Chip>
					{/each}
				{/if}
				{#each s.tags as t (t)}
					<Chip small solid pressed={quick.tag === t} onclick={() => setParam('tag', quick.tag === t ? null : t)}><b>#{t}</b></Chip>
				{/each}
			</div>
		{/if}
	{/snippet}
</PageHeader>

<div class="panel">
	<div class="scroller" bind:this={scrollEl} bind:clientWidth={width} {onscroll} data-ready={s.loaded ? 'true' : undefined}>
		{#if s.loaded && rows.length === 0}
			<div class="empty">
				<p>
					{quick.pinned || quick.unpinned || quick.project != null || quick.open || quick.tag || quick.content !== 'Any'
						? 'Nothing matches these filters.'
						: quick.templates
							? 'No templates here yet: make one with New template, or save a note as a template from its menu.'
							: quick.archived
								? 'Nothing archived. A note you archive waits here, out of the way.'
								: `No ${kind === 'all' ? 'notes' : kind} here yet.`}
				</p>
				{#if quick.templates}<button onclick={newTemplate}>New template</button>
				{:else if !quick.archived}<button onclick={() => openAdd(ADD_MODE[kind])}>Add one</button>{/if}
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
	<BackToTop
		shown={scrolled}
		onclick={() => {
			collapsed = false;
			scrollEl?.scrollTo({ top: 0, behavior: 'smooth' });
		}}
	/>
</div>

<Dialog open={filtersOpen} label="Filters" onclose={() => (filtersOpen = false)} width={540}>
	<div class="sheet" style={s.space ? `${spaceStyle(s.space)};--pick:var(--main);--on-pick:#fff` : undefined}>
		<header>
			<h2>Filters</h2>
			<button class="reset" onclick={() => goto(sectionHref('notes', scope, keep), { replaceState: true })}>Reset</button>
		</header>
		{#if !quick.templates}
			<Choices
				title="Pinned"
				value={quick.pinned ? '1' : quick.unpinned ? '0' : ''}
				choices={[
					{ value: '', label: 'Any' },
					{ value: '1', label: 'Pinned' },
					{ value: '0', label: 'Not pinned' }
				]}
				onpick={(v) => setParam('pinned', v || null)}
			/>
		{/if}
		{#if !scope.project}
			<Choices
				title="Project"
				value={quick.project === NO_PROJECT ? 'none' : ''}
				choices={[
					{ value: '', label: 'Any' },
					{ value: 'none', label: 'No project' },
					...[...s.projects.values()].filter((p) => !s.space || p.space === s.space.id).map((p) => ({ value: p.id as string, label: p.name }))
				]}
				onpick={(v) => {
					if (v === 'none') setParam('noProject', '1');
					else if (v === '') setParam('noProject', null);
					else void goto(sectionHref('notes', { space: s.projects.get(v)?.space ?? s.space?.id ?? null, project: v as never }, keep), { replaceState: true });
				}}
			/>
		{/if}
		{#if kind !== 'bookmarks' && !quick.templates}
			<Choices
				title="Checklist"
				value={quick.open ? 'Open' : quick.content}
				choices={Object.entries(NOTE_CONTENT_LABELS).map(([value, label]) => ({ value: value as NoteContent, label }))}
				onpick={(v) => setContent(v)}
			/>
		{/if}
		<Choices
			title="Tag"
			value={quick.tag ?? ANY_TAG}
			choices={[{ value: ANY_TAG, label: 'Any' }, { value: NO_TAG, label: 'No tags' }, ...s.tags.map((t) => ({ value: t, label: `#${t}` }))]}
			onpick={(v) => setParam('tag', v === ANY_TAG ? null : v)}
		/>
		<button class="primary" onclick={() => (filtersOpen = false)}>Done</button>
	</div>
</Dialog>

<style>
	.panel {
		flex-direction: column;
	}
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding: 24px 28px 32px;
		scrollbar-width: thin;
	}
	.more {
		padding: 10px 20px 0;
	}
	.menu-wrap {
		position: relative;
	}
	.menu {
		position: fixed;
		right: 16px;
		margin-top: 8px;
		z-index: 10;
		min-width: 210px;
		padding: 8px;
		border-radius: 18px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
	}
	.menu a {
		display: flex;
		align-items: center;
		gap: 14px;
		min-height: 48px;
		padding: 0 14px;
		border-radius: 12px;
		font-size: 16px;
		text-decoration: none;
	}
	.menu a:active {
		background: var(--chip);
	}
	.menu :global(.ico) {
		color: var(--muted);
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
		padding-bottom: 14px;
	}
	/* the cards of a row are as tall as its tallest: no holes between one row and the next */
	.grid {
		display: grid;
		gap: 14px;
		align-items: stretch;
	}
	h2 {
		margin: 12px 4px 0;
		font-size: 14px;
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
		gap: 18px;
	}
	.sheet header {
		display: flex;
		align-items: center;
		justify-content: space-between;
	}
	.sheet h2 {
		margin: 0;
		font-size: 22px;
		font-weight: 500;
	}
	.reset {
		height: 36px;
		padding: 0 12px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--ink);
		font-weight: 500;
	}
	.reset:hover {
		background: var(--chip);
	}
	.primary {
		height: 50px;
		border: 0;
		border-radius: 999px;
		background: var(--pick, var(--accent));
		color: var(--on-pick, var(--on-accent));
		font-size: 16px;
		font-weight: 500;
	}
	@media (max-width: 860px) {
		.scroller {
			padding: 20px 16px 88px;
			scrollbar-width: none;
		}
		.grid {
			gap: 10px;
		}
		.item {
			padding-bottom: 10px;
		}
		.sheet {
			padding: 4px 24px 24px;
		}
	}
</style>
