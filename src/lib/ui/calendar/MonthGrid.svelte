<script lang="ts">
	import type { SpaceId } from '$lib/data/ids';
	import type { Space } from '$lib/data/spaces/Space';
	import type { Task } from '$lib/data/tasks/Task';
	import type { CalendarEntry } from '$lib/logic/calendar/calendar';
	import { dateLabel, mondayOf, monthName, partsOf, weekdayName, type LocalDate } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import CalendarItem from './CalendarItem.svelte';

	/**
	 * A month as a calendar (Tasks' Calendar): its weeks from Monday, each day with what it has, as many as fit and "+N
	 * more" for the rest, which opens the whole day over it. A task is dragged to another day; a click on a day where
	 * there is nothing (or its +) writes a task on it in Add.
	 */
	let {
		weeks,
		start,
		today,
		entries,
		spaces,
		selectedId,
		onpick,
		onmove,
		onadd
	}: {
		weeks: LocalDate[];
		/** The first of the month: the days before and after it are the months beside it, quieter. */
		start: LocalDate;
		today: LocalDate;
		entries: Map<LocalDate, CalendarEntry[]>;
		spaces: Map<SpaceId, Space>;
		selectedId: string | null;
		onpick: (e: CalendarEntry) => void;
		onmove: (task: Task, day: LocalDate) => void;
		onadd: (day: LocalDate) => void;
	} = $props();

	const month = $derived(partsOf(start).month);
	const names = $derived(Array.from({ length: 7 }, (_, i) => weekdayName(mondayOf(today) + i)));

	// ---- as many as fit in a day ----
	let height = $state(0);
	/** A day's number takes the top of it; each entry 20 px and a gap. */
	const fit = $derived(Math.max(1, Math.floor((height / Math.max(1, weeks.length) - 26) / 22)));

	/** The day whose whole list is open over it (its "+N more"), or null. */
	let opened = $state<LocalDate | null>(null);

	// ---- a task dragged to another day ----
	let dragging = $state.raw<CalendarEntry | null>(null);
	let over = $state<LocalDate | null>(null);

	function dragstart(e: CalendarEntry, ev: DragEvent) {
		if (!ev.dataTransfer) return;
		ev.dataTransfer.effectAllowed = 'move';
		// Firefox drags only with something in it
		ev.dataTransfer.setData('text/plain', e.task.title);
		dragging = e;
		opened = null;
	}
	function dragend() {
		dragging = null;
		over = null;
	}
	function dragover(day: LocalDate, ev: DragEvent) {
		if (!dragging) return;
		ev.preventDefault();
		if (ev.dataTransfer) ev.dataTransfer.dropEffect = 'move';
		over = day;
	}
	function drop(day: LocalDate, ev: DragEvent) {
		ev.preventDefault();
		const e = dragging;
		dragend();
		if (e && e.day !== day) onmove(e.task, day);
	}

	/** A click on a day, not on what is in it: a task on that day. */
	function clickDay(day: LocalDate, ev: MouseEvent) {
		if ((ev.target as HTMLElement).closest('button, .popover')) return;
		onadd(day);
	}
</script>

<!-- before the page's own keys (Esc there lets the task picked go): Esc closes the day first -->
<svelte:window
	onkeydowncapture={(e) => {
		if (e.key === 'Escape' && opened != null) {
			e.preventDefault();
			opened = null;
		}
	}}
	onpointerdown={(e) => {
		if (opened != null && !(e.target as HTMLElement).closest('.popover, .more')) opened = null;
	}}
/>

