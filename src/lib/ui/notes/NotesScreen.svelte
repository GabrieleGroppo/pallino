<script lang="ts">
	import { onDestroy, onMount, tick, untrack } from 'svelte';
	import { goto, pushState, replaceState } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { sameFilters, suggestedName, type SavedNoteFilter } from '$lib/data/settings/SavedNoteFilters';
	import { NO_NOTE_FILTERS, NOTE_CONTENT_LABELS, NO_TAG, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
	import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Choices from '$lib/ui/components/Choices.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import { longPress, underHeld, type Hold } from '$lib/ui/components/longPress';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { kindParam, noteHref, notesOpenFull, scopeFrom, sectionHref, type NoteKind } from '$lib/ui/navigation';
	import { phone, titleGone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { importNoteFiles, NOTE_FILES } from './importNotes';
	import FilterNameDialog from './FilterNameDialog.svelte';
	import NoteCard from './NoteCard.svelte';
	import NoteRow from './NoteRow.svelte';
	import type { NoteQuick } from './NotesViewModel.svelte';
	import SavedFilters from './SavedFilters.svelte';

	/** Notes, or one [kind] of them: lists and bookmarks are notes too, its tabs filter them. */
	let { kind }: { kind: NoteKind } = $props();

	// the frame keeps the list's view model: coming back from a note finds the cards worked out, and the scroll
	const { app, vm: shellVm, notesList, openAdd, toast } = shell();
	const vm = notesList();
	/** This screen, to the model: another list screen may come before this one has gone. */
	const me = {};

	// the same words again (a note closed over the list gives the page the same address) aren't another list
	const search = $derived(page.url.search);
	const searchParams = $derived(new URLSearchParams(search));
	const scope = $derived(scopeFrom({ searchParams }));
	const quick = $derived<NoteQuick>({
		pinned: searchParams.get('pinned') === '1',
		unpinned: searchParams.get('pinned') === '0',
		project: searchParams.get('noProject') === '1' ? NO_PROJECT : null,
		open: searchParams.get('open') === '1',
		archived: searchParams.get('archived') === '1',
		templates: searchParams.get('templates') === '1',
		tag: searchParams.get('tag'),
		content: (searchParams.get('content') as NoteContent | null) ?? 'Any'
	});
	/** The list shown (kind, scope, filters): where it was scrolled to is kept under it. */
	let listKey = untrack(() => search);
	$effect(() => {
		// a note over it that has the whole page: nobody sees the list, it waits as when another page is shown
		if (covered) vm.hide(me);
		else vm.show(me, kind, scope, quick);
		listKey = search;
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

	// ---- the filters kept: Notes' own, the archive and the templates have none ----
	const keeps = $derived(!quick.templates && !quick.archived);
	const KIND_PARAM: Record<NoteFilters['kind'], string | null> = { Any: null, Text: 'notes', Lists: 'lists', Bookmarks: 'bookmarks' };

	/** Shows what [f] lets through, in the space and the project shown. */
	function applyFilters(f: NoteFilters) {
		const url = new URL(page.url);
		const put = (key: string, value: string | null) => (value == null ? url.searchParams.delete(key) : url.searchParams.set(key, value));
		put('kind', KIND_PARAM[f.kind]);
		put('pinned', f.pin === 'Any' ? null : f.pin === 'Pinned' ? '1' : '0');
		put('tag', f.tag);
		// "With unchecked items" is the header's button too
		put('open', f.content === 'Open' ? '1' : null);
		put('content', f.content === 'Any' || f.content === 'Open' ? null : f.content);
		void goto(url.pathname + url.search, { replaceState: true, keepFocus: true, noScroll: true });
	}
	// what is kept isn't the project: with nothing else chosen there is nothing to keep, and one kept isn't kept again
	const canKeep = $derived(keeps && s.applied == null && !sameFilters(s.filters, NO_NOTE_FILTERS));
	/** A filter being named: kept from what is applied, or one of those kept renamed. */
	let naming = $state.raw<'new' | SavedNoteFilter | null>(null);

	async function nameFilter(name: string) {
		const of = naming;
		naming = null;
		if (of === 'new') {
			filtersOpen = false;
			await vm.saveFilter(name);
			toast(`“${name}” kept`);
		} else if (of) await vm.renameFilter(of.id, name);
	}

	async function deleteFilter(f: SavedNoteFilter) {
		const undo = await vm.deleteFilter(f.id);
		if (undo) toast(`“${f.name}” deleted`, undo);
	}

	// ---- a note over the list, on the computer: in the quick view, or with the whole page ----
	/** In the history's state: the list stays the page, the browser's Back closes the note. */
	const over = $derived(phone.current ? null : (page.state.note ?? null));
	// in the view the last note was left in, unless the history says which (its switch: NotePane)
	const covered = $derived(over != null && (over.full ?? notesOpenFull()));
	const overId = $derived(over?.id ?? null);
	/**
	 * The note of the quick view, kept while the view goes: its parts read it one last time on their way out, after a
	 * window made as narrow as a phone has taken [over] away (Firefox: they did, and the page stopped).
	 */
	let lastOverId: NoteId | null = null;
	const shownId = $derived.by(() => (overId ? (lastOverId = overId) : lastOverId));
	// a window made as narrow as a phone: there a note is a page of its own
	$effect(() => {
		if (phone.current && page.state.note) void goto(noteHref(page.state.note.id), { replaceState: true });
	});

	function openNote(id: NoteId) {
		pushState(noteHref(id), { note: { id, below: true } });
	}
	function setFull(full: boolean) {
		if (over) replaceState(noteHref(over.id), { note: { id: over.id, full, below: over.below } });
	}
	/** A step back is on its way: asked twice, it would leave the list too. */
	let closing = false;
	function closeNote() {
		if (!over || closing) return;
		if (!over.below) return replaceState(page.url, {});
		closing = true;
		history.back();
	}
	// closed, its card has the keyboard again
	let opened: NoteId | null = null;
	$effect(() => {
		const id = overId;
		closing = false;
		const was = opened;
		opened = id;
		if (id || !was) return;
		void tick().then(() => {
			if (document.activeElement === document.body) scrollEl?.querySelector<HTMLElement>(`[data-note="${CSS.escape(was)}"]`)?.focus({ preventScroll: true });
		});
	});

	/** Its title is the tab's, and its space's colour is around it. */
	let headers = $state.raw<NoteHeader[]>([]);
	$effect(() => {
		if (overId) return app.notes.observeNoteHeaders().subscribe((v) => (headers = v));
	});
	const overNote = $derived(overId ? headers.find((n) => n.id === overId) : undefined);

	// its code comes apart from the list's, when the list is at rest: before the first click, usually
	let QuickView = $state.raw<typeof import('./NoteQuickView.svelte').default | null>(null);
	const loadQuickView = () =>
		import('./NoteQuickView.svelte').then(
			(m) => (QuickView = m.default),
			() => {
				// not here (a new version, no network): its page, from the server
				if (over) location.reload();
			}
		);
	$effect(() => {
		if (overId && !QuickView) void loadQuickView();
	});
	onMount(() => {
		if (phone.current) return;
		const timer = setTimeout(() => void loadQuickView(), 1500);
		return () => clearTimeout(timer);
	});

	// ---- a grid of cards, drawn a row at a time where it is seen ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	let width = $state(1000);
	/** One note per row (⋯ → Show as list, kept in the settings as on the phone): for the archive and the templates too. */
	const asList = $derived(shellVm.uiState.settings.notesLayout === 'list');
	function setLayout(list: boolean) {
		void app.settings.update((x) => ({ ...x, notesLayout: list ? 'list' : 'grid' }));
	}
	// the scroller's width less its padding, 236 px a card at least, 14 between; on a phone two, as on Android
	const columns = $derived(
		asList ? 1 : phone.current ? Math.max(2, Math.floor((width - 32 + 10) / (220 + 10))) : Math.max(1, Math.floor((width - 56 + 14) / (236 + 14)))
	);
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

	// ---- the right click: what can be done to a note, without opening it ----
	let menu = $state.raw<ContextMenuState | null>(null);
	/** The note the menu is of: its card is marked while the menu is open, so that it is clear which one it is. */
	let menuOf = $state.raw<NoteId | null>(null);
	const armed = $derived(menu ? menuOf : null);
	let confirmDelete = $state.raw<NoteHeader | null>(null);

	function onContextMenu(e: MouseEvent) {
		const at = menuTarget(e, '[data-note]');
		if (at && openMenu(at)) e.preventDefault();
	}

	/** The menu of a note's card ([at]: a right click, or a long press on a phone); false for none. */
	function openMenu(at: Hold): boolean {
		// its card by its row in the grid, not looked for among every note
		const row = rows[Number(at.el.closest<HTMLElement>('[data-index]')?.dataset.index)];
		const n = row?.kind === 'cards' ? row.notes.find((x) => x.id === at.el.dataset.note) : undefined;
		if (!n) return false;
		// over the list on the computer; a page of its own on a phone, as a tap opens it
		const over = (edit: boolean) =>
			phone.current ? goto(noteHref(n.id, edit ? { edit: '1' } : {})) : pushState(noteHref(n.id), { note: { id: n.id, below: true, edit } });
		menuOf = n.id;
		menu = {
			x: at.x,
			y: at.y,
			label: n.title,
			style: spaceStyle(s.spaces.get(n.space)),
			items: [
				{ label: 'Open', icon: 'noteDoc', onclick: () => over(false) },
				{ label: 'Edit', icon: 'edit', onclick: () => over(true) },
				...(phone.current ? [] : [{ label: 'Open in a new tab', icon: 'expand', onclick: () => void window.open(noteHref(n.id), '_blank') }]),
				{ kind: 'rule' },
				...(n.type === 'template'
					? [
							{
								label: 'Use this template',
								icon: 'copy',
								onclick: async () => {
									const made = await app.notes.useTemplate(n.id);
									if (made) void goto(noteHref(made.id, { edit: '1' }));
								}
							}
						]
					: [
							{ label: n.pinned ? 'Unpin' : 'Pin', icon: 'pin', onclick: () => void vm.togglePin(n) },
							{
								label: n.archived ? 'Unarchive' : 'Archive',
								icon: 'archive',
								onclick: () => {
									void app.notes.archive(n.id, !n.archived);
									toast(n.archived ? 'Back from the archive' : 'Archived', () => app.notes.archive(n.id, n.archived));
								}
							},
							{
								label: 'Save as template',
								icon: 'template',
								onclick: async () => {
									const t = await app.notes.saveAsTemplate(n.id);
									if (t) toast('Template saved', () => void goto(noteHref(t.id)), 'Open');
								}
							}
						]),
				{ kind: 'rule' },
				{ label: 'Delete', icon: 'trash', danger: true, onclick: () => (confirmDelete = n) }
			]
		};
		return true;
	}

	/** As on a note's page, deleting asks first: it goes to the trash, and Undo brings it back. */
	async function deleteNote(n: NoteHeader) {
		const entry = await app.notes.delete(n.id);
		if (entry != null) toast(`Deleted “${n.title}”`, async () => void (await app.trash.restore(entry)));
	}

	let filtersOpen = $state(false);
	/** The sheet was opened to keep a filter (the + of those kept): keeping it is its main button. */
	let creating = $state(false);
	function openFilters(making: boolean) {
		creating = making;
		filtersOpen = true;
	}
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
			(quick.project != null && !scope.inbox ? 1 : 0) +
			// on a phone these two are in Filters only
			(phone.current ? (quick.pinned ? 1 : 0) + (quick.open ? 1 : 0) : 0)
	);

	// ---- the header of a phone, its title going as the notes scroll ----
	let collapsed = $state(false);
	let scrolled = $state(false);
	function onscroll(e: Event) {
		const el = e.currentTarget as HTMLElement;
		scrollTop = el.scrollTop;
		collapsed = titleGone(el, collapsed);
		scrolled = el.scrollTop > 400;
	}

	// ---- the header's ⋯: what is brought here; on a phone the sidebar's Library too ----
	let importInput = $state<HTMLInputElement>();
	async function importFiles(files: File[]) {
		// of all spaces together, the one Add writes to
		const space = s.space ?? s.spaces.get(shellVm.uiState.settings.currentSpace ?? '') ?? [...s.spaces.values()][0];
		if (files.length === 0 || !space) return;
		try {
			toast(`Imported ${await importNoteFiles(app, files, space.id)} into ${space.name}`);
		} catch (e) {
			toast(`Import didn't work: ${e instanceof Error ? e.message : e}`);
		}
	}
	const more = $derived([
		{ label: 'Import', icon: 'upload', onclick: () => importInput?.click() },
		...(phone.current ? [{ label: asList ? 'Show as grid' : 'Show as list', icon: asList ? 'grid' : 'rows', onclick: () => setLayout(!asList) }] : []),
		...(phone.current
			? [
					{ label: 'Templates', icon: 'template', href: sectionHref('notes', scope, { templates: '1' }) },
					{ label: 'Archive', icon: 'archive', href: sectionHref('notes', scope, { archived: '1' }) },
					{ label: 'Trash', icon: 'trash', href: '/trash' }
				]
			: [])
	]);

	/** A new template in the space shown (or the first one), opened to write it (AppViewModel.kt). */
	async function newTemplate() {
		const space = s.space ?? [...s.spaces.values()][0];
		if (!space) return;
		const made = await app.notes.add({ space: space.id, title: 'New template', body: '', pinned: false, projectId: scope.project, type: 'template', archived: false });
		void goto(noteHref(made.id, { edit: '1' }));
	}
</script>

<svelte:head><title>{overNote?.title ?? (kind === 'lists' ? 'Lists' : kind === 'bookmarks' ? 'Bookmarks' : 'Notes')} · Pallino</title></svelte:head>

{#snippet savedFilters()}
	<SavedFilters
		saved={s.saved}
		applied={s.applied}
		onpick={(f) => applyFilters(f.id === s.applied?.id ? NO_NOTE_FILTERS : f.filters)}
		onrename={(f) => (naming = f)}
		ondelete={deleteFilter}
		onnew={() => openFilters(true)}
	/>
{/snippet}

<input
	bind:this={importInput}
	type="file"
	accept={NOTE_FILES}
	multiple
	hidden
	onchange={(e) => {
		const files = [...(e.currentTarget.files ?? [])];
		e.currentTarget.value = '';
		void importFiles(files);
	}}
/>

<div class="list" class:covered inert={over != null}>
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
				{#if keeps && !phone.current}<span class="sep"></span>{@render savedFilters()}{/if}
			{/if}
		{/snippet}
		{#snippet actions()}
			{#if phone.current}
				<Chip round icon="filters" label={filterCount > 0 ? 'Filters (active)' : 'Filters'} badge={filterCount} onclick={() => openFilters(false)} />
				{#if quick.templates || quick.archived}
					<Chip round icon="close" label={quick.templates ? 'Close templates' : 'Close the archive'} onclick={() => goto(sectionHref('notes', scope))} />
				{:else}
					<MoreMenu items={more} />
				{/if}
			{:else}
				{#if !quick.templates}
					<Chip icon="pin" pressed={quick.pinned} onclick={() => flip('pinned', quick.pinned)}>Pinned</Chip>
					{#if kind !== 'bookmarks'}<Chip icon="listCheck" pressed={quick.open} onclick={() => flip('open', quick.open)}>With unchecked items</Chip>{/if}
				{/if}
				<div class="views" role="group" aria-label="Show notes as">
					<button aria-pressed={!asList} title="As cards" onclick={() => setLayout(false)}><Icon name="grid" size={18} />Grid</button>
					<button aria-pressed={asList} title="One note per row" onclick={() => setLayout(true)}><Icon name="rows" size={18} />List</button>
				</div>
				<Chip solid icon="filters" badge={filterCount} onclick={() => openFilters(false)}>Filters</Chip>
				<!-- a note over the list has a menu of its own, More -->
				{#if keeps}<MoreMenu label="Notes menu" items={more} />{/if}
			{/if}
		{/snippet}
		{#snippet rows()}
			{#if phone.current && keeps}
				<div class="more scroll-row">{@render savedFilters()}</div>
			{:else if phone.current && s.tags.length > 0}
				<div class="more scroll-row" role="group" aria-label="Tags">
					{#each s.tags as t (t)}
						<Chip small solid pressed={quick.tag === t} onclick={() => setParam('tag', quick.tag === t ? null : t)}><b>#{t}</b></Chip>
					{/each}
				</div>
			{/if}
		{/snippet}
	</PageHeader>

	<div class="panel">
		<!-- svelte-ignore a11y_no_static_element_interactions (the right click is the cards' own menu, which the keyboard has on the card's page) -->
		<div class="scroller" bind:this={scrollEl} bind:clientWidth={width} {onscroll} oncontextmenu={onContextMenu} use:longPress={{ selector: '[data-note]', onpress: (at) => void openMenu(underHeld(at)) }} data-ready={s.loaded ? 'true' : undefined}>
			{#if s.loaded && rows.length === 0}
				<div class="empty">
					<p>
						{quick.pinned || quick.unpinned || (quick.project != null && !scope.inbox) || quick.open || quick.tag || quick.content !== 'Any'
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
						<div class="item" class:tight={asList && row.kind === 'cards'} class:listed={asList} data-index={item.index} use:measure style:transform={`translateY(${item.start}px)`}>
							{#if row.kind === 'header'}
								<h2 class:first={row.first}>{row.label}</h2>
							{:else}
								{#if asList}
									{@const n = row.notes[0]}
									<div class="rows">
										<NoteRow
											note={n}
											space={s.spaces.get(n.space)}
											project={n.projectId ? s.projects.get(n.projectId) : undefined}
											showSpace={scope.space == null}
											armed={n.id === armed}
											onopen={phone.current ? undefined : openNote}
										/>
									</div>
								{:else}
								<div class="grid" style:grid-template-columns={`repeat(${columns}, minmax(0, 1fr))`}>
									{#each row.notes as n (n.id)}
										<NoteCard
											note={n}
											space={s.spaces.get(n.space)}
											project={n.projectId ? s.projects.get(n.projectId) : undefined}
											showSpace={scope.space == null}
											armed={n.id === armed}
											onopen={phone.current ? undefined : openNote}
										/>
									{/each}
								</div>
								{/if}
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
</div>

<ContextMenu {menu} onclose={() => (menu = null)} />

{#if confirmDelete}
	{@const n = confirmDelete}
	<!-- the dialog clears confirmDelete before it acts: the note is bound to its answer here -->
	<ConfirmDialog
		open
		title="Delete this note?"
		message={`“${n.title}” goes to the trash for 30 days.`}
		choices={[{ label: 'Delete', danger: true, action: deleteNote.bind(null, n) }]}
		onclose={() => (confirmDelete = null)}
	/>
{/if}

{#if over && QuickView && shownId}
	{#key shownId}
		<QuickView
			id={shownId}
			space={overNote ? (s.spaces.get(overNote.space) ?? null) : null}
			full={covered}
			startEditing={over?.edit}
			onfull={setFull}
			onclose={closeNote}
		/>
	{/key}
{/if}

<Dialog open={filtersOpen} label={creating ? 'New filter' : 'Filters'} onclose={() => (filtersOpen = false)} width={540}>
	<div class="sheet" style={s.space ? `${spaceStyle(s.space)};--pick:var(--main);--on-pick:#fff` : undefined}>
		<header>
			<h2>{creating ? 'New filter' : 'Filters'}</h2>
			<button class="reset" onclick={() => goto(sectionHref('notes', scope, keep), { replaceState: true })}>Reset</button>
		</header>
		{#if !quick.templates}
			<Choices title="Type" value={kind} choices={KINDS.map((k) => ({ value: k.id, label: k.id === 'all' ? 'Any' : k.label }))} onpick={(v) => setParam('kind', kindParam(v))} />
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
		<!-- a filter being made isn't of one project -->
		{#if !scope.project && !creating}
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
		<div class="foot">
			{#if creating}
				<button class="keep" onclick={() => (filtersOpen = false)}>Done</button>
				<button class="primary" disabled={!canKeep} onclick={() => (naming = 'new')}>Save filter</button>
			{:else}
				{#if canKeep}<button class="keep" onclick={() => (naming = 'new')}>Save filter</button>{/if}
				<button class="primary" onclick={() => (filtersOpen = false)}>Done</button>
			{/if}
		</div>
	</div>
</Dialog>

{#if naming}
	{@const renamed = naming === 'new' ? null : naming}
	<FilterNameDialog
		title={renamed ? 'Rename filter' : 'Save filter'}
		name={renamed?.name ?? suggestedName(s.filters)}
		taken={s.savedNames.filter((n) => n !== renamed?.name)}
		replaces={!renamed}
		onsave={nameFilter}
		onclose={() => (naming = null)}
	/>
{/if}

<style>
	/* the header and the page are the frame's: this is only what a note over them keeps the keyboard from */
	.list {
		display: contents;
	}
	.list.covered {
		visibility: hidden;
	}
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
	/* one note per row: across the page, not wider than reads well */
	.rows {
		display: flex;
		flex-direction: column;
		max-width: 920px;
		margin: 0 auto;
	}
	.item.tight {
		padding-bottom: 8px;
	}
	/* Pinned and Others over the rows, where they start */
	.listed h2 {
		max-width: 920px;
		margin-left: auto;
		margin-right: auto;
		padding-left: 4px;
	}
	/* the views of the header (Grid, List), as Tasks' List and Board */
	.views {
		height: 36px;
		padding: 2px;
		border-radius: 999px;
		border: 1px solid var(--frame-outline);
		display: flex;
		gap: 2px;
	}
	.views button {
		height: 30px;
		padding: 0 13px 0 10px;
		border: 0;
		border-radius: 999px;
		background: transparent;
		color: var(--frame-title);
		font-size: 14px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.views button:hover {
		background: var(--frame-hover);
	}
	.views button[aria-pressed='true'] {
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-weight: 700;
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
	.sep {
		width: 1px;
		align-self: stretch;
		margin: 6px 4px;
		flex: none;
		background: color-mix(in srgb, var(--frame-outline) 50%, transparent);
	}
	.foot {
		display: flex;
		gap: 10px;
	}
	.foot button {
		flex: 1;
	}
	.keep {
		height: 50px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		color: var(--text);
		font-size: 16px;
		font-weight: 500;
	}
	.foot button:disabled {
		opacity: 0.45;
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
