<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import type { CalendarEntry } from '$lib/logic/calendar/calendar';
	import { clockLabel, dateLabel, monthName, partsOf, type LocalDate, type LocalTime } from '$lib/logic/time';
	import Chip from '$lib/ui/components/Chip.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import TaskHeader from '$lib/ui/tasks/TaskHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { scopeFrom } from '$lib/ui/navigation';
	import TaskDetail from '$lib/ui/tasks/TaskDetail.svelte';
	import TaskEditor from '$lib/ui/tasks/TaskEditor.svelte';
	import { nextTaskView, setTaskView } from '$lib/ui/tasks/taskView.svelte';
	import { CalendarViewModel, type CalendarMode } from './CalendarViewModel.svelte';
	import MonthGrid from './MonthGrid.svelte';
	import WeekGrid from './WeekGrid.svelte';

	/**
	 * Tasks as a calendar, a view of Tasks on a computer beside its list and its board (taskView; the phone has the
	 * Timeline there): a month, or a week by the hour, with the tasks of the space or project picked on their days, the
	 * days they repeat on and the days they are due by. A task is dragged to another day (or hour), with Undo; a click on
	 * an empty day (or hour) writes a task there in Add; a task clicked opens beside it, or in the centre, as in Tasks.
	 */
	const { app, toast, openAdd } = shell();
	const vm = new CalendarViewModel(app);
	onDestroy(() => vm.dispose());
	const scope = $derived(scopeFrom(page.url));
	$effect(() => vm.show(scope));
	const s = $derived(vm.uiState);

	const title = $derived.by(() => {
		const { year, month } = partsOf(s.start);
		if (s.mode === 'month') return `${monthName(month, true)} ${year}`;
		// a week across two months says both
		const end = partsOf(s.start + 6);
		if (end.month === month) return `${monthName(month, true)} ${year}`;
		return end.year === year ? `${monthName(month)} – ${monthName(end.month)} ${year}` : `${monthName(month)} ${year} – ${monthName(end.month)} ${end.year}`;
	});
	const subtitle = $derived.by(() => {
		const todo = s.open === 0 ? 'Nothing to do' : `${s.open} to do`;
		return s.mode === 'week' ? `${dateLabel(s.start)} – ${dateLabel(s.start + 6)} · ${todo}` : todo;
	});

	// ---- the task picked: opens in the centre dialog ----
	const selectedId = $derived((page.url.searchParams.get('task') as TaskId | null) || null);
	$effect(() => vm.select(selectedId));

	/** Shows [id], or nothing: kept in the address, as Tasks keeps its own. */
	function select(id: TaskId | null) {
		const u = new URL(page.url);
		if (id) u.searchParams.set('task', id);
		else u.searchParams.delete('task');
		void goto(u.pathname + u.search, { replaceState: true, keepFocus: true, noScroll: true });
	}

	/** An entry clicked: its task shown (clicked again, no longer). */
	function pick(e: CalendarEntry) {
		select(selectedId === e.task.id ? null : e.task.id);
	}

	async function move(t: Task, day: LocalDate, time?: LocalTime | null) {
		const undo = await vm.move(t, day, time);
		if (!undo) return;
		const at = time === undefined ? '' : time == null ? ', no time' : `, ${clockLabel(time)}`;
		toast(`Moved “${t.title}” to ${dateLabel(day)}${at}`, undo);
	}

	function add(day: LocalDate, time?: LocalTime) {
		openAdd('task', { day, time: time ?? null });
	}

	async function toggle(t: Task) {
		const undo = await vm.toggle(t.id);
		if (undo) toast(t.recurrence ? `“${t.title}” moved to its next date` : `Completed “${t.title}”`, undo);
	}

	let editing = $state.raw<Task | null>(null);
	let confirm = $state.raw<null | { title: string; message: string; choices: { label: string; danger?: boolean; action: () => void }[] }>(null);

	/** Deletes [t], asking about its subtasks, with Undo. */
	function remove(t: Task) {
		const run = async (tree: boolean) => {
			select(null);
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

	function setView(m: CalendarMode) {
		vm.setMode(m);
	}

	/** V goes to the next view of Tasks; ← and → to the month or week before and after, T to today's; Esc closes the task picked, E edits it. */
	function onKeydown(e: KeyboardEvent) {
		if (editing || confirm || e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
		const el = e.target as HTMLElement | null;
		if (el && (['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.isContentEditable)) return;
		if (document.querySelector('dialog[open]')) return;
		const t = s.selected?.task;
		if (e.key === 'v') {
			e.preventDefault();
			setTaskView(nextTaskView('calendar'));
		} else if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
			if (el?.closest('[role="grid"], .week')) return;
			e.preventDefault();
			vm.go(e.key === 'ArrowLeft' ? -1 : 1);
		} else if (e.key === 't') {
			e.preventDefault();
			vm.goToday();
		} else if (e.key === 'Escape' && t) select(null);
		else if (e.key === 'e' && t) {
			e.preventDefault();
			editing = t;
		}
	}
</script>

<svelte:window onkeydown={onKeydown} />

<TaskHeader {title} subtitle={s.loaded ? subtitle : ''} view="calendar" controlsLabel="Calendar range">
	<!-- the month or the week before and after, beside its name (T goes back to today's) -->
	{#snippet lead()}
		<div class="lead steps" role="group" aria-label={s.mode === 'week' ? 'Weeks' : 'Months'}>
			<Chip icon="chevronLeft" label={s.mode === 'week' ? 'Previous week' : 'Previous month'} onclick={() => vm.go(-1)} />
			<Chip icon="chevronRight" label={s.mode === 'week' ? 'Next week' : 'Next month'} onclick={() => vm.go(1)} />
		</div>
	{/snippet}
	<!-- the row of chips the list and the board have too, of the same height: the two calendars -->
	{#snippet controls()}
		<Chip pressed={s.mode === 'month'} onclick={() => setView('month')}>Month</Chip>
		<Chip pressed={s.mode === 'week'} onclick={() => setView('week')}>Week</Chip>
	{/snippet}
</TaskHeader>

<div class="panel calendar-panel">
	<section class="cal" aria-label="Calendar" data-ready={s.loaded ? 'true' : undefined}>
		{#if s.loaded}
			{#if s.mode === 'month'}
				<MonthGrid weeks={s.weeks} start={s.start} today={s.today} entries={s.entries} spaces={s.spaces} {selectedId} onpick={pick} onmove={(t, d) => void move(t, d)} onadd={(d) => add(d)} />
			{:else}
				{#key s.start}
					<WeekGrid monday={s.start} today={s.today} now={s.now} entries={s.entries} spaces={s.spaces} {selectedId} onpick={pick} onmove={(t, d, time) => void move(t, d, time)} onadd={add} />
				{/key}
			{/if}
		{/if}
	</section>
</div>

{#if s.selected}
	{@const d = s.selected}
	<Dialog open label={d.task.title} onclose={() => select(null)} width={780} plain full>
		<TaskDetail
			detail={d}
			today={s.today}
			reminderLead={s.settings.reminderLead}
			onclose={() => select(null)}
			onedit={() => (editing = d.task)}
			ondelete={() => remove(d.task)}
			ontoggle={() => toggle(d.task)}
			ontoggleSub={(t) => toggle(t)}
			onopen={(t) => select(t.id)}
			onaddSub={(text) => void vm.addSubtask(d.task, text)}
			onstart={() => void vm.setStarted(d.task.id, !d.task.started)}
			ontomorrow={() => void vm.moveToTomorrow(d.task.id)}
		/>
	</Dialog>
{/if}

{#if editing}
	<TaskEditor
		task={editing}
		spaces={s.all.spaces}
		projects={s.all.projects}
		notes={s.all.notes}
		allTasks={s.all.tasks}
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

{#if confirm}
	<ConfirmDialog open title={confirm.title} message={confirm.message} choices={confirm.choices} onclose={() => (confirm = null)} />
{/if}

<style>
	.calendar-panel { margin: 0; border-radius: 0; }
	.cal {
		flex: 1 1 640px;
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
		padding: 4px var(--workspace-gutter) 10px;
	}
	.steps {
		display: flex;
		gap: 6px;
		margin-right: 4px;
	}
</style>
