<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { personInitials } from '$lib/data/spaces/Space';
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { whenOf } from '$lib/logic/pool/labels';
	import { firstDay } from '$lib/logic/pool/order';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { prioLabel, prioMarks, projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import type { LocalDate, LocalDateTime } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Marked from '$lib/ui/pool/Marked.svelte';
	import TaskBox from '$lib/ui/pool/TaskBox.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * One task: its box, its title, and in small what tells it apart (how urgent, when, what it is under, who for): at its
	 * right when there is room on one line, or under it, so a title is never squeezed.
	 */
	let {
		task: t,
		space,
		today,
		now,
		withDay = true,
		name,
		progress,
		priority = true,
		person = true,
		words = [],
		selected = false,
		armed = false,
		found = false,
		role = 'option',
		onopen,
		ontoggle,
		onmenu
	}: {
		task: Task;
		space: Space;
		today: LocalDate;
		now: LocalDateTime;
		/** Its day is said: the section it is in doesn't. */
		withDay?: boolean;
		/** The project it is called up with, or null when the page says it. */
		name: string | null;
		progress: [done: number, all: number] | null;
		priority?: boolean;
		person?: boolean;
		/** The words looked for, to mark in the title. */
		words?: string[];
		selected?: boolean;
		/** Its menu is open. */
		armed?: boolean;
		/** Among what the line finds: the arrows go to it. */
		found?: boolean;
		role?: 'option' | 'listitem';
		onopen: () => void;
		ontoggle: () => void;
		/** Opens its menu from its ⋯, drawn on a wide window. */
		onmenu?: (el: HTMLElement) => void;
	} = $props();

	const time = $derived(t.done ? '' : whenOf(t, today, withDay));
	const late = $derived(!t.done && (firstDay(t) ?? today) < today);
</script>

<!-- svelte-ignore a11y_no_noninteractive_tabindex a11y_no_noninteractive_element_interactions a11y_role_supports_aria_props_implicit -->
<div
	class="row"
	class:selected
	class:armed
	class:done={t.done}
	style={spaceStyle(space)}
	{role}
	aria-selected={role === 'option' ? selected : undefined}
	tabindex={found ? 0 : -1}
	data-task={t.id}
	data-go={found ? '' : undefined}
	onclick={onopen}
	onkeydown={(e) => {
		if (e.key === 'Enter' && e.target === e.currentTarget) onopen();
	}}
>
	<TaskBox task={t} {space} {now} {ontoggle} />
	<div class="body">
		<span class="title"><Marked text={t.title} {words} /></span>
		<span class="small">
			{#if t.prio < 4 && !t.done && priority}<b class="prio" title={prioLabel(t.prio)}>{prioMarks(t.prio)}</b>{/if}
			{#if progress}<span title={`${progress[0]} of ${progress[1]} subtasks done`}>{progress[0]}/{progress[1]}</span>{/if}
			{#if t.recurrence}<span title={recurrenceLabel(t.recurrence)}><Icon name="repeat" size={14} label={recurrenceLabel(t.recurrence)} /></span>{/if}
			{#if time}<span class="time" class:late>{time}</span>{/if}
			{#if name != null}<span class="name">#{projectSlug(name)}</span>{/if}
			{#if t.who !== '' && t.who !== ME && person}<span class="face" title={t.who} aria-label={t.who} role="img">{personInitials(t.who)}</span>{/if}
		</span>
	</div>
	{#if onmenu}
		<button
			class="more"
			tabindex="-1"
			aria-label={`More for “${t.title}”`}
			onclick={(e) => {
				e.stopPropagation();
				onmenu(e.currentTarget);
			}}><Icon name="more" size={18} /></button
		>
	{/if}
</div>

<style>
	.row {
		position: relative;
		display: flex;
		align-items: flex-start;
		gap: 13px;
		padding: 0 8px 0 10px;
		color: var(--text);
		cursor: pointer;
		outline: none;
		border-radius: 10px;
	}
	.row :global(.box) {
		margin-top: 11px;
	}
	.body {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 2px 14px;
		padding: 10px 0 11px;
		border-bottom: 1px solid var(--line);
	}
	/* as long as it is, and the small beside it only when both fit */
	.title {
		flex: 1 1 auto;
		max-width: 100%;
		font-size: 15.5px;
		line-height: 23px;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.small {
		flex: 0 1 auto;
		min-width: 0;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 2px 10px;
		font-size: 13px;
		line-height: 20px;
		font-weight: 500;
		color: var(--muted);
	}
	.small > span {
		display: flex;
		align-items: center;
	}
	.small:empty {
		display: none;
	}
	.prio {
		color: var(--danger);
		font-size: 14px;
	}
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
		width: 23px;
		height: 23px;
		margin: -2px 0;
		border-radius: 50%;
		background: var(--neutral-container);
		color: var(--text);
		justify-content: center;
		font-size: 10.5px;
		font-weight: 700;
	}
	/* over the end of the row while it is under the pointer: nothing moves */
	.more {
		position: absolute;
		top: 5px;
		right: 4px;
		width: 34px;
		height: 34px;
		border: 0;
		border-radius: 50%;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-float);
		display: none;
		place-items: center;
	}
	@media (hover: hover) {
		.row:hover {
			background: var(--chip);
		}
		.row:hover .more {
			display: grid;
		}
	}
	.row.selected {
		background: var(--tint-faint);
	}
	.row:focus-visible,
	.row.selected:not(.armed) {
		box-shadow: inset 0 0 0 1.5px var(--main);
	}
	.row.selected .body,
	.row:focus-visible .body {
		border-color: transparent;
	}
	.row.armed {
		background: var(--tint-faint);
		box-shadow: inset 0 0 0 2px var(--main);
	}
	@media (max-width: 860px) {
		.row {
			gap: 12px;
			padding-right: 4px;
			border-radius: 0;
		}
		.row :global(.box) {
			margin-top: 12px;
		}
		.body {
			padding: 12px 0 13px;
		}
		.title {
			font-size: 16px;
		}
		.row.selected {
			background: none;
			box-shadow: none;
		}
		.row:active {
			background: var(--chip);
		}
	}
</style>
