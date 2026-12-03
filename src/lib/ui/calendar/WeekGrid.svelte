<script lang="ts">
	import { onMount } from 'svelte';
	import type { SpaceId } from '$lib/data/ids';
	import type { Space } from '$lib/data/spaces/Space';
	import type { Task } from '$lib/data/tasks/Task';
	import { layoutDay, type CalendarEntry } from '$lib/logic/calendar/calendar';
	import { clockLabel, dateLabel, dayOfMoment, MINUTES_PER_DAY, partsOf, timeOfMoment, weekdayName, type LocalDate, type LocalDateTime, type LocalTime } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import CalendarItem from './CalendarItem.svelte';

	/**
	 * A week by the hour (Tasks' Calendar): the days from Monday, what has no time at the top of each, then the hours,
	 * the tasks with a time as long as they take, side by side where they meet, and the line of now. A task is dragged to
	 * another day or hour (a quarter at a time), or to the top to have no time; a click on an empty hour writes a task
	 * there in Add.
	 */
	let {
		monday,
		today,
		now,
		entries,
		spaces,
		selectedId,
		onpick,
		onmove,
		onadd
	}: {
		monday: LocalDate;
		today: LocalDate;
		now: LocalDateTime;
		entries: Map<LocalDate, CalendarEntry[]>;
		spaces: Map<SpaceId, Space>;
		selectedId: string | null;
		onpick: (e: CalendarEntry) => void;
		/** [time] null: the whole day, no time. */
		onmove: (task: Task, day: LocalDate, time: LocalTime | null) => void;
		onadd: (day: LocalDate, time?: LocalTime) => void;
	} = $props();

	/** The height of an hour. */
	const HOUR = 48;
	const STEP = 15;
	const days = $derived(Array.from({ length: 7 }, (_, i) => monday + i));
	const hours = Array.from({ length: 23 }, (_, i) => i + 1);
	const hourLabel = (h: number) => `${h % 12 === 0 ? 12 : h % 12} ${h < 12 ? 'AM' : 'PM'}`;
	const nowTop = $derived((timeOfMoment(now) / 60) * HOUR);
	const isThisWeek = $derived(dayOfMoment(now) >= monday && dayOfMoment(now) < monday + 7);

	let scroller = $state<HTMLDivElement>();
	// the morning in sight, or the hour before now this week
	onMount(() => {
		const hour = isThisWeek ? Math.max(0, Math.floor(timeOfMoment(now) / 60) - 2) : 7;
		// the hour's label, on its line, in sight
		scroller?.scrollTo({ top: Math.max(0, hour * HOUR - 10) });
	});

	/** The minute of the day under [y] (from the top of a day's column), a quarter at a time. */
	const minuteAt = (y: number) => Math.min(MINUTES_PER_DAY - STEP, Math.max(0, Math.floor(((y / HOUR) * 60) / STEP) * STEP));

	// ---- a task dragged to another day or hour ----
	let dragging = $state.raw<{ entry: CalendarEntry; grab: number } | null>(null);
	/** Where it would go: a day, and a time (null: the top, no time). */
	let target = $state.raw<{ day: LocalDate; time: LocalTime | null } | null>(null);

	function dragstart(entry: CalendarEntry, e: DragEvent, grab = 0) {
		if (!e.dataTransfer) return;
		e.dataTransfer.effectAllowed = 'move';
		// Firefox drags only with something in it
		e.dataTransfer.setData('text/plain', entry.task.title);
		dragging = { entry, grab };
	}
	function dragend() {
		dragging = null;
		target = null;
	}
	function overHours(day: LocalDate, e: DragEvent) {
		if (!dragging) return;
		e.preventDefault();
		if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
		const col = e.currentTarget as HTMLElement;
		const time = minuteAt(e.clientY - col.getBoundingClientRect().top - dragging.grab);
		if (target?.day !== day || target.time !== time) target = { day, time };
	}
	function overTop(day: LocalDate, e: DragEvent) {
		if (!dragging) return;
		e.preventDefault();
		if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
		if (target?.day !== day || target.time != null) target = { day, time: null };
	}
	function drop(e: DragEvent) {
		e.preventDefault();
		const d = dragging;
		const to = target;
		dragend();
		if (d && to && (to.day !== d.entry.day || to.time !== d.entry.time)) onmove(d.entry.task, to.day, to.time);
	}

	/** A click on an empty hour, not on a task: a task at that quarter. */
	function clickHours(day: LocalDate, e: MouseEvent) {
		if ((e.target as HTMLElement).closest('button')) return;
		const col = e.currentTarget as HTMLElement;
		onadd(day, minuteAt(e.clientY - col.getBoundingClientRect().top));
	}
	function clickTop(day: LocalDate, e: MouseEvent) {
		if ((e.target as HTMLElement).closest('button')) return;
		onadd(day);
	}

	const range = (start: LocalTime, minutes: number | null) => (minutes ? `${clockLabel(start)} – ${clockLabel(Math.min(MINUTES_PER_DAY, start + minutes) % MINUTES_PER_DAY)}` : clockLabel(start));
	/** How long the drop would be drawn: as the task is. */
	const dropHeight = $derived(dragging ? (Math.max(30, dragging.entry.minutes ?? 30) / 60) * HOUR : 0);
