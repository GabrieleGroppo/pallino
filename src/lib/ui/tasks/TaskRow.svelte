<script lang="ts">
	import { ME } from '$lib/data/tasks/Task';
	import { personInitials } from '$lib/data/spaces/Space';
	import { dayLabel, deadlineLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { TaskListRow } from './taskRows';

	type Row = Extract<TaskListRow, { kind: 'task' }>;
	let {
		row,
		selected,
		today,
		myInitials,
		onopen,
		ontoggle,
		onexpand
	}: {
		row: Row;
		selected: boolean;
		today: number;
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
	class:done={t.done}
	style={spaceStyle(row.space)}
	style:margin-left={`${row.level * 44}px`}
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
		{#if t.done}<Icon name="check" size={16} strokeWidth={3} />{/if}
	</button>
	<div class="body">
		{#if row.parentTitle}<div class="parent"><Icon name="subtask" size={14} />{row.parentTitle}</div>{/if}
		<div class="title">{t.title}</div>
		{#if t.desc}<div class="desc">{t.desc.split('\n')[0]}</div>{/if}
		<div class="meta">
			{#if row.showSpace}<span class="space"><span class="dot"></span>{row.space.name}</span>{/if}
			{#if row.projectName}<span class="space"><Icon name="folder" size={16} />{row.projectName}</span>{/if}
			{#if row.showDay && t.day != null}<span><Icon name="calendar" size={16} />{dayLabel(t.day, today)}</span>{/if}
			{#if t.time}<span><Icon name="clock" size={16} />{t.time}{t.durationMinutes ? ` · ${durationLabel(t.durationMinutes)}` : ''}</span
				>{:else if t.durationMinutes}<span><Icon name="hourglass" size={16} />{durationLabel(t.durationMinutes)}</span>{/if}
			{#if t.deadline != null}<span class:late={!t.done && t.deadline < today}><Icon name="calendar" size={16} />Deadline {deadlineLabel(t)}</span>{/if}
			{#if t.prio < 4}<span class="prio"><Icon name="flag" size={16} />{prioMarks(t.prio)}</span>{/if}
			{#if t.recurrence}<span><Icon name="repeat" size={16} />{recurrenceLabel(t.recurrence)}</span>{/if}
			{#if t.location}<span><Icon name="place" size={16} />{t.location}</span>{/if}
			{#each t.tags as tag (tag)}<span class="tag">#{tag}</span>{/each}
		</div>
	</div>
	{#if row.progress}
		<button
			class="count"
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
	{#if who}<span class="who" title={t.who === ME ? 'You' : t.who}>{who}</span>{/if}
</div>

<style>
	.row {
		display: flex;
		align-items: flex-start;
		gap: 16px;
		padding: 14px 16px;
		border-radius: 18px;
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
	.tick {
		width: 28px;
		height: 28px;
		border-radius: 50%;
		border: 2.5px solid var(--main);
		background: var(--tint);
		padding: 0;
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		color: #fff;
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
		gap: 6px;
	}
	.parent {
		display: flex;
		align-items: center;
		gap: 4px;
		font-size: 13px;
		color: var(--faint);
	}
	.title {
		font-size: 17px;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.desc {
		font-size: 15px;
		color: var(--muted);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.meta {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px 18px;
		font-size: 14px;
		color: var(--muted);
	}
	.meta:empty {
		display: none;
	}
	.meta > span {
		display: flex;
		align-items: center;
		gap: 6px;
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
		height: 36px;
		padding: 0 12px;
		border-radius: 999px;
		border: 0;
		background: var(--tint);
		color: var(--ink);
		font-size: 15px;
		font-weight: 700;
		display: flex;
		align-items: center;
		gap: 4px;
		flex: none;
	}
	.who {
		width: 32px;
		height: 32px;
		border-radius: 50%;
		background: var(--neutral-container);
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 14px;
		font-weight: 500;
		flex: none;
	}
</style>
