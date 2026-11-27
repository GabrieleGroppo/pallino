<script lang="ts">
	import { onDestroy, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import type { NoteId, TaskId } from '$lib/data/ids';
	import { personInitials, type Space } from '$lib/data/spaces/Space';
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { plannedOn } from '$lib/logic/tasks/tasks';
	import { prioLabel, prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import { dateLabel } from '$lib/logic/time';
	import BackToTop from '$lib/ui/components/BackToTop.svelte';
	import Chip from '$lib/ui/components/Chip.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { longPress, underHeld, type Hold } from '$lib/ui/components/longPress';
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, scopeFrom, taskHref } from '$lib/ui/navigation';
	import { phone, titleGone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskBoard from './TaskBoard.svelte';
	import { BOARD_GROUPS, boardGroupOf, canMove, movedTo, type BoardColumn, type BoardGroup } from './taskBoard';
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

	// ---- a list, or a board of columns (kept on this computer, as the side or the centre) ----
	let view = $state<'list' | 'board'>(stored('pallino.taskView') === 'board' ? 'board' : 'list');
	let chosenGroup = $state<BoardGroup>(boardGroupOf(stored('pallino.taskBoard')));
	const board = $derived(view === 'board');
	/** What the board's columns are: with one space shown, a board of spaces would be one column, so it is by status. */
	const group = $derived<BoardGroup>(chosenGroup === 'space' && scope.space ? 'status' : chosenGroup);
	$effect(() => vm.showBoard(board ? group : null));
	$effect(() => vm.show(scope, quick, selectedId, noteFilter));

	function setView(v: 'list' | 'board') {
		view = v;
		keep('pallino.taskView', v);
	}

	function setGroup(g: BoardGroup) {
		chosenGroup = g;
		keep('pallino.taskBoard', g);
	}

	const s = $derived(vm.uiState);
	const initials = $derived(shellVm.uiState.initials);

	// ---- the panel beside the list, or a dialog in the centre ----
	let panelPref = $state<'side' | 'center'>(stored('pallino.taskPanel') === 'center' ? 'center' : 'side');
	let narrow = $state(false);
	$effect(() => {
		const m = matchMedia('(max-width: 1180px)');
		narrow = m.matches;
		const f = () => (narrow = m.matches);
		m.addEventListener('change', f);
		return () => m.removeEventListener('change', f);
	});
	const mode = $derived<'side' | 'center'>(narrow ? 'center' : panelPref);

	/** A choice kept on this computer; none without storage (a private window, blocked site data). */
	function stored(key: string): string | null {
		try {
			return localStorage.getItem(key);
		} catch {
			return null;
		}
	}

	function keep(key: string, value: string) {
		try {
			localStorage.setItem(key, value);
		} catch {
			// kept for this visit
		}
	}

	function setMode(m: 'side' | 'center') {
		panelPref = m;
		keep('pallino.taskPanel', m);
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

	// ---- the board: a card put in another column ----
	/** [t] as it is now: another device may have changed it since it was drawn. */
	function fresh(t: Task): Task {
		return s.allTasks.find((x) => x.id === t.id) ?? t;
	}

	function canMoveTo(t: Task, c: BoardColumn): boolean {
		return s.group != null && canMove(s.group, c, t, s.spaces, s.today, app.clock.now());
	}

	/** Puts [t] in column [c]: changed to be of it (completed with Complete's questions), with Undo. */
	async function moveTo(t: Task, c: BoardColumn) {
		if (!s.group || !canMoveTo(t, c)) return;
		const moved = movedTo(s.group, c, t, s.today);
		if (moved === 'complete') return toggle(t);
		const undo = await vm.place(t, moved);
		toast(`Moved “${t.title}” to ${c.label}`, undo);
	}

	// ---- the right click: what can be done to a task, without opening it ----
	let menu = $state.raw<ContextMenuState | null>(null);
	/** The task the menu is of: its row is marked while the menu is open, so that it is clear which one it is. */
	let menuOf = $state.raw<TaskId | null>(null);
	const armed = $derived(menu ? menuOf : null);

	/** The task of a row or a card, with its space: a row by its place in the list, not looked for among every task. */
	function taskOf(el: HTMLElement): { task: Task; space: Space } | null {
		const id = el.dataset.task;
		if (s.board) {
			for (const c of s.board) for (const t of c.tasks) if (t.id === id) return { task: t, space: c.card(t).space };
			return null;
		}
		const row = s.rows[Number(el.closest<HTMLElement>('[data-index]')?.dataset.index)];
		return row?.kind === 'task' && row.key === id ? { task: row.task, space: row.space } : null;
	}

	function onContextMenu(e: MouseEvent) {
		const at = menuTarget(e, '[data-task]');
		if (at && openMenu(at)) e.preventDefault();
	}

	/** The menu of the task of a row or a card ([at]: a right click, or a long press on a phone); false for none. */
	function openMenu(at: Hold): boolean {
		const found = taskOf(at.el);
		if (!found) return false;
		const t = found.task;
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
			style: spaceStyle(found.space),
			items: [
				{ label: 'Edit…', icon: 'edit', hint: 'E', onclick: () => (editing = now()) },
				{ label: t.done ? 'Reopen' : 'Complete', icon: t.done ? 'undo' : 'check', hint: 'X', onclick: () => void toggle(now()) },
				...(t.done ? [] : [{ label: t.started ? 'Back to to-do' : 'In progress', icon: t.started ? 'pause' : 'play', onclick: () => void vm.setStarted(t.id, !t.started) }]),
				// on the board: the columns it can go to, as dragging it there
				...(s.board
					? [
							{
								kind: 'group' as const,
								label: 'Move to',
								icon: 'board',
								options: s.board
									.map((c) => ({ c, on: c.tasks.some((x) => x.id === t.id) }))
									.filter(({ c, on }) => on || canMoveTo(t, c))
									.map(({ c, on }) => ({ label: c.sub && s.group === 'project' ? `${c.label} · ${c.sub}` : c.label, on, onclick: () => void moveTo(now(), c) }))
							}
						]
					: []),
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
		return true;
	}

	// ---- the keyboard ----
	function typing(target: EventTarget | null) {
		const el = target as HTMLElement | null;
		return !!el && (['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.isContentEditable);
	}

	/** The cards of the board as they are drawn, column by column (a long column shows its first ones). */
	function boardGrid(): TaskId[][] {
		return [...document.querySelectorAll<HTMLElement>('[data-column]')].map((col) =>
			[...col.querySelectorAll<HTMLElement>('[data-task]')].map((el) => el.dataset.task as TaskId)
		);
	}

	/**
	 * The task after [id] in the list, or in its column of the board (or before it, for the last): where the keyboard
	 * goes when [id] leaves it.
	 */
	function neighbourOf(id: TaskId): TaskId | null {
		const lines = s.board ? boardGrid() : [s.rows.filter((r) => r.kind === 'task').map((r) => r.key as TaskId)];
		for (const keys of lines) {
			const at = keys.indexOf(id);
			if (at >= 0) return keys[at + 1] ?? keys[at - 1] ?? null;
		}
		return null;
	}

	/** Whether [id] is in the list, or on the board. */
	function shown(id: TaskId): boolean {
		return s.board ? s.board.some((c) => c.tasks.some((x) => x.id === id)) : s.rows.some((r) => r.key === id);
	}

	/** After [action] on the selected task: if it has left the list (completed, deleted), the next one is selected. */
	async function thenNext(id: TaskId, action: () => Promise<unknown> | void) {
		const next = neighbourOf(id);
		await action();
		// the list follows the database a moment later; a task that stays (a habit's next date) keeps the selection
		for (let i = 0; i < 20 && shown(id); i++) await new Promise((r) => setTimeout(r, 25));
		if (selectedId === id && !shown(id)) open(next);
	}

	function move(step: number) {
		const tasks = s.rows.map((r, i) => ({ r, i })).filter((x) => x.r.kind === 'task');
		if (tasks.length === 0) return;
		const at = tasks.findIndex((x) => x.r.key === selectedId);
		const next = tasks[Math.min(tasks.length - 1, Math.max(0, at < 0 ? 0 : at + step))];
		$virtualizer.scrollToIndex(next.i, { align: 'auto' });
		open(next.r.key as TaskId);
	}

	/** On the board: up and down its column, or to the next column with cards ([dx]), as high as it can. */
	function moveOnBoard(dx: number, dy: number) {
		const grid = boardGrid();
		const col = grid.findIndex((keys) => selectedId != null && keys.includes(selectedId));
		if (col < 0) {
			const first = grid.find((keys) => keys.length > 0)?.[0];
			if (first) open(first);
			return;
		}
		const at = grid[col].indexOf(selectedId!);
		if (dx === 0) {
			open(grid[col][Math.min(grid[col].length - 1, Math.max(0, at + dy))]);
			return;
		}
		for (let c = col + dx; c >= 0 && c < grid.length; c += dx) {
			if (grid[c].length > 0) return open(grid[c][Math.min(at, grid[c].length - 1)]);
		}
	}

	function onKeydown(e: KeyboardEvent) {
		if (editing || confirm || filtersOpen || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (document.querySelector('dialog[open]')) return;
		const t = s.selected?.task;
		switch (e.key) {
			case 'j':
			case 'ArrowDown':
				e.preventDefault();
				if (s.board) moveOnBoard(0, 1);
				else move(1);
				break;
			case 'k':
			case 'ArrowUp':
				e.preventDefault();
				if (s.board) moveOnBoard(0, -1);
				else move(-1);
				break;
			case 'ArrowLeft':
			case 'ArrowRight':
				if (!s.board) break;
				e.preventDefault();
				moveOnBoard(e.key === 'ArrowLeft' ? -1 : 1, 0);
				break;
			case 'v':
				e.preventDefault();
				setView(board ? 'list' : 'board');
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
		{#if !phone.current}
			<div class="views" role="group" aria-label="Show tasks as">
				<button aria-pressed={!board} title="As a list (V)" onclick={() => setView('list')}><Icon name="tasks" size={18} />List</button>
				<button aria-pressed={board} title="As a board (V)" onclick={() => setView('board')}><Icon name="board" size={18} />Board</button>
			</div>
		{/if}
		<Chip solid round={phone.current} icon="filters" label={phone.current ? (s.moreFilters ? 'Filters (active)' : 'Filters') : undefined} badge={s.moreFilters ? 1 : 0} onclick={() => (filtersOpen = true)}>Filters</Chip>
		{#if phone.current}<MoreMenu
				items={[
					{ label: 'Timeline', icon: 'timeline', href: '/timeline' },
					{ label: 'Pomodoro', icon: 'tomato', href: '/pomodoro' },
					{ label: 'Trash', icon: 'trash', href: '/trash' },
					board ? { label: 'Show as a list', icon: 'tasks', onclick: () => setView('list') } : { label: 'Show as a board', icon: 'board', onclick: () => setView('board') }
				]}
			/>{/if}
	{/snippet}
	{#snippet rows()}
		{#if board}
			<div class="groups scroll-row" role="group" aria-label="Group by">
				<span class="by">Group by</span>
				{#each BOARD_GROUPS.filter((g) => g.value !== 'space' || !scope.space) as g (g.value)}
					<Chip small pressed={group === g.value} onclick={() => setGroup(g.value)}>{g.label}</Chip>
				{/each}
			</div>
		{/if}
	{/snippet}
</PageHeader>

<div class="panel" style={spaceStyle(s.space)}>
	{#if board}
		<section class="board-col" aria-label="Task board">
			{#if s.board && s.group}
				<TaskBoard
					columns={s.board}
					group={s.group}
					space={s.space}
					{selectedId}
					{armed}
					today={s.today}
					myInitials={initials}
					ready={s.loaded}
					canMove={(card, c) => canMoveTo(fresh(card.task), c)}
					onopen={(card) => open(card.key === selectedId ? null : card.key)}
					ontoggle={(card) => void toggle(fresh(card.task))}
					onmove={(card, c) => void moveTo(fresh(card.task), c)}
					oncontextmenu={onContextMenu}
					onpress={(at) => void openMenu(underHeld(at))}
					onlift={() => (menu = null)}
				/>
			{/if}
		</section>
	{:else}
		<section class="list-col" aria-label="Task list">
			<div
				class="scroller"
				bind:this={scrollEl}
				{onscroll}
				oncontextmenu={onContextMenu}
				use:longPress={{ selector: '[data-task]', onpress: (at) => void openMenu(underHeld(at)) }}
				role="listbox"
				aria-label="Tasks"
				tabindex="-1"
				data-ready={s.loaded ? 'true' : undefined}
			>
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
	{/if}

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
	/* List | Board, as the header's chips */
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
	.groups {
		display: flex;
		align-items: center;
		gap: 8px;
		min-width: 0;
	}
	.by {
		font-size: 14px;
		color: var(--frame-muted);
		margin-right: 4px;
		flex: none;
	}
	.board-col {
		flex: 1 1 480px;
		min-width: 0;
		display: flex;
	}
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
		.groups {
			padding: 12px 20px 0;
		}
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
