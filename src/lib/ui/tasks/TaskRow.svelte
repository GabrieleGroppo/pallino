<script lang="ts">
	import { ME } from '$lib/data/tasks/Task';
	import { personInitials } from '$lib/data/spaces/Space';
	import { taskCore } from '$lib/logic/core/sharedCore';
	import { dayLabel, deadlineLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { TaskListRow } from './taskRows';

	type Row = Extract<TaskListRow, { kind: 'task' }>;
	let {
		row,
		selected,
		armed = false,
		today,
		now,
		myInitials,
		onopen,
		ontoggle,
		onexpand
	}: {
		row: Row;
		selected: boolean;
		/** Its right-click menu is open. */
		armed?: boolean;
		today: number;
		now: number;
		myInitials: string;
		onopen: () => void;
		ontoggle: () => void;
		onexpand: () => void;
	} = $props();

	const t = $derived(row.task);
	const who = $derived(t.who === ME ? myInitials : t.who ? personInitials(t.who) : '');
</script>

<div
	class="row"
	class:selected
	class:armed
	class:done={t.done}
	style={spaceStyle(row.space)}
	style:margin-left={`${row.level * (phone.current ? 24 : 38)}px`}
	role="option"
	aria-selected={selected}
	tabindex="-1"
	data-task={t.id}
	onclick={onopen}
	onkeydown={(e) => {
		if (e.key === 'Enter') onopen();
	}}
>
	<button
		class="tick"
		class:progress={row.inProgress && !t.done}
		aria-label={`${t.done ? 'Reopen' : 'Complete'} “${t.title}”`}
		onclick={(e) => {
			e.stopPropagation();
			ontoggle();
		}}
	>
		{#if t.done}<Icon name="check" size={14} strokeWidth={3} />{/if}
	</button>
	<div class="body">
		{#if row.parentTitle}<div class="parent"><Icon name="subtask" size={14} />{row.parentTitle}</div>{/if}
		<div class="title">{t.title}</div>
		{#if t.desc}<div class="desc">{t.desc.split('\n')[0]}</div>{/if}
		<div class="meta">
			{#if row.showSpace}<span class="space"><SpaceIcon space={row.space} size={14} />{row.space.name}</span>{/if}
			{#if row.projectName}<span class="space"><Icon name={row.projectIcon} size={15} />{row.projectName}</span>{/if}
			{#if row.showDay && t.day != null}<span><Icon name="calendar" size={15} />{dayLabel(t.day, today)}</span>{/if}
			{#if t.time}<span><Icon name="clock" size={15} />{t.time}{t.durationMinutes ? ` · ${durationLabel(t.durationMinutes)}` : ''}</span
				>{:else if t.durationMinutes}<span><Icon name="hourglass" size={15} />{durationLabel(t.durationMinutes)}</span>{/if}
			{#if t.deadline != null}<span class:late={!t.done && taskCore().reminders.deadlinePassed(t, now)}><Icon name="deadline" size={15} />Deadline {deadlineLabel(t)}</span>{/if}
			{#if t.prio < 4}<span class="prio"><Icon name="flag" size={15} />{prioMarks(t.prio)}</span>{/if}
			{#if t.recurrence}<span><Icon name="repeat" size={15} />{recurrenceLabel(t.recurrence)}</span>{/if}
			{#each t.tags as tag (tag)}<span class="tag">#{tag}</span>{/each}
		</div>
	</div>
	{#if row.progress}
		<button
			class="count"
			class:all={row.progress[0] === row.progress[1]}
			aria-label={`${row.expanded ? 'Hide' : 'Show'} ${row.progress[1]} subtasks`}
			aria-expanded={row.expanded}
			onclick={(e) => {
				e.stopPropagation();
				onexpand();
			}}
		>
			{row.progress[0]}/{row.progress[1]}<Icon name={row.expanded ? 'chevronUp' : 'chevronDown'} size={16} />
		</button>
	{/if}
	{#if who}<span class="who" class:me={t.who === ME} title={t.who === ME ? 'You' : t.who}>{who}</span>{/if}
</div>

<style>
	.row {
		position: relative;
		display: flex;
		align-items: flex-start;
		gap: 14px;
		padding: 10px 8px;
		border-bottom: 1px solid var(--line);
		border-radius: 0;
		cursor: pointer;
		color: var(--text);
		outline: none;
	}
	.row:hover {
		background: var(--chip);
	}
	.row.selected {
		background: var(--tint-faint);
		box-shadow: inset 0 0 0 1.5px var(--tint);
	}
	/* the task a menu is of: a ring drawn as the menu opens, there while it is (less motion: app.css) */
	.row.armed {
		background: var(--tint-faint);
		box-shadow: inset 0 0 0 2px var(--main);
		animation: armed 0.28s ease-out;
	}
	@keyframes armed {
		from {
			box-shadow: inset 0 0 0 7px color-mix(in srgb, var(--main) 35%, transparent);
			transform: scale(0.985);
		}
	}
	.tick {
		position: relative;
		width: 21px;
		height: 21px;
		border-radius: 50%;
		border: 1.5px solid var(--main);
		background: transparent;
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
		inset: -12px;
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
	.body {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 5px;
	}
	.parent {
		display: flex;
		align-items: center;
		gap: 4px;
		font-size: 13px;
		color: var(--faint);
	}
	.title {
		font-size: 16px;
		line-height: 1.45;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.desc {
		font-size: 14px;
		color: var(--muted);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.meta {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 5px 14px;
		font-size: 13px;
		color: var(--muted);
	}
	.meta:empty {
		display: none;
	}
	.meta > span {
		display: flex;
		align-items: center;
		gap: 5px;
	}
	.space {
		color: var(--ink);
		font-weight: 500;
	}
	.prio {
		color: var(--text);
		font-weight: 700;
	}
	.late {
		color: var(--danger);
	}
	.tag {
		color: var(--faint);
	}
	.count {
		height: 28px;
		padding: 0 6px 0 10px;
		border-radius: 14px;
		border: 0;
		background: var(--chip);
		color: var(--ink);
		font-size: 13px;
		font-weight: 700;
		display: flex;
		align-items: center;
		gap: 2px;
		flex: none;
	}
	.count.all {
		background: var(--tint);
	}
	.row:hover .count:not(.all) {
		background: var(--neutral-container);
	}
	.who {
		width: 28px;
		height: 28px;
		border-radius: 50%;
		background: var(--neutral-container);
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 12px;
		font-weight: 500;
		flex: none;
	}
	.who.me {
		background: var(--accent);
		color: var(--on-accent);
	}
	/* the Android app's rows: a line under each, from where its words start */
	@media (max-width: 860px) {
		.row {
			padding: 12px 8px 13px 10px;
			gap: 12px;
			border-radius: 0;
		}

		/* the circle under a finger: a little bigger, in the space's pale tone */
		.tick {
			width: 23px;
			height: 23px;
			border-width: 2px;
		}
		.tick:not(.progress) {
			background: var(--tint);
		}
		.row.done .tick {
			background: var(--main);
		}
		.row:hover {
			background: none;
		}
		.row:active {
			background: var(--chip);
		}
		.row.selected {
			background: none;
			box-shadow: none;
		}
		.desc {
			display: -webkit-box;
			-webkit-box-orient: vertical;
			-webkit-line-clamp: 2;
			line-clamp: 2;
			white-space: normal;
		}
	}
	/* with a finger, a long press is the row's menu (longPress): not the browser's callout, nor words selected */
	@media (pointer: coarse) {
		.row {
			-webkit-touch-callout: none;
			-webkit-user-select: none;
			user-select: none;
			-webkit-user-drag: none;
		}
	}
</style>
