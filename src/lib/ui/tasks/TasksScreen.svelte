<script lang="ts">
	import { onDestroy, tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteId, TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import { personTokenAtCursor, projectSlug, projectTokenAtCursor } from '$lib/logic/tasks/TaskLanguage';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { scopeFrom, sectionHref, taskHref } from '$lib/ui/navigation';
	import { phone, titleGone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskDetail from './TaskDetail.svelte';
	import TaskEditor from './TaskEditor.svelte';
	import TaskFiltersDialog from './TaskFiltersDialog.svelte';
	import TaskRow from './TaskRow.svelte';
	import { TasksViewModel, type QuickFilter } from './TasksViewModel.svelte';

	const { app, vm: shellVm, toast, openAdd } = shell();
	const vm = new TasksViewModel(app);
	onDestroy(() => vm.dispose());

	const scope = $derived(scopeFrom(page.url));
	const quick = $derived((page.url.searchParams.get('when') as QuickFilter | null) || null);
	const selectedId = $derived((page.url.searchParams.get('task') as TaskId | null) || null);
	const noteFilter = $derived((page.url.searchParams.get('note') as NoteId | null) || null);
	$effect(() => vm.show(scope, quick, selectedId, noteFilter));

	const s = $derived(vm.uiState);
	const initials = $derived(shellVm.uiState.initials);

	// ---- the panel beside the list, or a dialog in the centre ----
	let panelPref = $state<'side' | 'center'>(readPanel());
	let narrow = $state(false);
	$effect(() => {
		const m = matchMedia('(max-width: 1180px)');
		narrow = m.matches;
		const f = () => (narrow = m.matches);
		m.addEventListener('change', f);
		return () => m.removeEventListener('change', f);
	});
	const mode = $derived<'side' | 'center'>(narrow ? 'center' : panelPref);

	function readPanel(): 'side' | 'center' {
		try {
			return localStorage.getItem('pallino.taskPanel') === 'center' ? 'center' : 'side';
		} catch {
			return 'side';
		}
	}

	function setMode(m: 'side' | 'center') {
		panelPref = m;
		try {
			localStorage.setItem('pallino.taskPanel', m);
		} catch {
			// kept for this visit
		}
	}

	function hrefWith(extra: Record<string, string | null>) {
		return taskHref(scope, null, {
			when: quick,
			note: noteFilter,
			task: selectedId,
			...extra
		});
	}

	function open(id: TaskId | null) {
		void goto(hrefWith({ task: id }), { replaceState: true, keepFocus: true, noScroll: true });
	}

	function setQuick(q: QuickFilter | null) {
		void goto(hrefWith({ when: quick === q ? null : q }), { replaceState: true, keepFocus: true, noScroll: true });
	}

	// ---- the list, drawn only where it is seen ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	let collapsed = $state(false);
	let scrolled = $state(false);
	function onscroll(e: Event) {
		const el = e.currentTarget as HTMLElement;
		collapsed = titleGone(el, collapsed);
		scrolled = el.scrollTop > 400;
	}
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scrollEl,
		estimateSize: () => 84,
		overscan: 10
	});
	// the same rows (a new selection, a key in the field at the top) don't set the virtualizer up again
	const listRows = $derived(s.rows);
	$effect(() => {
		const rows = listRows;
		// asked for every row below one just measured: worked out once per list
		const keys = rows.map((r) => r.key);
		const sizes = Float64Array.from(rows, (r, i) => (r.kind === 'header' ? (i === 0 ? 34 : 52) : 84));
		// setOptions updates the virtualizer's store: read without tracking it, or this effect would run again forever
		untrack(() =>
			$virtualizer.setOptions({
			count: rows.length,
			getItemKey: (i) => keys[i] ?? i,
			estimateSize: (i) => sizes[i] ?? 84
			})
		);
	});

	// measured together after each batch of rows, so the page is laid out once (measureLater)
	const measure = measureLater((node) => $virtualizer.measureElement(node as HTMLDivElement));

	// ---- quick add ----
	let draft = $state('');
	let quickInput = $state<HTMLInputElement>();
	let cursor = $state(0);
	const projectToken = $derived(projectTokenAtCursor(draft, cursor));
	const personToken = $derived(personTokenAtCursor(draft, cursor));
	const targetSpace = $derived(s.spaces.find((x) => x.id === (scope.space ?? vm.targetSpace())) ?? null);
	const suggestions = $derived.by(() => {
		if (projectToken != null) {
			return s.projects
				.filter((p) => p.space === targetSpace?.id && projectSlug(p.name).toLowerCase().startsWith(projectToken.toLowerCase()))
				.slice(0, 6)
				.map((p) => ({ label: `&${projectSlug(p.name)}`, insert: `&${projectSlug(p.name)} `, token: `&${projectToken}` }));
		}
		if (personToken != null) {
			const people = [{ name: 'me', label: 'You' }, ...(targetSpace?.people ?? []).map((p) => ({ name: p.name.split(' ')[0], label: p.name }))];
			return people
				.filter((p) => p.name.toLowerCase().startsWith(personToken.toLowerCase()))
				.slice(0, 6)
				.map((p) => ({ label: p.label, insert: `@${p.name} `, token: `@${personToken}` }));
		}
		return [];
	});

	function insertSuggestion(token: string, insert: string) {
		const before = draft.slice(0, cursor);
		const start = before.length - token.length;
		draft = draft.slice(0, start) + insert + draft.slice(cursor);
		cursor = start + insert.length;
		vm.typed(draft);
		void tick().then(() => {
			quickInput?.focus();
			quickInput?.setSelectionRange(cursor, cursor);
		});
	}

	async function submitQuick(e: SubmitEvent) {
		e.preventDefault();
		const text = draft;
		if (!text.trim()) return;
		draft = '';
		cursor = 0;
		const t = await vm.quickAdd(text);
		if (t) {
			const sp = s.spaces.find((x) => x.id === t.space);
			toast(`Added to ${sp?.name ?? 'Tasks'}`, async () => void (await app.tasks.deleteTree(t.id)));
		}
	}

	// ---- actions with questions ----
	let editing = $state<Task | null>(null);
	let filtersOpen = $state(false);
	let confirm = $state<null | { title: string; message: string; choices: { label: string; danger?: boolean; action: () => void }[] }>(null);

	async function toggle(t: Task) {
		if (vm.hasOpenSubtasks(t.id)) {
			confirm = {
				title: 'Complete its subtasks too?',
				message: `“${t.title}” has subtasks still open.`,
				choices: [
					{ label: 'Complete all', action: () => void doToggle(t, true) },
					{ label: 'Only this one', action: () => void doToggle(t, false) }
				]
			};
		} else await doToggle(t, false);
	}

	async function doToggle(t: Task, tree: boolean) {
		const undo = await vm.toggle(t.id, tree);
		if (undo) toast(t.recurrence ? `“${t.title}” moved to its next date` : `Completed “${t.title}”`, undo);
	}

	/** Deletes [t] (asking about its subtasks); a selected one leaves the selection to [next]. */
	function remove(t: Task, next: TaskId | null = null) {
		const run = async (tree: boolean) => {
			if (selectedId === t.id) open(next);
			const undo = await vm.delete(t.id, tree);
			if (undo) toast(`Deleted “${t.title}”`, undo);
		};
		if (vm.hasSubtasks(t.id)) {
			confirm = {
				title: 'Delete its subtasks too?',
				message: `“${t.title}” has subtasks.`,
				choices: [
					{ label: 'Delete all', danger: true, action: () => void run(true) },
					{ label: 'Keep the subtasks', action: () => void run(false) }
				]
			};
		} else void run(false);
	}

	// ---- the keyboard ----
	function typing(target: EventTarget | null) {
		const el = target as HTMLElement | null;
		return !!el && (['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.isContentEditable);
	}

	/** The task after [id] in the list (or before it, for the last): where the keyboard goes when [id] leaves it. */
	function neighbourOf(id: TaskId): TaskId | null {
		const keys = s.rows.filter((r) => r.kind === 'task').map((r) => r.key as TaskId);
		const at = keys.indexOf(id);
		if (at < 0) return null;
		return keys[at + 1] ?? keys[at - 1] ?? null;
	}

	/** After [action] on the selected task: if it has left the list (completed, deleted), the next one is selected. */
	async function thenNext(id: TaskId, action: () => Promise<unknown> | void) {
		const next = neighbourOf(id);
		await action();
		// the list follows the database a moment later; a task that stays (a habit's next date) keeps the selection
		for (let i = 0; i < 20 && s.rows.some((r) => r.key === id); i++) await new Promise((r) => setTimeout(r, 25));
		if (selectedId === id && !s.rows.some((r) => r.key === id)) open(next);
	}

	function move(step: number) {
		const tasks = s.rows.map((r, i) => ({ r, i })).filter((x) => x.r.kind === 'task');
		if (tasks.length === 0) return;
		const at = tasks.findIndex((x) => x.r.key === selectedId);
		const next = tasks[Math.min(tasks.length - 1, Math.max(0, at < 0 ? 0 : at + step))];
		$virtualizer.scrollToIndex(next.i, { align: 'auto' });
		open(next.r.key as TaskId);
	}

	function onKeydown(e: KeyboardEvent) {
		if (editing || confirm || filtersOpen || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (document.querySelector('dialog[open]')) return;
		const t = s.selected?.task;
		switch (e.key) {
			case 'j':
			case 'ArrowDown':
				e.preventDefault();
				move(1);
				break;
			case 'k':
			case 'ArrowUp':
				e.preventDefault();
				move(-1);
				break;
			case 'Escape':
				if (t) open(null);
				break;
			case 'x':
			case ' ':
				if (t) {
					e.preventDefault();
					void thenNext(t.id, () => toggle(t));
				}
				break;
			case 'e':
			case 'Enter':
				if (t) {
					e.preventDefault();
					editing = t;
				}
				break;
			case 'Delete':
			case 'Backspace':
				if (t) {
					e.preventDefault();
					const next = neighbourOf(t.id);
					remove(t, next);
				}
				break;
			case 't':
				if (t) void vm.moveToTomorrow(t.id);
				break;
			case 'a':
				e.preventDefault();
				quickInput?.focus();
				break;
		}
	}

	// ?add=1 (the manifest's shortcut): straight to the field, or to Add on a phone
	let asked = false;
	$effect(() => {
		if (page.url.searchParams.get('add') !== '1' || asked) return;
		if (phone.current) {
			asked = true;
			openAdd('task');
		} else if (quickInput) {
			asked = true;
			quickInput.focus();
		}
	});

	/** The projects of the space shown, as chips under the header on a phone (the sidebar has them on the computer). */
	const spaceProjects = $derived(scope.space ? s.projects.filter((p) => p.space === scope.space) : []);
</script>

<svelte:window onkeydown={onKeydown} />

<PageHeader title={s.title} subtitle={s.loaded ? s.subtitle : ''} {collapsed}>
	{#snippet tabs()}
		<Chip pressed={quick == null} onclick={() => setQuick(null)}>All</Chip>
		<Chip pressed={quick === 'today'} onclick={() => setQuick('today')}>Today</Chip>
		<Chip pressed={quick === 'week'} onclick={() => setQuick('week')}>Next 7 days</Chip>
		<Chip pressed={quick === 'mine'} onclick={() => setQuick('mine')}>Assigned to me</Chip>
	{/snippet}
	{#snippet actions()}
		<Chip solid round={phone.current} icon="filters" label={phone.current ? (s.moreFilters ? 'Filters (active)' : 'Filters') : undefined} badge={s.moreFilters ? 1 : 0} onclick={() => (filtersOpen = true)}>Filters</Chip>
	{/snippet}
	{#snippet rows()}
		{#if phone.current && spaceProjects.length > 0}
			<div class="projects scroll-row" role="group" aria-label="Projects">
				<Chip small pressed={scope.project == null} onclick={() => goto(sectionHref('tasks', { space: scope.space, project: null }, { when: quick }))}>All projects</Chip>
				{#each spaceProjects as p (p.id)}
					<Chip small pressed={scope.project === p.id} onclick={() => goto(sectionHref('tasks', { space: scope.space, project: p.id }, { when: quick }))}>{p.name}</Chip>
				{/each}
			</div>
		{/if}
	{/snippet}
</PageHeader>

<div class="panel" style={spaceStyle(s.space)}>
	<section class="list-col" aria-label="Task list">
		<form class="quick-add" onsubmit={submitQuick} style={spaceStyle(targetSpace)}>
			<label class="field">
				<Icon name="plus" />
				<span class="visually-hidden">Add a task</span>
				<input
					bind:this={quickInput}
					id="quick-add"
					type="text"
					autocomplete="off"
					placeholder={`Add a task${targetSpace && !scope.space ? ` to ${targetSpace.name}` : ''} — “tomorrow 5pm !! #tag &project”`}
					bind:value={draft}
					oninput={(e) => {
						cursor = e.currentTarget.selectionStart ?? draft.length;
						vm.typed(draft);
					}}
					onkeyup={(e) => (cursor = e.currentTarget.selectionStart ?? draft.length)}
					onclick={(e) => (cursor = e.currentTarget.selectionStart ?? draft.length)}
					onkeydown={(e) => {
						if (e.key === 'Escape') {
							draft = '';
							vm.typed('');
							e.currentTarget.blur();
						}
					}}
				/>
				<span class="kbd">Enter</span>
			</label>
			{#if suggestions.length > 0}
				<div class="suggest" role="listbox" aria-label="Suggestions">
					{#each suggestions as sug (sug.label)}
						<button type="button" role="option" aria-selected="false" onmousedown={(e) => e.preventDefault()} onclick={() => insertSuggestion(sug.token, sug.insert)}
							>{sug.label}</button
						>
					{/each}
				</div>
			{:else if s.chips.length > 0 && draft.trim()}
				<div class="chips" aria-label="What Pallino reads">
					{#each s.chips as c, i (i)}<span>{c}</span>{/each}
				</div>
			{/if}
		</form>

		<div class="scroller" bind:this={scrollEl} {onscroll} role="listbox" aria-label="Tasks" tabindex="-1" data-ready={s.loaded ? 'true' : undefined}>
			{#if s.loaded && s.rows.length === 0}
				<div class="empty">
					<p>{quick || s.moreFilters ? 'No task matches these filters.' : phone.current ? 'Nothing to do here. Tap + to write a task.' : 'Nothing to do here. Write a task above to add one.'}</p>
					{#if s.moreFilters}<button onclick={() => vm.clearFilters()}>Reset filters</button>{/if}
				</div>
			{/if}
			<div class="sizer" style:height={`${$virtualizer.getTotalSize()}px`}>
				{#each $virtualizer.getVirtualItems() as item (item.key)}
					{@const row = s.rows[item.index]}
					{#if row}
						<div class="item" data-index={item.index} use:measure style:transform={`translateY(${item.start}px)`}>
							{#if row.kind === 'header'}
								<h2 class:first={row.first}>{row.label}{#if row.sub}<span>{row.sub}</span>{/if}</h2>
							{:else}
								<TaskRow
									{row}
									selected={row.key === selectedId}
									today={s.today}
									myInitials={initials}
									onopen={() => open(row.key === selectedId ? null : row.task.id)}
									ontoggle={() => toggle(row.task)}
									onexpand={() => vm.toggleExpanded(row.task.id)}
								/>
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
	</section>

	{#if s.selected && mode === 'side'}
		<aside class="detail-col" aria-label="Task details">
			<TaskDetail
				detail={s.selected}
				{mode}
				today={s.today}
				reminderLead={s.settings.reminderLead}
				onmode={setMode}
				onclose={() => open(null)}
				onedit={() => (editing = s.selected!.task)}
				ondelete={() => remove(s.selected!.task)}
				ontoggle={() => toggle(s.selected!.task)}
				ontoggleSub={(t) => toggle(t)}
				onopen={(t) => open(t.id)}
				onaddSub={(text) => void vm.addSubtask(s.selected!.task, text)}
				onstart={() => void vm.setStarted(s.selected!.task.id, !s.selected!.task.started)}
				ontomorrow={() => void vm.moveToTomorrow(s.selected!.task.id)}
			/>
		</aside>
	{/if}
</div>

{#if s.selected && mode === 'center'}
	<Dialog open label={s.selected.task.title} onclose={() => open(null)} width={780} plain full>
		<TaskDetail
			detail={s.selected}
			{mode}
			today={s.today}
			reminderLead={s.settings.reminderLead}
			onmode={setMode}
			onclose={() => open(null)}
			onedit={() => (editing = s.selected!.task)}
			ondelete={() => remove(s.selected!.task)}
			ontoggle={() => toggle(s.selected!.task)}
			ontoggleSub={(t) => toggle(t)}
			onopen={(t) => open(t.id)}
			onaddSub={(text) => void vm.addSubtask(s.selected!.task, text)}
			onstart={() => void vm.setStarted(s.selected!.task.id, !s.selected!.task.started)}
			ontomorrow={() => void vm.moveToTomorrow(s.selected!.task.id)}
		/>
	</Dialog>
{/if}

{#if editing}
	<TaskEditor
		task={editing}
		spaces={s.spaces}
		projects={s.projects}
		places={s.places}
		notes={s.notes}
		allTasks={s.allTasks}
		today={s.today}
		onclose={() => (editing = null)}
		onsave={async (t) => {
			const before = editing;
			editing = null;
			if (before && t.parentId !== before.parentId) await vm.setParent(t.id, t.parentId);
			await vm.update(t);
		}}
	/>
{/if}

<TaskFiltersDialog
	open={filtersOpen}
	filters={s.filters}
	space={s.space}
	projects={s.projects}
	spaces={s.spaces}
	onchange={(f) => vm.setFilters(f)}
	onclose={() => (filtersOpen = false)}
/>

{#if confirm}
	<ConfirmDialog open title={confirm.title} message={confirm.message} choices={confirm.choices} onclose={() => (confirm = null)} />
{/if}

<style>
	.list-col {
		flex: 1 1 480px;
		min-width: 0;
		display: flex;
		flex-direction: column;
		padding: 22px 16px 0 20px;
		position: relative;
	}
	/* on a wide screen the rows stay as long as they can be read in one look, in the middle of the page */
	.list-col:only-child > .quick-add,
	.list-col:only-child > .scroller {
		padding-left: max(0px, calc(50% - 500px));
		padding-right: max(0px, calc(50% - 500px));
	}
	.projects {
		padding: 10px 20px 0;
	}
	.quick-add {
		margin-bottom: 14px;
		flex: none;
	}
	.field {
		display: flex;
		align-items: center;
		gap: 12px;
		height: 56px;
		padding: 0 18px;
		border-radius: 18px;
		background: var(--chip);
		color: var(--muted);
	}
	.field:focus-within {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.field input {
		flex: 1;
		min-width: 0;
		border: 0;
		background: transparent;
		outline: none;
		font-size: 16px;
		color: var(--text);
	}
	.chips,
	.suggest {
		display: flex;
		flex-wrap: wrap;
		gap: 6px;
		padding: 8px 4px 0;
	}
	.chips span {
		background: var(--tint);
		color: var(--ink);
		border-radius: 999px;
		padding: 3px 10px;
		font-size: 13px;
		font-weight: 500;
	}
	.suggest button {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 999px;
		padding: 4px 12px;
		font-size: 14px;
	}
	.suggest button:hover {
		background: var(--tint);
	}
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding-bottom: 32px;
		outline: none;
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
		padding: 3px 0;
	}
	h2 {
		margin: 18px 0 4px;
		padding: 0 16px;
		font-size: 16px;
		font-weight: 700;
	}
	h2.first {
		margin-top: 8px;
	}
	h2 span {
		font-weight: 400;
		color: var(--muted);
		margin-left: 6px;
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
	.detail-col {
		flex: 1 1 400px;
		max-width: 520px;
		min-width: 0;
		padding: 28px 32px 32px 8px;
		overflow-y: auto;
	}
	@media (max-width: 860px) {
		.list-col {
			padding: 0;
		}
		/* the + of the frame writes a task here: the list has the page to itself, as on Android */
		.quick-add {
			display: none;
		}
		.list-col > .scroller {
			padding: 8px 12px 96px 12px !important;
			scrollbar-width: none;
		}
		.item {
			padding: 0;
		}
		h2,
		h2.first {
			margin: 0;
			padding: 20px 12px 6px;
			font-size: 14px;
		}
	}
</style>
