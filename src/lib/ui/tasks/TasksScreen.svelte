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
	import ChoiceMenu from '$lib/ui/components/ChoiceMenu.svelte';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { longPress, underHeld, type Hold } from '$lib/ui/components/longPress';
	import TaskHeader from './TaskHeader.svelte';
	import { shell } from '$lib/ui/context';
	import WorkspaceFolders from '$lib/ui/shell/WorkspaceFolders.svelte';
	import { noteHref, scopeFrom, taskHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskBoard from './TaskBoard.svelte';
	import { BOARD_GROUPS, boardGroupOf, canMove, movedTo, type BoardColumn, type BoardGroup } from './taskBoard';
	import TaskPanel from './TaskPanel.svelte';
	import TaskRow from './TaskRow.svelte';
	import { nextTaskView, setTaskView, shownView, taskView } from './taskView.svelte';
	import { TasksViewModel, type QuickFilter } from './TasksViewModel.svelte';

	const { app, vm: shellVm, toast, openAdd } = shell();
	const vm = new TasksViewModel(app);
	onDestroy(() => vm.dispose());

	const scope = $derived(scopeFrom(page.url));
	const quick = $derived((page.url.searchParams.get('when') as QuickFilter | null) || null);
	const selectedId = $derived((page.url.searchParams.get('task') as TaskId | null) || null);
	/** Task highlighted by keyboard navigation in the list/board without opening the modal dialog. */
	let cursorId = $state<TaskId | null>(null);
	const activeId = $derived(selectedId ?? cursorId);
	const noteFilter = $derived((page.url.searchParams.get('note') as NoteId | null) || null);

	// ---- a list, or a board of columns (or the timeline, another screen: taskView) ----
	let chosenGroup = $state<BoardGroup>(boardGroupOf(stored('pallino.taskBoard')));
	const board = $derived(shownView(taskView.current) === 'board');
	/** A phone's list has its folders and its filters in it: the folders go up as it scrolls, the filters stay. */
	const phoneList = $derived(phone.current && !board);
	/** What the board's columns are: with one space shown, a board of spaces would be one column, so it is by status. */
	const group = $derived<BoardGroup>(chosenGroup === 'space' && scope.space ? 'status' : chosenGroup);
	$effect(() => vm.showBoard(board ? group : null));
	$effect(() => vm.show(scope, quick, selectedId, noteFilter));

	function setGroup(g: BoardGroup) {
		chosenGroup = g;
		keep('pallino.taskBoard', g);
	}

	const s = $derived(vm.uiState);
	let minute = $state(app.clock.now());
	$effect(() => {
		const timer = setInterval(() => (minute = app.clock.now()), 20_000);
		return () => clearInterval(timer);
	});
	const initials = $derived(shellVm.uiState.initials);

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

	function hrefWith(extra: Record<string, string | null>) {
		return taskHref(scope, null, {
			when: quick,
			note: noteFilter,
			task: selectedId,
			...extra
		});
	}

	function open(id: TaskId | null) {
		if (id == null) cursorId = null;
		void goto(hrefWith({ task: id }), { replaceState: true, keepFocus: true, noScroll: true });
	}

	function focusTask(id: TaskId | null) {
		cursorId = id;
		if (!id) return;
		requestAnimationFrame(() => {
			document.querySelector<HTMLElement>(`[data-task="${CSS.escape(id)}"]`)?.focus({ preventScroll: true });
		});
	}

	function setQuick(q: QuickFilter | null) {
		void goto(hrefWith({ when: quick === q ? null : q }), { replaceState: true, keepFocus: true, noScroll: true });
	}

	// ---- the list, drawn only where it is seen ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	let scrolled = $state(false);
	function onscroll(e: Event) {
		scrolled = (e.currentTarget as HTMLElement).scrollTop > 400;
	}
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scrollEl,
		estimateSize: () => 84,
		overscan: 10
	});
	// the same rows (a new selection, another filter) don't set the virtualizer up again
	const listRows = $derived(s.rows);
	let foldersHeight = $state(0);
	let filtersHeight = $state(0);
	/** What is over the rows in what scrolls, on a phone. */
	const over = $derived(phoneList ? foldersHeight + filtersHeight : 0);
	$effect(() => {
		const rows = listRows;
		const scrollMargin = over;
		const scrollPaddingStart = phoneList ? filtersHeight : 0;
		// asked for every row below one just measured: worked out once per list
		const keys = rows.map((r) => r.key);
		const sizes = Float64Array.from(rows, (r, i) => (r.kind === 'header' ? (i === 0 ? 34 : 52) : 84));
		// setOptions updates the virtualizer's store: read without tracking it, or this effect would run again forever
		untrack(() =>
			$virtualizer.setOptions({
			count: rows.length,
			scrollMargin,
			scrollPaddingStart,
			getItemKey: (i) => keys[i] ?? i,
			estimateSize: (i) => sizes[i] ?? 84
			})
		);
	});

	// measured together after each batch of rows, so the page is laid out once (measureLater)
	const measure = measureLater((node) => $virtualizer.measureElement(node as HTMLDivElement));

	let panel: ReturnType<typeof TaskPanel>;
	let filtersOpen = $state(false);
	// loaded the first time it opens, then kept
	let TaskFiltersDialog = $state<typeof import('./TaskFiltersDialog.svelte').default | null>(null);
	$effect(() => {
		if (filtersOpen && !TaskFiltersDialog) void import('./TaskFiltersDialog.svelte').then((m) => (TaskFiltersDialog = m.default));
	});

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
		if (moved === 'complete') return panel.toggle(t);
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
				{ label: 'Edit…', icon: 'edit', hint: 'E', onclick: () => panel.edit(now()) },
				{ label: t.done ? 'Reopen' : 'Complete', icon: t.done ? 'undo' : 'check', hint: 'X', onclick: () => void panel.toggle(now()) },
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
				{ label: 'Delete', icon: 'trash', hint: 'Del', danger: true, onclick: () => panel.remove(now(), selectedId === t.id ? neighbourOf(t.id) : null) }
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
		if (activeId === id && !shown(id)) {
			if (selectedId === id) open(next);
			else focusTask(next);
		}
	}

	function move(step: number) {
		const tasks = s.rows.map((r, i) => ({ r, i })).filter((x) => x.r.kind === 'task');
		if (tasks.length === 0) return;
		const at = tasks.findIndex((x) => x.r.key === activeId);
		const next = tasks[Math.min(tasks.length - 1, Math.max(0, at < 0 ? 0 : at + step))];
		$virtualizer.scrollToIndex(next.i, { align: 'auto' });
		focusTask(next.r.key as TaskId);
	}

	/** On the board: up and down its column, or to the next column with cards ([dx]), as high as it can. */
	function moveOnBoard(dx: number, dy: number) {
		const grid = boardGrid();
		const col = grid.findIndex((keys) => activeId != null && keys.includes(activeId));
		if (col < 0) {
			const first = grid.find((keys) => keys.length > 0)?.[0];
			if (first) focusTask(first);
			return;
		}
		const at = grid[col].indexOf(activeId!);
		if (dx === 0) {
			focusTask(grid[col][Math.min(grid[col].length - 1, Math.max(0, at + dy))]);
			return;
		}
		for (let c = col + dx; c >= 0 && c < grid.length; c += dx) {
			if (grid[c].length > 0) return focusTask(grid[c][Math.min(at, grid[c].length - 1)]);
		}
	}

	function onKeydown(e: KeyboardEvent) {
		if (filtersOpen || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (document.querySelector('dialog[open]')) return;
		const t = s.selected?.task ?? (cursorId ? (s.allTasks.find((x) => x.id === cursorId) ?? null) : null);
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
				setTaskView(nextTaskView(taskView.current));
				break;
			case 'Escape':
				if (selectedId) open(null);
				else if (cursorId) cursorId = null;
				break;
			case 'x':
			case ' ':
				if (t) {
					e.preventDefault();
					void thenNext(t.id, () => panel.toggle(t));
				}
				break;
			case 'e':
				if (t) {
					e.preventDefault();
					panel.edit(t);
				}
				break;
			case 'Enter':
				if (t) {
					e.preventDefault();
					open(t.id);
				}
				break;
			case 'Delete':
			case 'Backspace':
				if (t) {
					e.preventDefault();
					void thenNext(t.id, () => panel.remove(t, null));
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

{#if !phoneList}
<TaskHeader space={!scope.project && !scope.inbox && !noteFilter ? s.space : null} title={quick === 'today' && !scope.space && !noteFilter ? 'Today' : s.title} subtitle={s.loaded ? s.subtitle : ''} view={shownView(taskView.current)} date={quick === 'today' ? s.today : undefined}>
	{#snippet controls()}
		<Chip pressed={quick == null} onclick={() => setQuick(null)}>All</Chip>
		<!-- from Home's part of them: a computer's list has it only then -->
		{#if quick === 'overdue'}<Chip pressed onclick={() => setQuick('overdue')}>Overdue</Chip>{/if}
		<Chip pressed={quick === 'today'} onclick={() => setQuick('today')}>Today</Chip>
		<Chip pressed={quick === 'week'} onclick={() => setQuick('week')}>Next 7 days</Chip>
		<Chip pressed={quick === 'mine'} onclick={() => setQuick('mine')}>Assigned to me</Chip>
		{#if board}
			<span class="sep" aria-hidden="true"></span>
			<ChoiceMenu caption="Group by" options={BOARD_GROUPS.filter((g) => g.value !== 'space' || !scope.space)} value={group} onpick={(g) => setGroup(g as BoardGroup)} />
		{/if}
	{/snippet}
	{#snippet actions()}
		<Chip round={phone.current} icon="filters" label={phone.current ? 'Filters' : undefined} badge={s.moreFilters ? 1 : 0} onclick={() => (filtersOpen = true)}>Filters</Chip>
	{/snippet}
</TaskHeader>
{/if}

<div class="panel task-panel" style={spaceStyle(s.space)}>
	{#if board}
		<section class="board-col" aria-label="Task board">
			{#if s.board && s.group}
				<TaskBoard
					columns={s.board}
					group={s.group}
					space={s.space}
					selectedId={activeId}
					{armed}
					today={s.today}
					myInitials={initials}
					ready={s.loaded}
					canMove={(card, c) => canMoveTo(fresh(card.task), c)}
					onopen={(card) => open(card.key === selectedId ? null : card.key)}
					ontoggle={(card) => void panel.toggle(fresh(card.task))}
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
				role={phoneList ? undefined : 'listbox'}
				aria-label={phoneList ? undefined : 'Tasks'}
				tabindex="-1"
				data-ready={s.loaded ? 'true' : undefined}
				data-page-scroll
			>
				{#if phoneList}
					<div class="phone-folders" bind:offsetHeight={foldersHeight}>
						<WorkspaceFolders section="tasks" {scope} />
						{#if noteFilter}
							<button class="of-note" aria-label={`From “${s.title}”: show every task`} onclick={() => goto(hrefWith({ note: null }), { replaceState: true, keepFocus: true, noScroll: true })}>
								<Icon name="note" size={17} /><span>{s.title}</span><Icon name="close" size={16} />
							</button>
						{/if}
					</div>
					<div class="phone-filters" bind:offsetHeight={filtersHeight}>
						<div class="scroll-row" role="group" aria-label="Task filters">
							<Chip icon="all" pressed={quick == null} onclick={() => setQuick(null)}>All</Chip>
							<Chip icon="warning" pressed={quick === 'overdue'} onclick={() => setQuick('overdue')}>Overdue</Chip>
							<Chip icon="taskCircle" pressed={quick === 'today'} onclick={() => setQuick('today')}>Today</Chip>
							<Chip icon="calendar" pressed={quick === 'week'} onclick={() => setQuick('week')}>Next 7 days</Chip>
							<Chip icon="person" pressed={quick === 'mine'} onclick={() => setQuick('mine')}>Assigned to me</Chip>
						</div>
						<Chip round icon="filters" label="Filters" badge={s.moreFilters ? 1 : 0} onclick={() => (filtersOpen = true)} />
					</div>
				{/if}
				{#if s.loaded && s.rows.length === 0}
					<div class="empty">
						<p>{quick || s.moreFilters ? 'No task matches these filters.' : 'Nothing to do here.'}</p>
						{#if s.moreFilters}<button onclick={() => vm.clearFilters()}>Reset filters</button>
						{:else if !quick && !phone.current}<button onclick={() => openAdd('task')}>Add a task <span class="kbd">N</span></button>{/if}
					</div>
				{/if}
				<div class="sizer" role={phoneList ? 'listbox' : undefined} aria-label={phoneList ? 'Tasks' : undefined} style:height={`${$virtualizer.getTotalSize()}px`}>
					{#each $virtualizer.getVirtualItems() as item (item.key)}
						{@const row = s.rows[item.index]}
						{#if row}
							<div class="item" data-index={item.index} use:measure style:transform={`translateY(${item.start - over}px)`}>
								{#if row.kind === 'header'}
									<h2 class:first={row.first}>{row.label}{#if row.sub}<span>{row.sub}</span>{/if}</h2>
								{:else}
									<TaskRow
										{row}
										selected={row.key === activeId}
										armed={row.key === armed}
										now={minute}
										today={s.today}
										myInitials={initials}
										onopen={() => open(row.key === selectedId ? null : row.task.id)}
										ontoggle={() => panel.toggle(row.task)}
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
				onclick={() => scrollEl?.scrollTo({ top: 0, behavior: 'smooth' })}
			/>
		</section>
	{/if}

	<TaskPanel bind:this={panel} {vm} onselect={open} />
</div>

{#if TaskFiltersDialog}
	<TaskFiltersDialog
		open={filtersOpen}
		filters={s.filters}
		space={s.space}
		projects={s.projects}
		spaces={s.spaces}
		onchange={(f) => vm.setFilters(f)}
		onclose={() => (filtersOpen = false)}
	/>
{/if}

<ContextMenu {menu} onclose={() => (menu = null)} />

<style>
	.task-panel { margin: 0; border-radius: 0; }

	.sep {
		width: 1px;
		height: 22px;
		margin: 0 4px;
		align-self: center;
		flex: none;
		background: var(--line);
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
		padding: 0 var(--workspace-gutter);
		position: relative;
	}
	/* on a wide screen the rows stay as long as they can be read in one look, in the middle of the page */
	.list-col > .scroller {
		padding-inline: max(0px, calc((100% - var(--workspace-content)) / 2));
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
		padding: 0;
	}
	h2 {
		margin: 14px 0 4px;
		padding: 0 8px;
		font-size: 14px;
		font-weight: 650;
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
	@media (max-width: 860px) {
		.list-col {
			padding: 0;
		}
		.list-col > .scroller {
			/* the + is over the end of it */
			padding: 0 var(--workspace-gutter) 100px;
			scrollbar-width: none;
		}
		.phone-filters {
			position: sticky;
			top: 0;
			z-index: 3;
			display: flex;
			align-items: center;
			gap: 8px;
			margin: 0 calc(-1 * var(--workspace-gutter));
			padding: 8px 12px 8px 0;
			border-bottom: 1px solid var(--line);
			background: var(--surface);
		}
		.phone-filters .scroll-row {
			flex: 1;
			min-width: 0;
			gap: 6px;
			padding-left: var(--workspace-gutter);
		}
		.phone-filters :global(.chip) {
			height: 36px;
			padding: 0 12px 0 10px;
			gap: 6px;
			border: 1px solid var(--line);
			background: transparent;
			color: var(--muted);
			font-size: 14px;
		}
		.phone-filters :global(.chip[aria-pressed='true']) {
			border-color: var(--neutral-container);
			background: var(--neutral-container);
			color: var(--text);
			font-weight: 650;
		}
		.phone-filters :global(.chip.round) {
			width: 40px;
			height: 40px;
			padding: 0;
			border: 0;
			background: var(--chip);
			color: var(--text);
		}
		.phone-filters :global(.chip .on) {
			background: var(--accent);
			box-shadow: 0 0 0 2px var(--chip);
		}
		.of-note {
			display: flex;
			align-items: center;
			gap: 8px;
			max-width: 100%;
			min-height: 40px;
			margin-top: 8px;
			padding: 0 12px;
			border: 0;
			border-radius: 999px;
			background: var(--chip);
			font-size: 14px;
			font-weight: 500;
		}
		.of-note span {
			min-width: 0;
			overflow: hidden;
			text-overflow: ellipsis;
			white-space: nowrap;
		}
		.item {
			padding: 0;
		}
		h2,
		h2.first {
			margin: 0;
			padding: 14px 8px 6px;
			font-size: 14px;
		}
	}
</style>
