<script lang="ts">
	import { tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { TaskId } from '$lib/data/ids';
	import { personInitials } from '$lib/data/spaces/Space';
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { GROUPING_LABELS, sectionDate, sectionLabel, statsSaid, tasksSaid } from '$lib/logic/pool/labels';
	import { daysOffered } from '$lib/logic/pool/offered';
	import { isDone, type PoolSection } from '$lib/logic/pool/sections';
	import { NO_TASK_FILTERS, prioName } from '$lib/logic/tasks/TaskFilters';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import { plannedOn } from '$lib/logic/tasks/tasks';
	import { dateLabel } from '$lib/logic/time';
	import ContextMenu, { menuTarget, type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import VirtualLines from '$lib/ui/components/VirtualLines.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, placeHref, taskHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import ListTop from '$lib/ui/pool/ListTop.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskBoard from './TaskBoard.svelte';
	import { onBoard, type BoardColumn, type BoardGroup } from './taskBoard';
	import TaskRow from './TaskRow.svelte';
	import TaskSide from './TaskSide.svelte';
	import type { TaskLine } from './TasksViewModel.svelte';
	import { taskView } from './taskView.svelte';

	/** Tasks: what there is to do, as a list in sections or, on a wide window, as a board. */
	const { app, vm, add, openAdd, tasks, tasksList } = shell();
	const list = tasksList();

	const place = $derived(vm.place);
	const openId = $derived((page.url.searchParams.get('task') as TaskId | null) || null);
	const opened = $derived(vm.pool.task(openId));
	/** The task the keyboard is on, without opening it. */
	let cursorId = $state<TaskId | null>(null);
	const activeId = $derived(openId ?? cursorId);

	// an address can ask for a view, and for Add (the manifest's shortcut): once, then it is the user's
	$effect(() => {
		const { searchParams } = page.url;
		const view = searchParams.get('view');
		const adding = searchParams.has('add');
		if (view == null && !adding) return;
		if (view === 'board' || view === 'list') taskView.show(view);
		if (adding) openAdd();
		void goto(taskHref(untrack(() => vm.place), openId), { replace: true, reset: false });
	});

	// what a new task is hidden by is said when it is added
	$effect(() => {
		add.filter = list.filtering ? (t) => list.passes(t) : null;
		return () => (add.filter = null);
	});

	/** On a phone a task open is a step of the way back: Back closes it. */
	function open(id: TaskId | null) {
		if (id == null) cursorId = openId;
		if (id == null && page.state.task) return history.back();
		const step = page.state.task || (phone.current && openId == null);
		void goto(taskHref(place, id), { replace: openId != null || !phone.current, reset: false, state: step ? { task: true } : {} });
	}
	/** The page's width; the list's, in the middle of it, and what a task needs beside it. */
	let width = $state(0);
	const [LIST, BESIDE] = [860, 364];
	/** As chosen; until then a task is beside the list where there is room, and else in the middle. */
	const room = $derived(!list.board && (width - LIST) / 2 >= BESIDE);
	const beside = $derived(taskView.opens != null ? taskView.opens === 'side' : room);
	const toggleOpen = (t: Task) => open(t.id === openId ? null : t.id);

	function focusTask(id: TaskId | null) {
		cursorId = id;
		if (!id) return;
		requestAnimationFrame(() => document.querySelector<HTMLElement>(`[data-task="${CSS.escape(id)}"]`)?.focus({ preventScroll: true }));
	}

	let filtersOpen = $state(false);
	// loaded the first time it opens, then kept
	let FiltersPanel = $state<typeof import('./TaskFiltersPanel.svelte').default | null>(null);
	$effect(() => {
		if (filtersOpen && !FiltersPanel) void import('./TaskFiltersPanel.svelte').then((m) => (FiltersPanel = m.default));
	});

	// ---- what the list, or the board, is divided by ----
	const groupings = $derived<{ value: BoardGroup; label: string }[]>([
		...(list.board ? [{ value: 'status' as const, label: 'Status' }] : []),
		...list.groupings.map((value) => ({ value, label: GROUPING_LABELS[value] }))
	]);
	const grouping = $derived<BoardGroup>(list.board ? list.boardGroup : list.grouping);

	function groupBy(g: BoardGroup) {
		if (list.board) taskView.groupBy(g);
		else if (g !== 'status') list.groupBy(g);
		drawn?.toTop();
	}

	// ---- the list, drawn only where it is seen ----
	let drawn = $state<ReturnType<typeof VirtualLines<TaskLine>>>();
	/** How tall the lines are; on a phone, a task with something in small under it. */
	const size = $derived.by(() => {
		const [title, task] = phone.current ? [49, 71] : [53, 45];
		return (l: TaskLine) => (l.kind === 'title' ? title : task);
	});

	// a task just added comes into sight, and shows where it went
	let shown = $state<TaskId | null>(null);
	$effect(() => {
		const id = add.added;
		if (!id || list.board) return;
		const i = list.indexOf(id);
		if (i < 0) return;
		add.added = null;
		shown = id;
		setTimeout(() => (shown = null), 1600);
		void tick().then(() => drawn?.show(i));
	});

	/** A section's title leads to the project it is of, unless it is the one shown. */
	const leads = (s: PoolSection) => (s.group.by === 'project' && s.group.tag ? placeHref('tasks', { space: place.space, tag: s.group.tag.key }) : null);

	// ---- the board: a task put in another column ----
	async function moveTo(t: Task, c: BoardColumn) {
		const now = tasks.fresh(t);
		const moved = c.put(now);
		if (moved === 'complete') return tasks.toggle(now);
		if (moved) await tasks.move(now, moved, c.label);
	}

	// ---- what can be done to a task without opening it: its ⋯, or the right click ----
	let menu = $state.raw<ContextMenuState | null>(null);
	let menuOf = $state.raw<TaskId | null>(null);
	const armed = $derived(menu ? menuOf : null);

	function onContextMenu(e: MouseEvent) {
		const at = menuTarget(e, '[data-task]');
		if (at && openMenu(at.el.dataset.task as TaskId, at.x, at.y)) e.preventDefault();
	}

	function menuUnder(el: HTMLElement, id: TaskId) {
		const r = el.getBoundingClientRect();
		openMenu(id, r.right, r.bottom + 4);
	}

	function openMenu(id: TaskId, x: number, y: number): boolean {
		const t = vm.pool.task(id);
		const space = t && vm.pool.space(t.space);
		if (!t || !space) return false;
		const now = () => tasks.fresh(t);
		const put = (patch: Partial<Task>) => void tasks.update({ ...now(), ...patch });
		const plan = (day: number | null) => void tasks.update(plannedOn(now(), day, vm.today));
		menuOf = t.id;
		menu = {
			x,
			y,
			label: t.title,
			style: spaceStyle(space),
			items: [
				{ label: 'Open', icon: 'edit', hint: 'Enter', onclick: () => open(t.id) },
				{ label: t.done ? 'Reopen' : 'Complete', icon: t.done ? 'undo' : 'check', hint: 'X', onclick: () => void tasks.toggle(now()) },
				...(t.done ? [] : [{ label: t.started ? 'Back to to-do' : 'In progress', icon: t.started ? 'pause' : 'play', onclick: () => put({ started: !t.started }) }]),
				...(list.board
					? [
							{
								kind: 'group' as const,
								label: 'Move to',
								icon: 'board',
								options: list.columns
									.map((c) => ({ c, on: c.tasks.some((x) => x.id === t.id) }))
									.filter(({ c, on }) => on || c.put(t) != null)
									.map(({ c, on }) => ({ label: c.label, on, onclick: () => void moveTo(now(), c) }))
							}
						]
					: []),
				{ kind: 'rule' },
				{
					kind: 'chips',
					label: 'Date',
					options: [
						...daysOffered(vm.today).map((d) => ({ label: d.label, title: dateLabel(d.day), on: t.day === d.day, onclick: () => plan(d.day) })),
						// a habit without a day would have none to come back on
						...(t.recurrence ? [] : [{ label: 'No date', icon: 'close', title: 'No date', on: t.day == null, onclick: () => plan(null) }])
					]
				},
				{
					kind: 'chips',
					label: 'Priority',
					options: [1, 2, 3, 4].map((p) => ({ label: prioName(p), short: prioMarks(p) || 'None', title: prioName(p), on: t.prio === p, onclick: () => put({ prio: p }) }))
				},
				...(space.people.length === 0
					? []
					: [
							{
								kind: 'group' as const,
								label: 'Who',
								icon: 'person',
								options: [
									{ label: 'Me', badge: vm.initials, on: t.who === ME, onclick: () => put({ who: ME }) },
									...space.people.map((p) => ({ label: p.name, badge: personInitials(p.name), on: t.who === p.name, onclick: () => put({ who: p.name }) }))
								]
							}
						]),
				...(t.noteId ? [{ label: 'Open its note', icon: 'noteDoc', onclick: () => void goto(noteHref(t.noteId!)) }] : []),
				{ kind: 'rule' },
				{ label: 'Delete', icon: 'trash', hint: 'Del', danger: true, onclick: () => tasks.remove(now(), () => openId === t.id && open(null)) }
			]
		};
		return true;
	}

	// ---- the keyboard ----
	/** The cards of the board as they are drawn, column by column (a long column shows its first ones). */
	const grid = () =>
		[...document.querySelectorAll<HTMLElement>('[data-column]')].map((c) => [...c.querySelectorAll<HTMLElement>('[data-task]')].map((el) => el.dataset.task as TaskId));

	/** The task after [id] in the list, or in its column (or before it, for the last): where the keyboard goes when [id] leaves. */
	function neighbourOf(id: TaskId): TaskId | null {
		for (const keys of list.board ? grid() : [list.lines.filter((l) => l.kind === 'task').map((l) => l.key as TaskId)]) {
			const at = keys.indexOf(id);
			if (at >= 0) return keys[at + 1] ?? keys[at - 1] ?? null;
		}
		return null;
	}

	const here = (id: TaskId) => (list.board ? onBoard(list.columns, id) : list.indexOf(id) >= 0);

	/** After [action] on the task the keyboard is on: if it has left (completed, deleted), the next one has it. */
	async function thenNext(id: TaskId, action: () => Promise<unknown> | void) {
		const next = neighbourOf(id);
		await action();
		// the list follows the database a moment later; a task that stays (a habit's next date) keeps the keyboard
		for (let i = 0; i < 20 && here(id); i++) await new Promise((r) => setTimeout(r, 25));
		if (activeId !== id || here(id)) return;
		if (openId === id) open(next);
		else focusTask(next);
	}

	function move(step: number) {
		const all = list.lines.flatMap((l, i) => (l.kind === 'task' ? [{ id: l.task.id, i }] : []));
		if (all.length === 0) return;
		const at = all.findIndex((x) => x.id === activeId);
		const next = all[Math.min(all.length - 1, Math.max(0, at < 0 ? 0 : at + step))];
		drawn?.show(next.i);
		if (openId) open(next.id);
		else focusTask(next.id);
	}

	/** On the board: up and down its column, or to the next column with cards ([dx]), as high as it can. */
	function moveOnBoard(dx: number, dy: number) {
		const go = (id: TaskId) => (openId ? open(id) : focusTask(id));
		const cards = grid();
		const col = cards.findIndex((keys) => activeId != null && keys.includes(activeId));
		if (col < 0) {
			const first = cards.find((keys) => keys.length > 0)?.[0];
			if (first) go(first);
			return;
		}
		const at = cards[col].indexOf(activeId!);
		if (dx === 0) return go(cards[col][Math.min(cards[col].length - 1, Math.max(0, at + dy))]);
		for (let c = col + dx; c >= 0 && c < cards.length; c += dx) if (cards[c].length > 0) return go(cards[c][Math.min(at, cards[c].length - 1)]);
	}

	function onkeydown(e: KeyboardEvent) {
		const el = e.target as HTMLElement;
		if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
		if (document.querySelector('dialog[open]')) return;
		if (el.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName)) {
			// out of the open task's line, then out of the task
			if (e.key === 'Escape' && el.closest('.side')) el.blur();
			return;
		}
		// a button or a link has its own Enter and space
		const own = el.closest('button, a, [role="toolbar"]') != null;
		const t = opened ?? vm.pool.task(cursorId);
		const by = {
			j: () => (list.board ? moveOnBoard(0, 1) : move(1)),
			ArrowDown: () => (list.board ? moveOnBoard(0, 1) : move(1)),
			k: () => (list.board ? moveOnBoard(0, -1) : move(-1)),
			ArrowUp: () => (list.board ? moveOnBoard(0, -1) : move(-1)),
			ArrowLeft: () => list.board && !own && moveOnBoard(-1, 0),
			ArrowRight: () => list.board && !own && moveOnBoard(1, 0),
			v: () => !phone.current && taskView.show(list.board ? 'list' : 'board'),
			Escape: () => (openId ? open(null) : (cursorId = null)),
			x: () => t && void thenNext(t.id, () => tasks.toggle(t)),
			' ': () => t && !own && void thenNext(t.id, () => tasks.toggle(t)),
			Enter: () => t && !own && open(t.id),
			e: () => t && open(t.id),
			t: () => t && void tasks.tomorrow(t),
			m: () => {
				const card = t && document.querySelector<HTMLElement>(`[data-task="${CSS.escape(t.id)}"]`);
				if (card) menuUnder(card.querySelector<HTMLElement>('.title') ?? card, t.id);
			},
			Delete: () => t && void thenNext(t.id, () => tasks.remove(t)),
			Backspace: () => t && void thenNext(t.id, () => tasks.remove(t))
		}[e.key];
		if (!by) return;
		if (own && (e.key === ' ' || e.key === 'Enter')) return;
		e.preventDefault();
		by();
	}
</script>

<svelte:window {onkeydown} />

{#snippet switcher()}
	<div class="views" role="group" aria-label="View">
		{#each [{ value: 'list', label: 'List', icon: 'tasks' }, { value: 'board', label: 'Board', icon: 'board' }] as const as v (v.value)}
			<button aria-pressed={(v.value === 'board') === list.board} title={`${v.label} (V)`} onclick={() => taskView.show(v.value)}><Icon name={v.icon} size={16} />{v.label}</button>
		{/each}
	</div>
{/snippet}

{#snippet empty()}
	<div class="nothing-here">
		{#if list.filtering}
			<p>Nothing that the filters let through.</p>
			<button class="pill" onclick={() => (list.filters = NO_TASK_FILTERS)}>Take the filters off</button>
		{:else if vm.pool.tasks.length === 0}
			<p>Nothing to do yet. Add a task as you would say it:</p>
			<ul>
				{#each ['Call grandma tomorrow at 18', 'Buy milk #groceries', 'Water the plants every week'] as words (words)}<li>{words}</li>{/each}
			</ul>
		{:else}
			<p>Nothing here.</p>
		{/if}
	</div>
{/snippet}

<div class="page" bind:clientWidth={width}>
	<div class="column">
		<ListTop
			section="tasks"
			said={statsSaid(list.here)}
			views={phone.current ? undefined : switcher}
			chipsLabel="Grouped by"
			filtering={list.filtering}
			onfilters={() => (filtersOpen = true)}
		>
			{#snippet chips()}
				{#each groupings as g (g.value)}
					<button class="pill" aria-pressed={g.value === grouping} onclick={() => groupBy(g.value)}>{g.label}</button>
				{/each}
			{/snippet}
		</ListTop>

		{#if list.board}
			<TaskBoard
				columns={list.columns}
				group={list.boardGroup}
				pool={vm.pool}
				{place}
				selectedId={activeId}
				{armed}
				today={vm.today}
				now={vm.now}
				onopen={toggleOpen}
				ontoggle={(t) => void tasks.toggle(t)}
				onmove={(t, c) => void moveTo(t, c)}
				onadd={openAdd}
				onmenu={menuUnder}
				oncontextmenu={onContextMenu}
			/>
		{:else}
			<VirtualLines bind:this={drawn} lines={list.lines} {size} label="Tasks" role="listbox" {empty} oncontextmenu={onContextMenu}>
				{#snippet row(l)}
					{#if l.kind === 'title'}
						{@const label = sectionLabel(l.section, vm.today)}
						{@const date = sectionDate(l.section, vm.today)}
						{@const href = leads(l.section)}
						<h2 class:late={label === 'Overdue'}>
							{#if isDone(l.section)}
								<button aria-expanded={list.doneShown} onclick={() => (list.doneShown = !list.doneShown)}>{label}<Icon name={list.doneShown ? 'chevronUp' : 'chevronDown'} size={17} /></button>
							{:else if href}<a {href}>{label}</a>
							{:else}{label}{/if}
							{#if date}<small>{date}</small>{/if}
							<span aria-label={tasksSaid(l.section.tasks.length)}>{l.section.tasks.length}</span>
						</h2>
					{:else}
						{@const t = l.task}
						{@const space = vm.pool.space(t.space)}
						{#if space}
							<div class:shown={t.id === shown}>
								<TaskRow
									task={t}
									{space}
									today={vm.today}
									now={vm.now}
									withDay={isDone(l.section) || sectionDate(l.section, vm.today) == null}
									name={l.section.group.by === 'project' || place.tag != null ? null : vm.pool.nameOf(t)}
									progress={vm.pool.progressOf(t.id)}
									priority={l.section.group.by !== 'priority'}
									person={l.section.group.by !== 'person'}
									selected={t.id === activeId}
									armed={t.id === armed}
									onopen={() => toggleOpen(t)}
									ontoggle={() => void tasks.toggle(t)}
									onmenu={phone.current ? undefined : (el) => menuUnder(el, t.id)}
								/>
							</div>
						{/if}
					{/if}
				{/snippet}
			</VirtualLines>
		{/if}
	</div>
	<TaskSide task={opened} {beside} {room} onplace={(at) => taskView.openAt(at)} onclose={() => open(null)} onopen={(id) => open(id)} />
</div>

{#if FiltersPanel}<FiltersPanel open={filtersOpen} {list} onclose={() => (filtersOpen = false)} />{/if}
<ContextMenu {menu} onclose={() => (menu = null)} />

<style>
	.page {
		position: relative;
		flex: 1;
		min-height: 0;
		display: flex;
	}
	.column {
		position: relative;
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.views {
		display: flex;
		gap: 2px;
		padding: 3px;
		border-radius: 999px;
		background: var(--chip);
		flex: none;
	}
	.views button {
		height: 30px;
		padding: 0 13px 0 10px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--muted);
		font-size: 13.5px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.views button[aria-pressed='true'] {
		background: var(--elevated);
		color: var(--text);
		font-weight: 600;
		box-shadow: 0 1px 3px rgba(34, 26, 19, 0.14);
	}
	h2.late {
		color: var(--danger);
	}
	h2 a {
		text-decoration: none;
	}
	h2 a:hover {
		text-decoration: underline;
		text-underline-offset: 4px;
	}
	h2 button {
		padding: 0;
		border: 0;
		background: none;
		font: inherit;
		display: flex;
		align-items: center;
		gap: 5px;
	}
	.shown {
		border-radius: 10px;
		animation: shown 1.6s ease-out;
	}
	@keyframes shown {
		from {
			background: var(--neutral-container);
		}
	}
</style>
