<script lang="ts">
	import { onDestroy, tick, untrack } from 'svelte';
	import { afterNavigate, goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { suggestedName, type SavedNoteFilter } from '$lib/data/settings/SavedNoteFilters';
	import { anyBesidesProject, NO_NOTE_FILTERS, NOTE_CONTENT_LABELS, NO_TAG, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
	import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Choices from '$lib/ui/components/Choices.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import { longPress, underHeld, type Hold } from '$lib/ui/components/longPress';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref, scopeFrom, sectionHref } from '$lib/ui/navigation';
	import { projectIconName } from '$lib/ui/projects/projectIcons';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { importNoteFiles, NOTE_FILES } from './importNotes';
	import FilterNameDialog from './FilterNameDialog.svelte';
	import NoteCard from './NoteCard.svelte';
	import NoteRow from './NoteRow.svelte';
	import { noteFolders, showNoteFolders } from './noteFolders.svelte';
	import type { NoteFolder, NoteQuick } from './NotesViewModel.svelte';
	import SavedFilters from './SavedFilters.svelte';

	// the frame keeps the list's view model: coming back from a note finds the cards worked out, and the scroll
	const { app, vm: shellVm, notesList, openAdd, toast } = shell();
	const vm = notesList();
	/** This screen, to the model: another list screen may come before this one has gone. */
	const me = {};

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
		content: (searchParams.get('content') as NoteContent | null) ?? 'Any',
		folders: noteFolders.shown
	});
	/** The list shown (scope, filters): where it was scrolled to is kept under it. */
	let listKey = untrack(() => search);
	$effect(() => {
		vm.show(me, scope, quick);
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
	const ANY_TAG = '\u0000';

	/** The checklist filter. */
	function setContent(content: NoteContent) {
		const url = new URL(page.url);
		url.searchParams.delete('open');
		if (content === 'Any') url.searchParams.delete('content');
		else url.searchParams.set('content', content);
		void goto(url.pathname + url.search, { replaceState: true, keepFocus: true, noScroll: true });
	}

	// ---- the filters kept: Notes' own, the archive and the templates have none ----
	const keeps = $derived(!quick.templates && !quick.archived);

	/** Shows what [f] lets through, in the space and the project shown. */
	function applyFilters(f: NoteFilters) {
		const url = new URL(page.url);
		const put = (key: string, value: string | null) => (value == null ? url.searchParams.delete(key) : url.searchParams.set(key, value));
		put('pinned', f.pin === 'Any' ? null : f.pin === 'Pinned' ? '1' : '0');
		put('tag', f.tag);
		put('open', null);
		put('content', f.content === 'Any' ? null : f.content);
		void goto(url.pathname + url.search, { replaceState: true, keepFocus: true, noScroll: true });
	}
	// what is kept isn't the project: with nothing else chosen there is nothing to keep, and one kept isn't kept again
	const canKeep = $derived(keeps && s.applied == null && anyBesidesProject(s.filters));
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

	function openNote(id: NoteId, edit = false) {
		void goto(noteHref(id, edit ? { edit: '1' } : {}), { state: { fromNotes: true } });
	}

	afterNavigate(({ from }) => {
		const id = from?.params?.id;
		if (!id || !from.url.pathname.startsWith('/note/')) return;
		void tick().then(() => {
			if (document.activeElement === document.body) scrollEl?.querySelector<HTMLElement>(`[data-note="${CSS.escape(id)}"]`)?.focus({ preventScroll: true });
		});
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
		// the folders are drawn in place of the notes
		if (s.folders) return out;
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
		menuOf = n.id;
		menu = {
			x: at.x,
			y: at.y,
			label: n.title,
			style: spaceStyle(s.spaces.get(n.space)),
			items: [
				{ label: 'Open', icon: 'noteDoc', onclick: () => openNote(n.id) },
				{ label: 'Edit', icon: 'edit', onclick: () => openNote(n.id, true) },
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
	function openFilters() {
		filtersOpen = true;
	}
	/** The archive and the templates' library keep themselves through the filters: the address has them all. */
	const keep = $derived({ archived: quick.archived ? '1' : null, templates: quick.templates ? '1' : null });
	const filterCount = $derived(
		(quick.tag != null ? 1 : 0) +
			(quick.content !== 'Any' || quick.open ? 1 : 0) +
			(quick.pinned || quick.unpinned ? 1 : 0) +
			(quick.project != null && !scope.inbox ? 1 : 0)
	);
	/** A space's notes of all its projects, nothing filtered: they can be shown as folders, or all together. */
	const canFold = $derived(scope.space != null && scope.project == null && !scope.inbox && keeps && filterCount === 0);
	const folderHref = (f: NoteFolder) => sectionHref('notes', { space: scope.space, project: f.project?.id ?? null, inbox: f.project == null });

	let scrolled = $state(false);
	function onscroll(e: Event) {
		scrollTop = (e.currentTarget as HTMLElement).scrollTop;
		scrolled = scrollTop > 400;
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
		...(keeps ? [{ label: 'Import', icon: 'upload', onclick: () => importInput?.click() }] : []),
		// a space's notes of all its projects: as folders, or all of them together
		...(canFold
			? [
					noteFolders.shown
						? { label: 'Show all notes', icon: 'notes', onclick: () => showNoteFolders(false) }
						: { label: 'Show as folders', icon: 'folder', onclick: () => showNoteFolders(true) }
				]
			: []),
		...(s.folders ? [] : [{ label: asList ? 'Show as grid' : 'Show as list', icon: asList ? 'grid' : 'rows', onclick: () => setLayout(!asList) }]),
		...(phone.current && keeps
			? [
					{ label: 'Templates', icon: 'template', href: sectionHref('notes', scope, { templates: '1' }) },
					{ label: 'Archive', icon: 'archive', href: sectionHref('notes', scope, { archived: '1' }) }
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

<svelte:head><title>Notes · Pallino</title></svelte:head>

{#snippet savedFilters()}
	<SavedFilters
		saved={s.saved}
		applied={s.applied}
		onpick={(f) => applyFilters(f.id === s.applied?.id ? NO_NOTE_FILTERS : f.filters)}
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

<div class="list">
	<PageHeader title={s.title} subtitle={s.loaded ? s.subtitle : ''} more={phone.current && !quick.templates && !quick.archived ? more : []}>
		{#snippet tabs()}
			{#if quick.templates}
				<Chip icon="plus" onclick={newTemplate}>New template</Chip>
			{:else}
				{#if keeps && !phone.current}{@render savedFilters()}{/if}
			{/if}
		{/snippet}
		{#snippet actions()}
			{#if phone.current}
				<Chip round icon="filters" label={filterCount > 0 ? 'Filters (active)' : 'Filters'} badge={filterCount} onclick={openFilters} />
				{#if quick.templates || quick.archived}
					<Chip round icon="close" label={quick.templates ? 'Close templates' : 'Close the archive'} onclick={() => goto(sectionHref('notes', scope))} />
				{/if}
			{:else}
				<Chip solid icon="filters" badge={filterCount} onclick={openFilters}>Filters</Chip>
				<MoreMenu label="Notes menu" items={more} />
			{/if}
		{/snippet}
		{#snippet rows()}
			{#if phone.current && keeps && s.saved.length > 0}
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
			{#if s.folders}
				<div class="folders" style={spaceStyle(s.space)}>
					{#each s.folders as f (f.key)}
						<a class="folder" href={folderHref(f)} data-folder={f.key}>
							<span class="folder-icon"><Icon name={f.project ? projectIconName(f.project.icon) : 'inbox'} size={22} /></span>
							<span class="folder-name">{f.name}</span>
							<span class="folder-count">{f.count === 0 ? 'Empty' : `${f.count} ${f.count === 1 ? 'note' : 'notes'}`}</span>
							{#if f.titles.length > 0}
								<ul class="folder-titles">
									{#each f.titles as t, i (i)}<li>{t}</li>{/each}
								</ul>
							{/if}
						</a>
					{/each}
				</div>
			{:else if s.loaded && rows.length === 0}
				<div class="empty">
					<p>
						{quick.pinned || quick.unpinned || (quick.project != null && !scope.inbox) || quick.open || quick.tag || quick.content !== 'Any'
							? 'Nothing matches these filters.'
							: quick.templates
								? 'No templates here yet: make one with New template, or save a note as a template from its menu.'
								: quick.archived
									? 'Nothing archived. A note you archive waits here, out of the way.'
									: 'No notes here yet.'}
					</p>
					{#if quick.templates}<button onclick={newTemplate}>New template</button>
					{:else if !quick.archived}<button onclick={() => openAdd('note')}>Add one</button>{/if}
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
											onopen={openNote}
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
											onopen={openNote}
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
			onclick={() => scrollEl?.scrollTo({ top: 0, behavior: 'smooth' })}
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
		{#if !quick.templates}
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
		<!-- the filters kept: made from what is chosen above, renamed and deleted here, applied from the page's chips -->
		{#if keeps && s.allSaved.length > 0}
			<section class="kept" aria-labelledby="kept-title">
				<h3 id="kept-title">Saved filters</h3>
				<ul>
					{#each s.allSaved as f (f.id)}
						<li>
							<span class="kept-name">{f.name}</span>
							<button class="kept-action" aria-label={`Rename “${f.name}”`} title="Rename" onclick={() => (naming = f)}><Icon name="edit" size={18} /></button>
							<button class="kept-action danger" aria-label={`Delete “${f.name}”`} title="Delete" onclick={() => deleteFilter(f)}><Icon name="trash" size={18} /></button>
						</li>
					{/each}
				</ul>
			</section>
		{/if}
		<div class="foot">
			{#if keeps}<button class="keep" disabled={!canKeep} onclick={() => (naming = 'new')}>Save filter</button>{/if}
			<button class="primary" onclick={() => (filtersOpen = false)}>Done</button>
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
	.list {
		display: contents;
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
	/* a space's projects as folders, its inbox first: what each holds at a glance, on the cards' ground */
	.folders {
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(236px, 1fr));
		gap: 14px;
	}
	.folder {
		display: grid;
		grid-template-columns: auto minmax(0, 1fr);
		grid-template-rows: auto auto 1fr;
		column-gap: 12px;
		align-content: start;
		min-height: 136px;
		padding: 16px 18px;
		border-radius: 20px;
		background: var(--chip);
		color: var(--text);
		text-decoration: none;
		transition: box-shadow 0.15s ease;
	}
	/* extra high colour: the space's tint, as the cards have it */
	:global(:root[data-colour='extra']) .folder {
		background: linear-gradient(135deg, var(--tint), color-mix(in srgb, var(--tint) 40%, var(--tint-faint)));
		color: var(--ink);
	}
	.folder:hover {
		box-shadow: 0 0 0 2px color-mix(in srgb, var(--main) 35%, transparent);
	}
	.folder:focus-visible {
		outline: 2px solid var(--main);
		outline-offset: 2px;
	}
	.folder-icon {
		grid-row: 1 / 3;
		display: flex;
		align-items: center;
		justify-content: center;
		width: 40px;
		height: 40px;
		border-radius: 12px;
		background: color-mix(in srgb, var(--main) 14%, transparent);
		color: var(--main);
	}
	.folder-name {
		align-self: end;
		font-size: 16px;
		font-weight: 600;
		line-height: 1.3;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.folder-count {
		font-size: 13px;
		opacity: 0.7;
	}
	.folder-titles {
		grid-column: 1 / -1;
		margin: 14px 0 0;
		padding: 12px 0 0;
		border-top: 1px solid color-mix(in srgb, var(--ink) 10%, transparent);
		list-style: none;
		display: flex;
		flex-direction: column;
		gap: 5px;
		font-size: 13.5px;
		line-height: 1.35;
		opacity: 0.8;
	}
	.folder-titles li {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.kept h3 {
		margin: 0 0 8px;
		font-size: 14px;
		font-weight: 600;
		color: var(--muted);
	}
	.kept ul {
		margin: 0;
		padding: 0;
		list-style: none;
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.kept li {
		display: flex;
		align-items: center;
		gap: 4px;
		min-height: 44px;
		padding: 0 4px 0 14px;
		border-radius: 12px;
		background: var(--chip);
	}
	.kept-name {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
		font-size: 15px;
	}
	.kept-action {
		width: 36px;
		height: 36px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--muted);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.kept-action:hover {
		background: var(--hover, color-mix(in srgb, var(--text) 8%, transparent));
		color: var(--text);
	}
	.kept-action.danger:hover {
		color: var(--danger);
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
		.grid,
		.folders {
			gap: 10px;
		}
		.folders {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
		.folder {
			min-height: 0;
			padding: 14px;
			grid-template-columns: minmax(0, 1fr);
			grid-template-rows: auto;
		}
		.folder-icon {
			grid-row: auto;
			margin-bottom: 10px;
			width: 36px;
			height: 36px;
		}
		.folder-titles {
			display: none;
		}
		.item {
			padding-bottom: 10px;
		}
		.sheet {
			padding: 4px 24px 24px;
		}
	}
</style>
