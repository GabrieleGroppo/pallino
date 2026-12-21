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
	import { noteDateLabel } from '$lib/logic/dates';
	import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
	import { localDateOf } from '$lib/logic/time';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Choices from '$lib/ui/components/Choices.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import { longPress, underHeld, type Hold } from '$lib/ui/components/longPress';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import { shell } from '$lib/ui/context';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref, scopeFrom, sectionHref } from '$lib/ui/navigation';
	import { projectIconName } from '$lib/ui/projects/projectIcons';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { importNoteFiles, NOTE_FILES } from './importNotes';
	import FilterNameDialog from './FilterNameDialog.svelte';
	import NoteCard from './NoteCard.svelte';
	import WorkspaceFolders from '$lib/ui/shell/WorkspaceFolders.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import NoteRow from './NoteRow.svelte';
	import { lastNoteChange } from './recentNotes';
	import { noteFolders, showNoteFolders } from './noteFolders.svelte';
	import type { NoteQuick } from './NotesViewModel.svelte';
	import SavedFilters from './SavedFilters.svelte';

	// the frame keeps the list's view model: coming back from a note finds the cards worked out, and the scroll
	const { app, vm: shellVm, notesList, openAdd, toast } = shell();
	const vm = notesList();
	/** This screen, to the model: another list screen may come before this one has gone. */
	const me = {};

	const search = $derived(page.url.search);
	const searchParams = $derived(new URLSearchParams(search));
	const scope = $derived(scopeFrom({ searchParams }));
	const flat = $derived(searchParams.get('view') === 'all');
	const quick = $derived<NoteQuick>({
		project: searchParams.get('noProject') === '1' ? NO_PROJECT : null,
		open: searchParams.get('open') === '1',
		archived: searchParams.get('archived') === '1',
		templates: searchParams.get('templates') === '1',
		tag: searchParams.get('tag'),
		content: (searchParams.get('content') as NoteContent | null) ?? 'Any',
		folders: noteFolders.shown && !flat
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
		if (!id || !from.url.pathname.startsWith('/note/')) {
			if (scrollEl && from?.url.search !== search) scrollEl.scrollTop = 0;
			return;
		}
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
	// The collection column is already measured without its gutters.
	const columns = $derived(asList ? 1 : Math.max(1, Math.floor((width + 14) / (220 + 14))));
	type GridRow = { key: string; notes: NoteHeader[] };
	const rows = $derived.by<GridRow[]>(() => {
		const out: GridRow[] = [];
		if (folders) return out;
		for (let i = 0; i < s.notes.length; i += columns) {
			out.push({ key: s.notes[i].id, notes: s.notes.slice(i, i + columns) });
		}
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
			estimateSize: () => 220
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
		const candidates = row?.notes ?? recent;
		const n = candidates.find((x) => x.id === at.el.dataset.note);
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
			(quick.project != null && !scope.inbox ? 1 : 0)
	);
	/** A space's notes of all its projects, nothing filtered: they can be shown as folders, or all together. */
	const canFold = $derived(scope.project == null && !scope.inbox && keeps && filterCount === 0);
	const folders = $derived(scope.space == null ? canFold && quick.folders && s.loaded : !!s.folders);
	const library = $derived(quick.templates ? 'Templates' : quick.archived ? 'Archive' : undefined);
	const title = $derived(quick.archived && s.space ? 'Archive' : folders && !s.space ? 'Notes' : s.title);
	const folderTitle = $derived(s.space ? 'Folders' : 'Spaces');
	const project = $derived(scope.project ? s.projects.get(scope.project) : undefined);
	const dateFormat = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric' });

	/** When a note was last written, for its row: on a phone near days are in words. */
	function noteDate(n: NoteHeader): string | undefined {
		const at = lastNoteChange(n, s.edits);
		if (!at) return undefined;
		return phone.current ? noteDateLabel(localDateOf(new Date(at)), app.clock.today()) : dateFormat.format(at);
	}

	const recent = $derived(folders ? s.notes.slice(0, 4) : []);
	const noteCount = $derived(`${s.notes.length} ${s.notes.length === 1 ? 'note' : 'notes'}`);

	function browseFolders() {
		showNoteFolders(true);
		if (flat) setParam('view', null);
	}

	let scrolled = $state(false);
	function onscroll(e: Event) {
		scrollTop = (e.currentTarget as HTMLElement).scrollTop;
		scrolled = scrollTop > 400;
	}

	// Collection actions.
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
					quick.folders
						? { label: 'Show all notes', icon: 'notes', onclick: () => showNoteFolders(false) }
						: { label: 'Show as folders', icon: 'folder', onclick: browseFolders }
				]
			: []),
		...(folders ? [] : [{ label: asList ? 'Show as grid' : 'Show as list', icon: asList ? 'grid' : 'rows', onclick: () => setLayout(!asList) }]),
		...(keeps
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

<WorkspaceBar {scope} {library} />

<div class="collection">
	{#if !phone.current}
	<header class="collection-head">
		<div class="content">
			<div class="heading">
				<div class="location">
					{#if s.space || library}
						<span class="place-icon" style={spaceStyle(s.space)}>
							{#if s.space && !project && !scope.inbox && !library}
								<SpaceIcon space={s.space} size={29} />
							{:else}
								<Icon name={library ? (quick.templates ? 'template' : 'archive') : project ? projectIconName(project.icon) : 'inbox'} size={23} />
							{/if}
						</span>
					{/if}
					<div class="heading-text">
						<h1>{title}</h1>
						{#if s.loaded}<p>{s.subtitle}</p>{/if}
					</div>
				</div>
				<div class="heading-actions">
					{#if quick.templates}
						<button class="new" onclick={newTemplate}><Icon name="plus" size={18} />New template</button>
					{:else if !quick.archived}
						<button class="new" onclick={() => openAdd('note')}><Icon name="plus" size={18} />Add</button>
					{/if}
					{#if keeps || more.length > 0}<MoreMenu label="Notes menu" items={more} align="trigger" />{/if}
				</div>
			</div>
			<div class="collection-tools" class:folders-only={!!folders && s.saved.length === 0}>
				{#if keeps && s.saved.length > 0}<div class="saved-list scroll-row">{@render savedFilters()}</div>{/if}
				<div class="view-actions">
					{#if canFold && !folders}
						<button class="tool browse" onclick={browseFolders}><Icon name="folder" size={17} />Browse folders</button>
					{/if}
					<button class="tool" aria-label="Filters" aria-pressed={filterCount > 0} onclick={openFilters}>
						<Icon name="filters" size={17} />Filters{#if filterCount > 0}<span class="filter-count">{filterCount}</span>{/if}
					</button>
					{#if !folders}
						<div class="formats" role="group" aria-label="Note layout">
							<button class="tool" title="List view" aria-label="List view" aria-pressed={asList} onclick={() => setLayout(true)}><Icon name="rows" size={17} /></button>
							<button class="tool" title="Gallery view" aria-label="Gallery view" aria-pressed={!asList} onclick={() => setLayout(false)}><Icon name="grid" size={17} /></button>
						</div>
					{/if}
					{#if library}
						<button class="tool" aria-label={quick.templates ? 'Close templates' : 'Close the archive'} onclick={() => goto(sectionHref('notes', scope))}><Icon name="close" size={17} /></button>
					{/if}
				</div>
			</div>
		</div>
	</header>
	{/if}

	<!-- svelte-ignore a11y_no_static_element_interactions (the right click is the notes' own menu) -->
	<div class="scroller" bind:this={scrollEl} {onscroll} oncontextmenu={onContextMenu} use:longPress={{ selector: '[data-note]', onpress: (at) => void openMenu(underHeld(at)) }} data-ready={s.loaded ? 'true' : undefined} data-page-scroll>
		<div class="content" bind:clientWidth={width}>
			{#if phone.current}
				<!-- a phone has the title in the path over it: what is shown, and what can be done with it, go up with the notes -->
				<div class="phone-line">
					{#if folders}<h2 id="folder-title">{s.space ? 'Projects' : 'Spaces'}</h2>
					{:else}
						{#if canFold}<button class="to-folders" onclick={browseFolders}><Icon name="folder" size={18} />Folders</button>{/if}
						{#if s.loaded}<span class="shown">{noteCount}{s.applied ? ` · ${s.applied.name}` : ''}</span>{/if}
					{/if}
					<div class="phone-actions">
						{#if quick.templates}<button class="to-folders" onclick={newTemplate}><Icon name="plus" size={18} />New template</button>{/if}
						<button class="round" aria-label="Filters" aria-pressed={filterCount > 0} onclick={openFilters}><Icon name="filters" size={20} />{#if filterCount > 0}<span class="dot"></span>{/if}</button>
						{#if more.length > 0}<MoreMenu label="Notes menu" items={more} />{/if}
						{#if library}<button class="round" aria-label={quick.templates ? 'Close templates' : 'Close the archive'} onclick={() => goto(sectionHref('notes', scope))}><Icon name="close" size={20} /></button>{/if}
					</div>
				</div>
				{#if keeps && s.saved.length > 0}<div class="saved-list scroll-row">{@render savedFilters()}</div>{/if}
			{/if}
			{#if folders}
				<section aria-labelledby="folder-title">
					{#if !phone.current}
						<div class="section-head">
							<h2 id="folder-title">{folderTitle}</h2>
							<a class="see-all" href={sectionHref('notes', scope, { view: 'all' })}>All notes <Icon name="chevronRight" size={15} /></a>
						</div>
					{/if}
					<WorkspaceFolders section="notes" {scope} />
				</section>
				{#if recent.length > 0}
					<section class="recent" aria-labelledby="recent-title">
						<div class="section-head">
							<h2 id="recent-title">{#if phone.current}<Icon name="history" size={18} />{/if}Recent notes</h2>
							{#if phone.current}<a class="see-all" href={sectionHref('notes', scope, { view: 'all' })}>All {noteCount} <Icon name="chevronRight" size={16} /></a>{/if}
						</div>
						{#each recent as n (n.id)}
							<NoteRow
								note={n}
								space={s.spaces.get(n.space)}
								project={n.projectId ? s.projects.get(n.projectId) : undefined}
								showSpace={scope.space == null}
								date={noteDate(n)}
								armed={n.id === armed}
								onopen={openNote}
							/>
						{/each}
					</section>
				{/if}
			{:else if s.loaded && rows.length === 0}
				<div class="empty">
					<p>
						{(quick.project != null && !scope.inbox) || quick.open || quick.tag || quick.content !== 'Any'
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
						<div class="item" class:tight={asList} data-index={item.index} use:measure style:transform={`translateY(${item.start}px)`}>
							{#if asList}
								{@const n = row.notes[0]}
								<NoteRow
									note={n}
									space={s.spaces.get(n.space)}
									project={n.projectId ? s.projects.get(n.projectId) : undefined}
									showSpace={scope.space == null}
									showProject={scope.project == null}
									date={phone.current ? noteDate(n) : undefined}
									armed={n.id === armed}
									onopen={openNote}
								/>
							{:else}
								<div class="grid" style:grid-template-columns={`repeat(${columns}, minmax(0, 1fr))`}>
									{#each row.notes as n (n.id)}
										<NoteCard
											note={n}
											space={s.spaces.get(n.space)}
											project={n.projectId ? s.projects.get(n.projectId) : undefined}
											showSpace={scope.space == null}
											showProject={scope.project == null}
											armed={n.id === armed}
											onopen={openNote}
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
	.collection {
		position: relative;
		display: flex;
		flex: 1;
		flex-direction: column;
		min-height: 0;
	}
	.content {
		width: min(100% - var(--workspace-gutter) * 2, var(--workspace-content));
		margin-inline: auto;
	}
	.collection-head {
		flex: none;
		padding-top: clamp(24px, 5vh, 58px);
	}
	.heading, .location, .heading-actions, .collection-tools, .view-actions, .section-head {
		display: flex;
		align-items: center;
	}
	.heading {
		justify-content: space-between;
		gap: 12px;
	}
	.location { min-width: 0; gap: 15px; }
	.heading-text { min-width: 0; }
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 8px;
		overflow-wrap: anywhere;
	}
	.heading p { margin: 0; color: var(--faint); font-size: 13px; }
	.place-icon {
		display: grid;
		place-items: center;
		flex: none;
		color: color-mix(in srgb, var(--main) 74%, var(--text));
		background: color-mix(in srgb, var(--main) 10%, var(--surface));
		border-radius: 12px;
	}
	.place-icon { width: 52px; height: 52px; }
	.heading-actions, .view-actions { gap: 6px; flex: none; }
	.new, .tool {
		display: inline-flex;
		align-items: center;
		justify-content: center;
		gap: 7px;
		white-space: nowrap;
		border: 0;
		border-radius: 8px;
		font-weight: 570;
	}
	.new {
		min-height: 37px;
		padding: 0 12px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 13px;
	}
	.new:hover { background: color-mix(in srgb, var(--accent) 87%, var(--on-accent)); }
	.heading-actions :global(.chip.round) {
		width: 37px;
		height: 37px;
		background: transparent;
		color: var(--muted);
		border-radius: 8px;
	}
	.heading-actions :global(.chip.round:hover) { background: var(--chip); }
	.collection-tools {
		min-height: 48px;
		gap: 8px;
		margin-top: 16px;
		border-bottom: 1px solid var(--line);
	}
	.saved-list { min-width: 0; }
	.saved-list :global(.chip) {
		border-color: var(--line);
		color: var(--muted);
		font-size: 12px;
		height: 30px;
		padding-inline: 9px;
	}
	.saved-list :global(.chip[aria-pressed='true']) {
		background: var(--chip);
		color: var(--text);
	}
	.collection-tools.folders-only { margin-top: 6px; min-height: 38px; }
	.view-actions { margin-inline-start: auto; }
	.formats {
		display: flex;
		gap: 2px;
		padding: 2px;
		border-radius: 9px;
		background: var(--workspace-toolbar);
		border: 1px solid var(--line);
	}
	.tool { min-width: 30px; min-height: 31px; padding: 0 7px; color: var(--muted); background: transparent; font-size: 12px; }
	.tool:hover, .tool[aria-pressed='true'] { background: var(--chip); color: var(--text); }
	.formats .tool { min-height: 27px; padding: 0 6px; }
	.filter-count { font-variant-numeric: tabular-nums; }
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding: 22px 0 32px;
		scrollbar-width: thin;
		scrollbar-gutter: stable both-edges;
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
	.item.tight {
		padding-bottom: 8px;
	}
	/* the cards of a row are as tall as its tallest: no holes between one row and the next */
	.grid {
		display: grid;
		gap: 14px;
		align-items: stretch;
	}
	h2 {
		margin: 12px 0 0;
		font-size: 14px;
		font-weight: 660;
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
	.section-head {
		justify-content: space-between;
		margin-bottom: 11px;
	}
	.section-head h2 { margin: 0; }
	.see-all {
		display: inline-flex;
		align-items: center;
		gap: 3px;
		min-height: 32px;
		padding: 0 5px;
		color: var(--muted);
		text-decoration: none;
		font-size: 13px;
		font-weight: 550;
	}
	.see-all:hover { color: var(--text); text-decoration: underline; }
	.recent { margin-top: 30px; }
	.recent .section-head { padding-bottom: 11px; margin-bottom: 0; border-bottom: 1px solid var(--line); }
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
			/* the + is over the end of it */
			padding: 0 0 100px;
			scrollbar-gutter: auto;
			scrollbar-width: none;
		}
		.phone-line {
			display: flex;
			align-items: center;
			gap: 10px;
			min-height: 60px;
		}
		.phone-line h2 { margin: 0; font-size: 16px; font-weight: 700; }
		.shown { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--muted); font-size: 14px; }
		.phone-actions { display: flex; align-items: center; gap: 8px; margin: 0 -7px 0 auto; }
		.round, .phone-actions :global(.chip.round) {
			position: relative;
			flex: none;
			display: grid;
			place-items: center;
			width: 40px;
			height: 40px;
			padding: 0;
			border: 0;
			border-radius: 50%;
			background: var(--chip);
			color: var(--text);
		}
		.dot { position: absolute; top: 7px; right: 7px; width: 9px; height: 9px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 2px var(--chip); }
		.to-folders {
			display: flex;
			align-items: center;
			gap: 7px;
			flex: none;
			min-height: 40px;
			padding: 0 14px 0 12px;
			border: 0;
			border-radius: 999px;
			background: var(--chip);
			font-size: 14px;
			font-weight: 550;
		}
		.saved-list { margin: 0 calc(-1 * var(--workspace-gutter)); padding: 0 var(--workspace-gutter) 10px; }
		.saved-list :global(.chip) { height: 36px; padding-inline: 12px; font-size: 13.5px; }
		.recent { margin-top: 18px; display: grid; gap: 8px; }
		.recent .section-head { padding: 0; min-height: 44px; border: 0; }
		.recent h2 { display: flex; align-items: center; gap: 8px; font-size: 16px; font-weight: 700; }
		.recent h2 :global(svg) { color: var(--muted); }
		.see-all { min-height: 40px; font-size: 13.5px; }
		.sheet { padding: 20px; }
	}
</style>