</script>

<div class="week">
	<div class="row head">
		<span class="gutter"></span>
		{#each days as d (d)}
			<div class="name" class:today={d === today} class:past={d < today}>
				<span>{weekdayName(d)}</span>
				<b>{partsOf(d).dayOfMonth}</b>
			</div>
		{/each}
	</div>
	<div class="row top">
		<span class="gutter label">All day</span>
		{#each days as d (d)}
			{@const list = (entries.get(d) ?? []).filter((e) => e.time == null)}
			<!-- svelte-ignore a11y_click_events_have_key_events (its + is the keyboard's way) -->
			<!-- svelte-ignore a11y_no_static_element_interactions -->
			<div class="cell" class:over={target?.day === d && target.time == null} data-day={d} ondragover={(e) => overTop(d, e)} ondrop={drop} onclick={(e) => clickTop(d, e)}>
				{#each list as e (e.key)}
					<CalendarItem entry={e} space={spaces.get(e.task.space)} selected={e.task.id === selectedId} dragged={dragging?.entry.key === e.key} onpick={() => onpick(e)} ondragstart={(ev) => dragstart(e, ev)} ondragend={dragend} />
				{/each}
				<button class="add" aria-label={`Add a task on ${dateLabel(d)}`} title="Add a task on this day" onclick={() => onadd(d)}><Icon name="plus" size={14} /></button>
			</div>
		{/each}
	</div>
	<div class="scroller" bind:this={scroller}>
		<div class="row hours" style:height={`${24 * HOUR}px`} style:--hour={`${HOUR}px`}>
			<div class="gutter">
				{#each hours as h (h)}<span style:top={`${h * HOUR}px`}>{hourLabel(h)}</span>{/each}
			</div>
			{#each days as d (d)}
				<!-- svelte-ignore a11y_click_events_have_key_events (the + of the day above is the keyboard's way) -->
				<!-- svelte-ignore a11y_no_static_element_interactions -->
				<div class="col" class:today={d === today} data-day={d} ondragover={(e) => overHours(d, e)} ondrop={drop} onclick={(e) => clickHours(d, e)}>
					{#each layoutDay(entries.get(d) ?? []) as p (p.entry.key)}
						{@const e = p.entry}
						<button
							class="block {e.kind}"
							class:done={e.task.done}
							class:selected={e.task.id === selectedId}
							class:dragged={dragging?.entry.key === e.key}
							class:short={p.end - p.start <= 30}
							style={spaceStyle(spaces.get(e.task.space))}
							style:top={`${(p.start / 60) * HOUR}px`}
							style:height={`${((p.end - p.start) / 60) * HOUR - 2}px`}
							style:left={`calc(${(p.col / p.cols) * 100}% + 2px)`}
							style:width={`calc(${100 / p.cols}% - 4px)`}
							title={`${e.kind === 'deadline' ? 'Due: ' : ''}${e.task.title}, ${range(p.start, e.minutes)}`}
							aria-label={`${e.kind === 'deadline' ? 'Due: ' : ''}${e.task.title}, ${range(p.start, e.minutes)}${e.kind === 'repeat' ? ', repeats' : ''}${e.task.done ? ', done' : ''}`}
							aria-pressed={e.task.id === selectedId}
							draggable={e.kind === 'task'}
							data-task={e.task.id}
							onclick={() => onpick(e)}
							ondragstart={(ev) => dragstart(e, ev, ev.clientY - (ev.currentTarget as HTMLElement).getBoundingClientRect().top)}
							ondragend={dragend}
						>
							<span class="title">
								{#if e.kind === 'deadline'}<Icon name="deadline" size={12} />{:else if e.kind === 'repeat'}<Icon name="repeat" size={12} />{/if}
								{e.task.title}
							</span>
							<span class="when">{range(p.start, e.minutes)}</span>
						</button>
					{/each}
					{#if d === today}<div class="now" style:top={`${nowTop}px`} aria-hidden="true"></div>{/if}
					{#if target && target.day === d && target.time != null}
						<div class="drop" style:top={`${(target.time / 60) * HOUR}px`} style:height={`${dropHeight - 2}px`} aria-hidden="true">{clockLabel(target.time)}</div>
					{/if}
				</div>
			{/each}
		</div>
	</div>
</div>

<style>
	.week {
		flex: 1;
		min-height: 0;
		display: flex;
		flex-direction: column;
	}
	.row {
		display: grid;
		grid-template-columns: 56px repeat(7, minmax(0, 1fr));
	}
	.gutter {
		position: relative;
	}
	.name {
		padding: 0 0 8px;
		display: flex;
		flex-direction: column;
		align-items: center;
		gap: 2px;
	}
	.name span {
		font-size: 12px;
		font-weight: 600;
		color: var(--muted);
		text-transform: uppercase;
		letter-spacing: 0.4px;
	}
	.name b {
		min-width: 34px;
		height: 34px;
		padding: 0 6px;
		border-radius: 17px;
		display: grid;
		place-items: center;
		font-size: 19px;
		font-weight: 600;
		font-variant-numeric: tabular-nums;
	}
	.name.past b {
		color: var(--faint);
	}
	.name.today b {
		background: var(--accent);
		color: var(--on-accent);
	}
	/* what has no time: at the top of each day, the row as tall as its fullest day, up to a point */
	.top {
		border-top: 1px solid var(--line);
		border-bottom: 1px solid var(--line);
		max-height: 132px;
		overflow-y: auto;
		scrollbar-width: thin;
	}
	.label {
		padding: 8px 8px 0 0;
		font-size: 11px;
		color: var(--faint);
		text-align: right;
	}
	.cell {
		position: relative;
		min-width: 0;
		min-height: 34px;
		padding: 4px 3px 4px;
		border-left: 1px solid var(--line);
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.cell.over {
		background: color-mix(in srgb, var(--accent) 10%, transparent);
	}
	.add {
		position: absolute;
		right: 3px;
		bottom: 3px;
		width: 24px;
		height: 24px;
		border: 0;
		border-radius: 50%;
		background: var(--surface);
		color: var(--muted);
		display: grid;
		place-items: center;
		opacity: 0;
	}
	.cell:hover .add,
	.add:focus-visible {
		opacity: 1;
	}
	.add:hover {
		background: var(--chip);
		color: var(--text);
	}
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-width: thin;
	}
	.hours {
		position: relative;
	}
	.hours .gutter span {
		position: absolute;
		right: 8px;
		transform: translateY(-50%);
		font-size: 11px;
		color: var(--faint);
		white-space: nowrap;
	}
	.col {
		position: relative;
		border-left: 1px solid var(--line);
		/* a line each hour, and a fainter one at the half */
		background-image:
			linear-gradient(to bottom, var(--line) 1px, transparent 1px),
			linear-gradient(to bottom, color-mix(in srgb, var(--line) 45%, transparent) 1px, transparent 1px);
		background-size:
			100% var(--hour),
			100% calc(var(--hour) / 2);
	}
	.col.today {
		background-color: color-mix(in srgb, var(--accent) 4%, transparent);
	}
	.block {
		position: absolute;
		min-height: 18px;
		padding: 3px 6px;
		border: 0;
		border-left: 3px solid var(--main);
		border-radius: 6px;
		background: var(--tint);
		color: var(--ink);
		display: flex;
		flex-direction: column;
		align-items: stretch;
		gap: 1px;
		overflow: hidden;
		text-align: left;
		font-size: 12px;
		line-height: 15px;
		cursor: pointer;
		z-index: 1;
	}
	.block:hover {
		background: color-mix(in srgb, var(--main) 22%, var(--tint));
		z-index: 2;
	}
	.block .title {
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 4px;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.block .title :global(.ico) {
		flex: none;
	}
	.when {
		color: color-mix(in srgb, var(--ink) 75%, transparent);
		font-size: 11px;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	/* half an hour: the title and its time on one line */
	.block.short {
		flex-direction: row;
		align-items: center;
		gap: 6px;
		padding-block: 0;
	}
	.repeat {
		background: transparent;
		border: 1.5px dashed color-mix(in srgb, var(--main) 70%, transparent);
		border-left: 3px solid var(--main);
	}
	.deadline {
		background: color-mix(in srgb, var(--danger) 14%, transparent);
		border-left-color: var(--danger);
		color: var(--text);
	}
	.done {
		opacity: 0.55;
	}
	.done .title {
		text-decoration: line-through;
	}
	/* the task picked: an edge of its space's colour all round */
	.block.selected {
		box-shadow: inset 0 0 0 2px var(--main);
		z-index: 3;
	}
	.dragged {
		opacity: 0.35;
	}
	.now {
		position: absolute;
		left: -1px;
		right: 0;
		height: 2px;
		background: var(--danger);
		z-index: 4;
		pointer-events: none;
	}
	.now::before {
		content: '';
		position: absolute;
		left: -5px;
		top: -4px;
		width: 10px;
		height: 10px;
		border-radius: 50%;
		background: var(--danger);
	}
	.drop {
		position: absolute;
		left: 2px;
		right: 2px;
		border-radius: 6px;
		border: 2px dashed var(--accent);
		background: color-mix(in srgb, var(--accent) 10%, transparent);
		padding: 2px 6px;
		font-size: 11px;
		font-weight: 600;
		color: var(--text);
		z-index: 5;
		pointer-events: none;
	}
</style>
