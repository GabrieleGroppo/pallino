<script lang="ts">
	import { personInitials, type Space } from '$lib/data/spaces/Space';
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { whenOf } from '$lib/logic/pool/labels';
	import { firstDay } from '$lib/logic/pool/order';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { prioLabel, prioMarks, projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import type { LocalDate, LocalDateTime } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import TaskBox from '$lib/ui/pool/TaskBox.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { BoardGroup } from './taskBoard';

	/** A task on the board: what its row in the list says, without what its column already does. */
	let {
		task: t,
		space,
		group,
		today,
		now,
		name,
		progress,
		selected,
		armed,
		dragged,
		onopen,
		ontoggle,
		onmenu,
		ondragstart,
		ondragend
	}: {
		task: Task;
		space: Space;
		group: BoardGroup;
		today: LocalDate;
		now: LocalDateTime;
		/** The project it is called up with, or null when the page says it. */
		name: string | null;
		progress: [done: number, all: number] | null;
		selected: boolean;
		/** Its menu is open. */
		armed: boolean;
		dragged: boolean;
		onopen: () => void;
		ontoggle: () => void;
		onmenu: (el: HTMLElement) => void;
		ondragstart: (e: DragEvent) => void;
		ondragend: () => void;
	} = $props();

	const day = $derived(firstDay(t));
	// a column that is one day says it
	const time = $derived(t.done ? '' : whenOf(t, today, !(group === 'day' && (day === today || day === today + 1))));
</script>

<div
	class="card"
	class:selected
	class:armed
	class:dragged
	class:done={t.done}
	style={spaceStyle(space)}
	role="option"
	aria-selected={selected}
	tabindex="-1"
	draggable="true"
	data-task={t.id}
	onclick={onopen}
	onkeydown={(e) => {
		if (e.key === 'Enter' && e.target === e.currentTarget) onopen();
	}}
	{ondragstart}
	{ondragend}
>
	<TaskBox task={t} {space} {now} size={20} {ontoggle} />
	<div class="body">
		<span class="title">{t.title}</span>
		<span class="small">
			{#if t.prio < 4 && !t.done && group !== 'priority'}<b class="prio" title={prioLabel(t.prio)}>{prioMarks(t.prio)}</b>{/if}
			{#if time}<span class:late={(day ?? today) < today}>{time}</span>{/if}
			{#if progress}<span title={`${progress[0]} of ${progress[1]} subtasks done`}>{progress[0]}/{progress[1]}</span>{/if}
			{#if t.recurrence}<span title={recurrenceLabel(t.recurrence)}><Icon name="repeat" size={14} label={recurrenceLabel(t.recurrence)} /></span>{/if}
			{#if name != null && group !== 'project'}<span class="name">#{projectSlug(name)}</span>{/if}
			{#if t.who !== '' && t.who !== ME && group !== 'person'}<span class="face" title={t.who} aria-label={t.who} role="img">{personInitials(t.who)}</span>{/if}
		</span>
	</div>
	<button
		class="more"
		tabindex="-1"
		aria-label={`More for “${t.title}”`}
		onclick={(e) => {
			e.stopPropagation();
			onmenu(e.currentTarget);
		}}><Icon name="more" size={17} /></button
	>
</div>

<style>
	.card {
		position: relative;
		display: flex;
		align-items: flex-start;
		gap: 10px;
		padding: 11px 12px;
		border-radius: 14px;
		background: var(--elevated);
		border: 1px solid var(--line);
		color: var(--text);
		cursor: grab;
		outline: none;
		user-select: none;
		-webkit-user-select: none;
	}
	.card > :global(.box) {
		margin-top: 1px;
	}
	.card:hover {
		border-color: var(--handle);
		box-shadow: var(--shadow-float);
	}
	.card.selected,
	.card.armed {
		border-color: var(--main);
		box-shadow: inset 0 0 0 1px var(--main);
	}
	/* the one left behind while its copy goes with the pointer */
	.card.dragged {
		opacity: 0.4;
		border-style: dashed;
		box-shadow: none;
	}
	.body {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 4px;
	}
	.title {
		font-size: 14.5px;
		line-height: 21px;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.small {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 2px 10px;
		font-size: 13px;
		line-height: 19px;
		font-weight: 500;
		color: var(--muted);
	}
	.small:empty {
		display: none;
	}
	.small > span {
		display: flex;
		align-items: center;
	}
	.prio,
	.late {
		color: var(--danger);
	}
	.name {
		color: var(--ink);
	}
	.done .name {
		color: var(--faint);
	}
	.face {
		width: 22px;
		height: 22px;
		margin: -2px 0 -2px auto;
		border-radius: 50%;
		background: var(--neutral-container);
		color: var(--text);
		justify-content: center;
		font-size: 10px;
		font-weight: 700;
	}
	.more {
		position: absolute;
		top: 6px;
		right: 6px;
		width: 30px;
		height: 30px;
		border: 0;
		border-radius: 50%;
		background: var(--elevated);
		box-shadow: var(--shadow-float);
		display: none;
		place-items: center;
	}
	@media (hover: hover) {
		.card:hover .more {
			display: grid;
		}
	}
</style>
