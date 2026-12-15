<script lang="ts">
	import { onDestroy } from 'svelte';
	import { MediaQuery } from 'svelte/reactivity';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import { dayLabel, deadlineLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import { statusAt } from '$lib/logic/tasks/tasks';
	import { clockLabel, dateLabel, MINUTES_PER_DAY, timeOfMoment, type LocalTime } from '$lib/logic/time';
	import type { TimelineBlock } from '$lib/logic/timeline/dayPlan';
	import Chip from '$lib/ui/components/Chip.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { scopeFrom, taskHref } from '$lib/ui/navigation';
	import { phone, titleGone } from '$lib/ui/phone.svelte';
	import TaskEditor from '$lib/ui/tasks/TaskEditor.svelte';
	import { inList, nextTaskView, otherViews, setTaskView } from '$lib/ui/tasks/taskView.svelte';
	import TaskViews from '$lib/ui/tasks/TaskViews.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import DayPicker from './DayPicker.svelte';
	import TimelineTask from './TimelineTask.svelte';
	import { TimelineViewModel } from './TimelineViewModel.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	/**
	 * A day from the top down (TimelineScreen.kt), a view of Tasks beside its list and its board (taskView): what is to be
	 * done at any time, then the tasks with a time on a line, each as long as it takes, with the free time between them
	 * and where now is. Every space together, or the space or project picked, as Tasks. A wide window has two halves: the
	 * month, with the task picked under it (TimelineTask), and the day's line; narrower, the task picked comes in front,
	 * as Tasks' does.
	 */
	const { app, toast } = shell();
	const vm = new TimelineViewModel(app);
	onDestroy(() => vm.dispose());
	const scope = $derived(scopeFrom(page.url));
	$effect(() => vm.show(scope));
	/** [id] opened whole, in Tasks' list. */
	const listHref = (id: TaskId) => inList(taskHref(scope, id));
	const s = $derived(vm.uiState);
	/** Where the day is of, when it is of a space or a project: "Nothing to do in Thesis". */
	const place = $derived.by(() => {
		if (s.showingAll || scope.space == null) return null;
		if (scope.inbox) return 'Inbox';
		if (scope.project) return s.projectNames.get(scope.project) ?? null;
		return s.spaces.get(scope.space)?.name ?? null;
	});
	const plan = $derived(s.plan);
	const isToday = $derived(plan.day === s.today);
	const nowTime = $derived(timeOfMoment(s.now));
	// a day gone by is its date, not "Overdue"
	const title = $derived(plan.day < s.today ? dateLabel(plan.day) : dayLabel(plan.day, s.today));

	/** "Wed 25 Nov · 5 to do, 2 done · 4 h 15 min planned". */
	const summary = $derived.by(() => {
		// the date, unless the title says it
		const parts = plan.day === s.today || plan.day === s.today + 1 ? [dateLabel(plan.day)] : [];
		parts.push(plan.isEmpty ? 'Nothing planned' : plan.done === 0 ? `${plan.open} to do` : plan.open === 0 ? `All ${plan.done} done` : `${plan.open} to do, ${plan.done} done`);
		if (plan.plannedMinutes > 0) parts.push(`${durationLabel(plan.plannedMinutes)} planned`);
		return parts.join(' · ');
	});

	/** A time of the day after, when a task goes on past midnight, is said as it is on the clock. */
	const clock = (t: LocalTime) => clockLabel(t % MINUTES_PER_DAY);
	/** "9:00" of "9:00 AM", for a line that has the whole time too. */
	const short = (t: LocalTime) => clock(t).slice(0, -3);
	const half = (t: LocalTime) => clock(t).slice(-2);

	/** How long a block is drawn: a moment is round, a task grows with what it takes. */
	const height = (b: TimelineBlock) => (b.minutes == null ? 40 : Math.min(220, Math.max(52, b.minutes)));
	const going = (b: TimelineBlock) => isToday && !b.task.done && b.minutes != null && nowTime >= b.start && nowTime < b.end;
	const span = $derived.by(() => {
		const blocks = plan.blocks;
		if (blocks.length === 0) return '';
		// one that goes on past midnight ends tomorrow: the day's line says when it starts
		const last = Math.max(...blocks.map((b) => (b.end < MINUTES_PER_DAY ? b.end : b.start)));
		return `${clock(blocks[0].start)} – ${clock(last)}`;
	});

	async function toggle(t: Task) {
		const undo = await vm.toggle(t.id);
		if (undo) toast(t.recurrence ? `“${t.title}” moved to its next date` : `Completed “${t.title}”`, undo);
	}

	let collapsed = $state(false);

	// ---- a wide window: the month and the task picked on one half, the day on the other ----
	/** Narrower (and on a phone) the month opens under the title, and the task picked comes in front: where Tasks has its own in the centre. */
	const wide = new MediaQuery('min-width: 1181px', false);
	const selectedId = $derived((page.url.searchParams.get('task') as TaskId | null) || null);
	$effect(() => vm.select(selectedId));

	/** Shows [id] beside the day, or nothing: kept in the address, as Tasks keeps its own. */
	function select(id: TaskId | null) {
		const u = new URL(page.url);
		if (id) u.searchParams.set('task', id);
		else u.searchParams.delete('task');
		void goto(u.pathname + u.search, { replaceState: true, keepFocus: true, noScroll: true });
	}

	/** A task's words clicked: shown beside the day, or in front of it (clicked again, no longer); with a key held, its link to Tasks. */
	function pick(e: MouseEvent, id: TaskId) {
		if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		select(selectedId === id ? null : id);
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

	/** V goes to the next view of Tasks; Esc closes the task picked, E edits it, as in Tasks. */
	function onKeydown(e: KeyboardEvent) {
		if (editing || confirm || e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
		const el = e.target as HTMLElement | null;
		if (el && (['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.isContentEditable)) return;
		if (document.querySelector('dialog[open]')) return;
		if (e.key === 'v') {
			e.preventDefault();
			setTaskView(nextTaskView('timeline'));
			return;
		}
		const t = s.selected?.task;
		if (!t) return;
		if (e.key === 'Escape') select(null);
		else if (e.key === 'e') {
			e.preventDefault();
			editing = t;
		}
	}
</script>

<svelte:window onkeydown={onKeydown} />

<PageHeader {title} subtitle={s.loaded ? summary : ''} {collapsed} rows={wide.current ? undefined : days} more={phone.current ? otherViews('timeline') : []}>
	<!-- the row of chips the list and the board have too, of the same height: here the days, a step at a time -->
	{#snippet tabs()}
		<Chip icon="chevronLeft" label="Previous day" onclick={() => vm.pick(plan.day - 1)} />
		<Chip pressed={isToday} onclick={() => vm.pick(s.today)}>Today</Chip>
		<Chip pressed={plan.day === s.today + 1} onclick={() => vm.pick(s.today + 1)}>Tomorrow</Chip>
		<Chip icon="chevronRight" label="Next day" onclick={() => vm.pick(plan.day + 1)} />
	{/snippet}
	{#snippet actions()}
		<!-- the eye: the day of every space, whatever is chosen in the sidebar (kept, as on the phone since 0.27) -->
		{#if scope.space != null || s.showingAll}
			<Chip icon="eye" label={s.showingAll ? 'Restore the sidebar choice' : 'Show all spaces on Timeline'} pressed={s.showingAll} onclick={() => void vm.setShowAll(!s.showingAll)} />
		{/if}
		<!-- on a phone the views are in the ⋯ (PageHeader) -->
		{#if !phone.current}<TaskViews view="timeline" />{/if}
	{/snippet}
</PageHeader>

{#snippet days()}
	<DayPicker shown={plan.day} today={s.today} openOn={s.openOn} onpick={(d) => vm.pick(d)} />
{/snippet}

<div class="panel" class:split={wide.current}>
	{#if wide.current}
		<aside class="side" aria-label="Calendar and task">
			<section class="month" aria-label="Calendar">
				<DayPicker calendar shown={plan.day} today={s.today} openOn={s.openOn} onpick={(d) => vm.pick(d)} />
			</section>
			{#if s.selected}
				{@render picked(false)}
			{:else if s.loaded}
				<p class="pick"><Icon name="info" size={18} />Click a task of the day to see it here.</p>
			{/if}
		</aside>
	{/if}
	<!-- svelte-ignore a11y_no_noninteractive_tabindex (it scrolls, and has nothing else to hold the keyboard when the day is empty) -->
	<div class="scroll" tabindex="0" role="region" aria-label={`Plan of ${dateLabel(plan.day)}`} data-ready={s.loaded ? 'true' : undefined} onscroll={(e) => (collapsed = titleGone(e.currentTarget, collapsed))}>
		{#if s.loaded}
			{#if plan.isEmpty && plan.blocks.length === 0}
				<p class="empty">Nothing to do {place ? `in ${place} ` : ''}on this day.<br />A task with a day and a time shows here as a block: “tomorrow 9am ~1h”.</p>
			{:else}
				<div class="columns" class:both={plan.anytime.length > 0}>
					{#if plan.anytime.length > 0}
						<section aria-label="Anytime">
							<h2>Anytime <span>{plan.anytime.length}</span></h2>
							<ul>
								{#each plan.anytime as t (t.id)}
									<li class="any" class:done={t.done} class:selected={t.id === selectedId} style={spaceStyle(s.spaces.get(t.space))}>
										{@render tick(t)}
										<a class="words" href={listHref(t.id)} aria-current={t.id === selectedId ? 'true' : undefined} onclick={(e) => pick(e, t.id)}>
											<span class="title">{t.title}</span>
											<span class="meta">
												{@render where(t)}
												{#if t.day != null && t.day < plan.day}
													<span class="late"><Icon name="calendar" size={14} />Overdue · {dateLabel(t.day)}</span>
												{:else if t.day == null && t.deadline != null}
													<span class:late={t.deadline < plan.day}>
														<Icon name="deadline" size={14} />{t.deadline < plan.day ? `Deadline passed · ${deadlineLabel(t)}` : `Deadline today${t.deadlineTime ? `, ${t.deadlineTime}` : ''}`}
													</span>
												{/if}
												{#if t.durationMinutes}<span><Icon name="hourglass" size={14} />{durationLabel(t.durationMinutes)}</span>{/if}
											</span>
										</a>
									</li>
								{/each}
							</ul>
						</section>
					{/if}
					<section aria-label="Timeline">
						{#if plan.blocks.length > 0}
							<h2>Timeline <span>{span}</span></h2>
							<ul class="line">
								{#each plan.timeline as item, i (item.kind === 'block' ? item.task.id : `${item.kind}-${i}`)}
									{#if item.kind === 'block'}
										{@const t = item.task}
										{@const on = going(item)}
										<li class="block" class:done={t.done} class:going={on} class:elsewhere={item.elsewhere} class:selected={t.id === selectedId} style={spaceStyle(s.spaces.get(t.space))} style:--tall={`${height(item)}px`}>
											<div class="times">
												<span>{short(item.start)}<small>{half(item.start)}</small></span>
												{#if item.minutes != null && height(item) >= 72}<span class="end">{short(item.end)}<small>{half(item.end)}</small></span>{/if}
											</div>
											<div class="track" aria-hidden="true">
												<span class="pill">
													{#if on}<span class="gone" style:height={`${Math.max(8, (100 * (nowTime - item.start)) / item.minutes!)}%`}></span>{/if}
													<!-- the space's initial: with every space here, it tells them apart at a glance -->
													<span class="mark">{#if t.done}<Icon name="check" size={18} strokeWidth={3} />{:else}{[...(s.spaces.get(t.space)?.name ?? '')][0]?.toLocaleUpperCase() ?? ''}{/if}</span>
												</span>
											</div>
											<a class="words" href={listHref(t.id)} aria-current={t.id === selectedId ? 'true' : undefined} onclick={(e) => pick(e, t.id)}>
												<span class="title">{t.title}</span>
												<span class="span">{item.minutes != null ? `${short(item.start)} – ${clock(item.end)} · ${durationLabel(item.minutes)}` : clock(item.start)}</span>
												{#if on}<span class="now-left">Now · {durationLabel(item.end - nowTime)} left</span>{/if}
												<span class="meta">
													{@render where(t)}
													{#if item.overlaps}<span class="late"><Icon name="warning" size={14} />Overlaps</span>{/if}
												</span>
											</a>
											<!-- one outside what is shown is there for the time it takes: ticked where it is shown -->
											{#if !item.elsewhere}{@render tick(t)}{/if}
										</li>
									{:else if item.kind === 'free'}
										<li class="free" style:--tall={`${Math.min(72, Math.max(36, item.minutes / 3))}px`}>
											<div class="track" aria-hidden="true"></div>
											<span class="words"><Icon name="hourglass" size={14} />{durationLabel(item.minutes)} free</span>
										</li>
									{:else}
										<li class="now" aria-label={`Now, ${clock(item.time)}`}>
											<span class="times" aria-hidden="true">{short(item.time)}</span>
											<span class="track" aria-hidden="true"><span class="spot"></span></span>
											<span class="rule" aria-hidden="true"></span>
										</li>
									{/if}
								{/each}
							</ul>
						{:else}
							<p class="none">No times on this day yet. Give a task a time (“9am ~1h”) and it goes on the timeline, from the top of the day down.</p>
						{/if}
					</section>
				</div>
			{/if}
		{/if}
	</div>
</div>

{#snippet picked(front: boolean)}
	{@const d = s.selected!}
	<TimelineTask
		detail={d}
		{front}
		today={s.today}
		reminderLead={s.reminderLead}
		onclose={() => select(null)}
		onedit={() => (editing = d.task)}
		ondelete={() => remove(d.task)}
		ontoggle={() => toggle(d.task)}
		onstart={() => void vm.setStarted(d.task.id, !d.task.started)}
		ontomorrow={() => void vm.moveToTomorrow(d.task.id)}
		listHref={listHref(d.task.id)}
	/>
{/snippet}

<!-- no room beside the day: the task picked in front of it, as Tasks' in the centre (on a phone a sheet from the bottom) -->
{#if !wide.current && s.selected}
	<Dialog open label={s.selected.task.title} onclose={() => select(null)} plain={!phone.current}>
		{@render picked(true)}
	</Dialog>
{/if}

{#if editing}
	<TaskEditor
		task={editing}
		spaces={s.all.spaces}
		projects={s.all.projects}
		places={s.all.places}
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

{#snippet tick(t: Task)}
	<button
		class="tick"
		class:progress={statusAt(t, s.now) === 'InProgress'}
		aria-label={`${t.done ? 'Reopen' : 'Complete'} “${t.title}”`}
		onclick={() => toggle(t)}
	>
		{#if t.done}<Icon name="check" size={14} strokeWidth={3} />{/if}
	</button>
{/snippet}

{#snippet where(t: Task)}
	{@const project = t.projectId ? s.projectNames.get(t.projectId) : undefined}
	{@const parent = s.parentTitles.get(t.id)}
	<span class="space"><span class="dot"></span>{s.spaces.get(t.space)?.name ?? ''}</span>
	{#if project}<span class="space"><Icon name={projectIconName(t.projectId ? s.projectIcons.get(t.projectId) : null)} size={14} />{project}</span>{/if}
	{#if parent}<span><Icon name="subtask" size={14} />Part of “{parent}”</span>{/if}
	{#if t.prio < 4}<span class="prio"><Icon name="flag" size={14} />{prioMarks(t.prio)}</span>{/if}
{/snippet}

<style>
	.scroll {
		flex: 1;
		min-width: 0;
		overflow-y: auto;
		padding: 12px 28px 40px;
		scrollbar-width: thin;
		outline: none;
	}
	.scroll:focus-visible {
		box-shadow: inset 0 0 0 2px var(--outline);
	}
	.columns {
		max-width: 760px;
		margin: 0 auto;
	}
	h2 {
		margin: 20px 0 8px;
		font-size: 14px;
		font-weight: 700;
	}
	h2 span {
		font-weight: 400;
		color: var(--muted);
		margin-left: 4px;
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
	}
	a {
		color: inherit;
		text-decoration: none;
	}
	.any {
		display: flex;
		align-items: flex-start;
		gap: 14px;
		padding: 2px 8px 2px 4px;
		border-bottom: 1px solid var(--line);
	}
	.any .tick {
		margin-top: 8px;
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 3px;
		border-radius: 14px;
	}
	/* a task is a box with room around its words: the pointer on it fills it faintly */
	a.words {
		transition: background-color 0.12s ease;
	}
	a.words:hover {
		background: var(--chip);
	}
	.any .words {
		margin-left: -6px;
		padding: 9px 12px 11px;
	}
	.title {
		font-size: 16px;
		line-height: 22px;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	/* outside what is shown: there for the time it takes, out of the way; a clash still reads */
	.block.elsewhere .title {
		font-weight: 400;
		color: var(--faint);
	}
	.block.elsewhere .pill {
		opacity: 0.4;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.meta {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 4px 12px;
		font-size: 13px;
		color: var(--muted);
	}
	.meta > :global(span) {
		display: flex;
		align-items: center;
		gap: 4px;
	}
	.space {
		color: var(--ink);
		font-weight: 500;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: var(--main);
	}
	.prio {
		font-weight: 500;
	}
	.late {
		color: var(--danger);
		font-weight: 500;
	}
	.tick {
		position: relative;
		width: 24px;
		height: 24px;
		border-radius: 50%;
		border: 2px solid var(--main);
		background: var(--tint);
		padding: 0;
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		color: #fff;
	}
	/* a finger's room around the circle */
	.tick::after {
		content: '';
		position: absolute;
		inset: -10px;
		border-radius: 50%;
	}
	.tick:hover {
		background: color-mix(in srgb, var(--main) 25%, var(--tint));
	}
	.tick.progress {
		background: linear-gradient(90deg, var(--main) 50%, var(--tint) 50%);
	}
	.done .tick {
		background: var(--main);
	}

	/* the day's line: the times on the left, the track the tasks hang on, the words */
	.line {
		--times: 56px;
		--track: 52px;
	}
	.block,
	.free,
	.now {
		display: flex;
	}
	.block {
		min-height: calc(var(--tall) + 12px);
		padding-right: 4px;
	}
	.times {
		width: var(--times);
		flex: none;
		display: flex;
		flex-direction: column;
		justify-content: space-between;
		align-items: flex-end;
		/* the start, the space's initial and the title on one line */
		padding: 12px 0 12px;
		font-size: 14px;
		line-height: 16px;
		font-weight: 700;
		font-variant-numeric: tabular-nums;
	}
	.times small {
		display: block;
		font-size: 10px;
		line-height: 12px;
		font-weight: 400;
		opacity: 0.7;
		text-align: right;
	}
	.times .end {
		font-weight: 500;
		color: var(--faint);
	}
	.done .times {
		color: var(--faint);
	}
	.track {
		position: relative;
		width: var(--track);
		flex: none;
		display: flex;
		justify-content: center;
		align-items: flex-start;
	}
	.track::before {
		content: '';
		position: absolute;
		top: 0;
		bottom: 0;
		left: calc(50% - 1px);
		border-left: 2px solid var(--line);
	}
	.line > li:first-child .track::before {
		top: 16px;
	}
	.line > li:last-child .track::before {
		bottom: auto;
		height: 16px;
	}
	.line > li:only-child .track::before {
		display: none;
	}
	.pill {
		position: relative;
		width: 40px;
		height: var(--tall);
		border-radius: 20px;
		overflow: hidden;
		background: var(--main);
	}
	.done .pill,
	.going .pill {
		background: var(--tint);
	}
	.gone {
		position: absolute;
		inset: 0 0 auto;
		background: var(--main);
	}
	.mark {
		position: relative;
		width: 40px;
		height: 40px;
		display: flex;
		align-items: center;
		justify-content: center;
		color: #fff;
		font-size: 15px;
		font-weight: 700;
	}
	.done .mark {
		color: var(--ink);
	}
	/* on the part that has gone, or under it where little has: readable on both */
	.going .mark {
		color: #fff;
		text-shadow: 0 0 3px var(--dark);
	}
	.block .words {
		padding: 9px 12px 11px;
		margin-bottom: 8px;
	}
	.block .tick {
		margin: 8px 2px 0 8px;
	}
	.span {
		font-size: 13px;
		color: var(--muted);
	}
	.now-left {
		font-size: 13px;
		font-weight: 700;
		color: var(--ink);
	}
	.free {
		height: var(--tall);
		padding-left: var(--times);
		align-items: center;
		font-size: 13px;
		color: var(--faint);
	}
	.free .track {
		align-self: stretch;
	}
	.free .track::before {
		border-left: 2px dashed var(--handle);
	}
	.free .words {
		flex-direction: row;
		align-items: center;
		gap: 6px;
		/* under the titles, inside their boxes */
		padding-left: 12px;
	}
	.now {
		height: 32px;
		align-items: center;
		color: var(--danger);
	}
	.now .times {
		padding: 0;
		font-size: 13px;
	}
	.now .track {
		align-self: stretch;
		align-items: center;
	}
	.spot {
		position: relative;
		width: 12px;
		height: 12px;
		border-radius: 50%;
		background: var(--danger);
		box-shadow: 0 0 0 2px var(--surface);
	}
	.rule {
		flex: 1;
		height: 2px;
		border-radius: 1px;
		background: var(--danger);
	}
	.empty,
	.none {
		color: var(--muted);
		line-height: 1.5;
	}
	.empty {
		padding: 64px 24px;
		text-align: center;
		font-size: 16px;
	}
	.none {
		margin-top: 26px;
	}
	/* a task picked: an edge of its space's colour round its words, as a card of the board */
	.selected > .words {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.selected .title {
		font-weight: 700;
	}
	/* a wide window: the month and the task picked on the left half, the day on the right one */
	.split .side {
		flex: 0 0 50%;
		max-width: 50%;
		min-width: 0;
		box-sizing: border-box;
		overflow-y: auto;
		padding: 12px 20px 14px 24px;
		display: flex;
		flex-direction: column;
		gap: 12px;
		/* on a very wide window the month keeps the size of a calendar, in the middle of its half */
		align-items: center;
		border-right: 1px solid var(--line);
		scrollbar-width: thin;
	}
	/* the half scrolls: what is in it keeps its height (a long task's detail goes on under the month) */
	.side > :global(*) {
		flex: none;
		box-sizing: border-box;
		width: 100%;
		max-width: 500px;
	}
	.month {
		padding: 8px 14px 10px;
		border-radius: 24px;
		border: 1px solid color-mix(in srgb, var(--outline) 45%, transparent);
	}
	.pick {
		margin: 0;
		padding: 16px 18px;
		border-radius: 20px;
		border: 1.5px dashed var(--handle);
		color: var(--muted);
		font-size: 15px;
		line-height: 1.45;
		display: flex;
		gap: 10px;
		align-items: flex-start;
	}
	.split .scroll {
		padding: 12px 24px 40px;
	}
	.split .columns {
		max-width: 640px;
	}
	@media (max-width: 860px) {
		.scroll {
			padding: 4px 16px 32px;
			scrollbar-width: none;
		}
	}
</style>
