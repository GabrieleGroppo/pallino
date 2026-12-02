<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import type { CalendarEntry } from '$lib/logic/calendar/calendar';
	import { clockLabel, dateLabel } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * What a day of the calendar has, on one line: a task for the whole day on its space's tint, one with a time after a
	 * dot of its colour, a day it repeats on outlined, the day it is due by with a flag. The one picked has an edge of its
	 * space's colour. A task on its own day is dragged to another one.
	 */
	let {
		entry,
		space,
		selected,
		dragged,
		onpick,
		ondragstart,
		ondragend
	}: {
		entry: CalendarEntry;
		space: Space | undefined;
		selected: boolean;
		dragged: boolean;
		onpick: () => void;
		ondragstart: (e: DragEvent) => void;
		ondragend: () => void;
	} = $props();

	const t = $derived(entry.task);
	/** "9am", "9:30pm": short enough for a day of a month. */
	const short = $derived(entry.time == null ? '' : clockLabel(entry.time).replace(':00', '').replace(' AM', 'am').replace(' PM', 'pm'));
	const label = $derived(
		[
			entry.kind === 'deadline' ? `Due: ${t.title}` : t.title,
			entry.time != null ? clockLabel(entry.time) : null,
			entry.kind === 'repeat' ? 'repeats' : null,
			entry.due && entry.kind !== 'deadline' ? `due ${dateLabel(entry.day)}` : null,
			t.done ? 'done' : null
		]
			.filter(Boolean)
			.join(', ')
	);
</script>

<button
	class="item {entry.kind}"
	class:timed={entry.time != null}
	class:done={t.done}
	class:selected
	class:dragged
	style={spaceStyle(space)}
	title={label}
	aria-label={label}
	aria-pressed={selected}
	draggable={entry.kind === 'task'}
	data-task={t.id}
	onclick={onpick}
	{ondragstart}
	{ondragend}
>
	{#if entry.kind === 'deadline'}<Icon name="deadline" size={13} />{:else if entry.time != null}<span class="dot"></span>{/if}
	{#if short}<span class="time">{short}</span>{/if}
	<span class="title">{t.title}</span>
	{#if entry.kind === 'repeat'}<Icon name="repeat" size={12} />{:else if entry.due && entry.kind === 'task'}<Icon name="deadline" size={12} />{/if}
</button>

<style>
	.item {
		flex: none;
		width: 100%;
		height: 22px;
		padding: 0 6px;
		border: 0;
		border-radius: 7px;
		background: none;
		color: var(--text);
		display: flex;
		align-items: center;
		gap: 5px;
		font-size: 12.5px;
		line-height: 22px;
		text-align: left;
		min-width: 0;
		cursor: pointer;
	}
	.item:hover {
		background: var(--chip);
	}
	/* the whole day: on its space's tint */
	.task:not(.timed) {
		background: var(--tint);
		color: var(--ink);
		font-weight: 500;
	}
	.task:not(.timed):hover {
		background: color-mix(in srgb, var(--main) 22%, var(--tint));
	}
	/* a day it repeats on: the same, outlined */
	.repeat:not(.timed) {
		box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--main) 55%, transparent);
		color: var(--ink);
	}
	.repeat {
		opacity: 0.85;
	}
	.deadline {
		color: var(--danger);
		font-weight: 500;
	}
	.dot {
		width: 7px;
		height: 7px;
		flex: none;
		border-radius: 50%;
		background: var(--main);
	}
	.time {
		flex: none;
		color: var(--muted);
		font-variant-numeric: tabular-nums;
	}
	.title {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.item > :global(.ico) {
		flex: none;
	}
	.done .title {
		text-decoration: line-through;
		color: var(--faint);
	}
	.done .dot {
		background: var(--faint);
	}
	/* the task picked: an edge of its space's colour */
	.selected {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.dragged {
		opacity: 0.4;
	}
</style>