<div class="month" role="grid" aria-label="Month" aria-readonly="true">
	<div class="names" role="row">
		{#each names as n (n)}<span role="columnheader">{n}</span>{/each}
	</div>
	<div class="weeks" style:--rows={weeks.length} bind:clientHeight={height}>
		{#each weeks as monday (monday)}
			<div class="week" role="row">
				{#each Array.from({ length: 7 }, (_, i) => monday + i) as day (day)}
					{@const list = entries.get(day) ?? []}
					{@const shown = list.length > fit ? list.slice(0, fit - 1) : list}
					{@const { dayOfMonth, month: m } = partsOf(day)}
					<!-- svelte-ignore a11y_click_events_have_key_events (its + is the keyboard's way) -->
					<div
						class="day"
						class:out={m !== month}
						class:past={day < today}
						class:today={day === today}
						class:over={over === day}
						role="gridcell"
						tabindex="-1"
						aria-label={dateLabel(day)}
						data-day={day}
						ondragover={(ev) => dragover(day, ev)}
						ondragleave={() => over === day && (over = null)}
						ondrop={(ev) => drop(day, ev)}
						onclick={(ev) => clickDay(day, ev)}
					>
						<div class="top">
							<span class="num">{dayOfMonth === 1 ? `${dayOfMonth} ${monthName(m)}` : dayOfMonth}</span>
							<button class="add" aria-label={`Add a task on ${dateLabel(day)}`} title="Add a task on this day" onclick={() => onadd(day)}><Icon name="plus" size={15} /></button>
						</div>
						<div class="list">
							{#each shown as e (e.key)}
								<CalendarItem entry={e} space={spaces.get(e.task.space)} selected={e.task.id === selectedId} dragged={dragging?.key === e.key} onpick={() => onpick(e)} ondragstart={(ev) => dragstart(e, ev)} ondragend={dragend} />
							{/each}
							{#if shown.length < list.length}
								<button class="more" onclick={() => (opened = opened === day ? null : day)}>+{list.length - shown.length} more</button>
							{/if}
						</div>
						{#if opened === day}
							<div class="popover" role="dialog" aria-label={dateLabel(day)}>
								<div class="pop-head">
									<strong>{dateLabel(day)}</strong>
									<button class="close" aria-label="Close" onclick={() => (opened = null)}><Icon name="close" size={16} /></button>
								</div>
								{#each list as e (e.key)}
									<CalendarItem entry={e} space={spaces.get(e.task.space)} selected={e.task.id === selectedId} dragged={dragging?.key === e.key} onpick={() => onpick(e)} ondragstart={(ev) => dragstart(e, ev)} ondragend={dragend} />
								{/each}
							</div>
						{/if}
					</div>
				{/each}
			</div>
		{/each}
	</div>
</div>

<style>
	.month {
		flex: 1;
		min-height: 0;
		display: flex;
		flex-direction: column;
	}
	.names,
	.week {
		display: grid;
		grid-template-columns: repeat(7, minmax(0, 1fr));
	}
	.names span {
		padding: 0 10px 4px;
		font-size: 12px;
		font-weight: 600;
		color: var(--muted);
		text-transform: uppercase;
		letter-spacing: 0.4px;
	}
	.weeks {
		flex: 1;
		min-height: 0;
		display: grid;
		grid-template-rows: repeat(var(--rows), minmax(0, 1fr));
		border-top: 1px solid var(--line);
		border-left: 1px solid var(--line);
		border-radius: 16px 16px 0 0;
	}
	.day {
		position: relative;
		min-width: 0;
		min-height: 0;
		padding: 2px 4px 3px;
		border-right: 1px solid var(--line);
		border-bottom: 1px solid var(--line);
		display: flex;
		flex-direction: column;
		gap: 2px;
		cursor: default;
		outline: none;
	}
	.week:first-child .day:last-child {
		border-top-right-radius: 16px;
	}
	.week:first-child .day:first-child {
		border-top-left-radius: 16px;
	}
	.day.out {
		background: color-mix(in srgb, var(--chip) 45%, transparent);
	}
	.day.over {
		background: color-mix(in srgb, var(--accent) 10%, transparent);
		box-shadow: inset 0 0 0 2px color-mix(in srgb, var(--accent) 45%, transparent);
	}
	.top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		height: 22px;
		padding-left: 4px;
		flex: none;
	}
	.num {
		min-width: 22px;
		height: 22px;
		padding: 0 6px;
		border-radius: 11px;
		display: grid;
		place-items: center;
		font-size: 12.5px;
		font-weight: 600;
		font-variant-numeric: tabular-nums;
	}
	.out .num,
	.past:not(.today) .num {
		color: var(--faint);
		font-weight: 500;
	}
	.today .num {
		background: var(--accent);
		color: var(--on-accent);
		font-weight: 700;
	}
	.add {
		width: 22px;
		height: 22px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		opacity: 0;
		transition: opacity 0.12s ease;
	}
	.day:hover .add,
	.add:focus-visible {
		opacity: 1;
	}
	.add:hover {
		background: var(--chip);
		color: var(--text);
	}
	.list {
		min-height: 0;
		display: flex;
		flex-direction: column;
		gap: 2px;
		overflow: hidden;
	}
	.more {
		align-self: flex-start;
		height: 22px;
		padding: 0 8px;
		border: 0;
		border-radius: 8px;
		background: none;
		color: var(--muted);
		font-size: 12px;
		font-weight: 600;
		flex: none;
	}
	.more:hover {
		background: var(--chip);
		color: var(--text);
	}
	/* the whole day, over it: wider than a day, as a menu */
	.popover {
		position: absolute;
		z-index: 6;
		top: -6px;
		left: -8px;
		width: max(calc(100% + 16px), 240px);
		max-height: 340px;
		overflow-y: auto;
		padding: 8px 8px 10px;
		border-radius: 16px;
		background: var(--elevated);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
		gap: 2px;
		cursor: default;
	}
	.week:last-child .popover {
		top: auto;
		bottom: -6px;
	}
	.week .day:last-child .popover {
		left: auto;
		right: -8px;
	}
	.pop-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 2px 2px 6px 6px;
		font-size: 14px;
	}
	.close {
		width: 28px;
		height: 28px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
	}
	.close:hover {
		background: var(--chip);
		color: var(--text);
	}
</style>
