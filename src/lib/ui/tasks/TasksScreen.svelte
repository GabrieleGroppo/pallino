<script lang="ts">
	import { onDestroy, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteId, TaskId } from '$lib/data/ids';
	import { personInitials } from '$lib/data/spaces/Space';
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { plannedOn } from '$lib/logic/tasks/tasks';
	import { prioLabel, prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import { dateLabel } from '$lib/logic/time';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, scopeFrom, taskHref } from '$lib/ui/navigation';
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
	// the same rows (a new selection, another filter) don't set the virtualizer up again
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

	// ---- the right click: what can be done to a task, without opening it ----
	let menu = $state.raw<ContextMenuState | null>(null);
	/** The task the menu is of: its row is marked while the menu is open, so that it is clear which one it is. */
	let menuOf = $state.raw<TaskId | null>(null);
	const armed = $derived(menu ? menuOf : null);

	function onContextMenu(e: MouseEvent) {
		const at = menuTarget(e, '[data-task]');
		// its row by its place in the list, not looked for among every task
		const row = at && s.rows[Number(at.el.closest<HTMLElement>('[data-index]')?.dataset.index)];
		if (!at || row?.kind !== 'task' || row.key !== at.el.dataset.task) return;
		e.preventDefault();
		const t = row.task;
		/** The task as it is when a command is chosen: another device may have changed it since the menu opened. */
		const now = () => s.allTasks.find((x) => x.id === t.id) ?? t;
		const plan = (day: number | null) => void vm.update(plannedOn(now(), day, s.today));
		const assign = (who: string) => void vm.update({ ...now(), who });
		const people = s.spaces.find((sp) => sp.id === t.space)?.people ?? [];
		const days = [
			{ label: 'Today', day: s.today },
			{ label: 'Tomorrow', day: s.today + 1 },
			{ label: 'Next week', day: s.today + 7 }
		];
		menuOf = t.id;
		menu = {
			x: at.x,
			y: at.y,
			label: t.title,
			style: spaceStyle(row.space),
			items: [
				{ label: 'Edit…', icon: 'edit', hint: 'E', onclick: () => (editing = now()) },
				{ label: t.done ? 'Reopen' : 'Complete', icon: t.done ? 'undo' : 'check', hint: 'X', onclick: () => void toggle(now()) },
				...(t.done ? [] : [{ label: t.started ? 'Back to to-do' : 'In progress', icon: t.started ? 'pause' : 'play', onclick: () => void vm.setStarted(t.id, !t.started) }]),
				{ kind: 'rule' },
				{
					kind: 'chips',
					label: 'Date',
					options: [
						...days.map((d) => ({ label: d.label, title: dateLabel(d.day), on: t.day === d.day, onclick: () => plan(d.day) })),
						// a habit without a day starts today, as in the editor: it keeps one
						...(t.recurrence ? [] : [{ label: 'No date', icon: 'close', title: 'No date', on: t.day == null, onclick: () => plan(null) }])
					]
				},
				{
					kind: 'chips',
					label: 'Priority',
					options: [1, 2, 3, 4].map((p) => {
						const name = p < 4 ? prioLabel(p).slice(prioMarks(p).length + 1) : 'No priority';
						return { label: name, short: prioMarks(p) || 'None', title: name, on: t.prio === p, onclick: () => void vm.update({ ...now(), prio: p }) };
					})
				},
				{ kind: 'rule' },
				{
					kind: 'group',
					label: 'Assign to',
					icon: 'person',
					options: [
						{ label: 'You', badge: initials, on: t.who === ME, onclick: () => assign(ME) },
						...people.map((p) => ({ label: p.name, badge: personInitials(p.name), on: t.who === p.name, onclick: () => assign(p.name) })),
						// somebody no longer among the space's people still has it, as in the editor
						...(t.who && t.who !== ME && !people.some((p) => p.name === t.who) ? [{ label: t.who, badge: personInitials(t.who), on: true, onclick: () => assign(t.who) }] : []),
						{ label: 'Nobody', on: t.who === '', onclick: () => assign('') }
					]
				},
				...(t.noteId ? [{ label: 'Open its note', icon: 'note', onclick: () => void goto(noteHref(t.noteId!)) }] : []),
				{ kind: 'rule' },
				{ label: 'Delete', icon: 'trash', hint: 'Del', danger: true, onclick: () => remove(now(), selectedId === t.id ? neighbourOf(t.id) : null) }
			]
		};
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
				openAdd('task');
				break;
		}
	}

	// ?add=1 (the manifest's shortcut): straight to Add, for a task
	let asked = false;
	$effect(() => {
		if (page.url.searchParams.get('add') !== '1' || asked) return;
		asked = true;
		openAdd('task');
	});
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
		{#if phone.current}<MoreMenu
				items={[
					{ label: 'Timeline', icon: 'timeline', href: '/timeline' },
					{ label: 'Pomodoro', icon: 'tomato', href: '/pomodoro' },
					{ label: 'Trash', icon: 'trash', href: '/trash' }
				]}
			/>{/if}
	{/snippet}
</PageHeader>

<div class="panel" style={spaceStyle(s.space)}>
	<section class="list-col" aria-label="Task list">
		<div class="scroller" bind:this={scrollEl} {onscroll} oncontextmenu={onContextMenu} role="listbox" aria-label="Tasks" tabindex="-1" data-ready={s.loaded ? 'true' : undefined}>
			{#if s.loaded && s.rows.length === 0}
				<div class="empty">
					<p>{quick || s.moreFilters ? 'No task matches these filters.' : phone.current ? 'Nothing to do here. Tap + to write a task.' : 'Nothing to do here.'}</p>
					{#if s.moreFilters}<button onclick={() => vm.clearFilters()}>Reset filters</button>
					{:else if !quick && !phone.current}<button onclick={() => openAdd('task')}>Add a task <span class="kbd">N</span></button>{/if}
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
									armed={row.key === armed}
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

<ContextMenu {menu} onclose={() => (menu = null)} />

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
	.list-col:only-child > .scroller {
		padding-left: max(0px, calc(50% - 500px));
		padding-right: max(0px, calc(50% - 500px));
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
