<script lang="ts">
	import { ME } from '$lib/data/tasks/Task';
	import { personInitials } from '$lib/data/spaces/Space';
	import { deadlineLabel, whenLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { BoardCard, BoardGroup } from './taskBoard';

	/** A task on the board (TaskBoard): what its row in the list says, without what its column already says. */
	let {
		card,
		group,
		selected,
		armed = false,
		dragged = false,
		draggable = true,
		today,
		myInitials,
		onopen,
		ontoggle,
		ondragstart,
		ondragend
	}: {
		card: BoardCard;
		group: BoardGroup;
		selected: boolean;
		/** Its right-click menu is open. */
		armed?: boolean;
		/** It is being dragged to another column. */
		dragged?: boolean;
		/** It can be dragged by the browser (with a mouse); a finger drags it with a long press (TaskBoard). */
		draggable?: boolean;
		today: number;
		myInitials: string;
		onopen: () => void;
		ontoggle: () => void;
		ondragstart: (e: DragEvent) => void;
		ondragend: () => void;
	} = $props();

	const t = $derived(card.task);
	const who = $derived(t.who === ME ? myInitials : t.who ? personInitials(t.who) : '');
	const when = $derived(group === 'day' ? t.time || null : whenLabel(t, today));
</script>

<div
	class="card"
	class:selected
	class:armed
	class:dragged
	class:done={t.done}
	style={spaceStyle(card.space)}
	role="option"
	aria-selected={selected}
	tabindex="-1"
	draggable={draggable ? 'true' : 'false'}
	data-task={t.id}
	onclick={onopen}
	onkeydown={(e) => {
		if (e.key === 'Enter') onopen();
	}}
	{ondragstart}
	{ondragend}
>
	{#if card.parentTitle}<div class="parent"><Icon name="subtask" size={14} /><span>{card.parentTitle}</span></div>{/if}
	<div class="head">
		<button
			class="tick"
			class:progress={card.inProgress && !t.done}
			aria-label={`${t.done ? 'Reopen' : 'Complete'} “${t.title}”`}
			draggable="false"
			onclick={(e) => {
				e.stopPropagation();
				ontoggle();
			}}
		>
			{#if t.done}<Icon name="check" size={12} strokeWidth={3} />{/if}
		</button>
		<div class="title">{t.title}</div>
		{#if who && group !== 'who'}<span class="who" class:me={t.who === ME} title={t.who === ME ? 'You' : t.who}>{who}</span>{/if}
	</div>
	{#if t.desc}<div class="desc">{t.desc.split('\n')[0]}</div>{/if}
	<div class="meta">
		{#if card.showSpace && group !== 'space'}<span class="space"><span class="dot"></span>{card.space.name}</span>{/if}
		{#if card.projectName}<span class="space"><Icon name={card.projectIcon} size={14} />{card.projectName}</span>{/if}
		{#if when}<span class:late={!t.done && t.day != null && t.day < today}><Icon name={t.time ? 'clock' : 'calendar'} size={14} />{when}</span>{/if}
		{#if t.durationMinutes}<span><Icon name="hourglass" size={14} />{durationLabel(t.durationMinutes)}</span>{/if}
		{#if t.deadline != null}<span class:late={!t.done && t.deadline < today}><Icon name="deadline" size={14} />{deadlineLabel(t)}</span>{/if}
		{#if t.prio < 4 && group !== 'priority'}<span class="prio"><Icon name="flag" size={14} />{prioMarks(t.prio)}</span>{/if}
		{#if t.recurrence}<span><Icon name="repeat" size={14} />{recurrenceLabel(t.recurrence)}</span>{/if}
		{#each t.tags as tag (tag)}<span class="tag">#{tag}</span>{/each}
		{#if card.progress}<span class="count" class:all={card.progress[0] === card.progress[1]} title="Subtasks done"
				><Icon name="subtask" size={14} />{card.progress[0]}/{card.progress[1]}</span
			>{/if}
	</div>
</div>

<style>
	.card {
		position: relative;
		display: flex;
		flex-direction: column;
		gap: 6px;
		padding: 11px 12px 12px;
		border-radius: 14px;
		background: var(--surface);
		/* an edge that can be seen on the column, in both themes */
		border: 1px solid color-mix(in srgb, var(--outline) 45%, transparent);
		box-shadow: 0 1px 2px rgba(16, 16, 22, 0.06);
		color: var(--text);
		cursor: grab;
		outline: none;
		user-select: none;
		-webkit-user-select: none;
		/* a long press is the card's own (its menu, then dragging it): no callout of the browser */
		-webkit-touch-callout: none;
		transition:
			box-shadow 0.12s ease,
			border-color 0.12s ease,
			opacity 0.12s ease;
	}
	.card:hover {
		border-color: color-mix(in srgb, var(--outline) 80%, transparent);
		box-shadow: var(--shadow-float);
	}
	.card.selected {
		border-color: var(--main);
		box-shadow: inset 0 0 0 1px var(--main);
	}
	.card.armed {
		border-color: var(--main);
		box-shadow: inset 0 0 0 2px var(--main);
	}
	/* the copy that goes with a finger (TaskBoard), lifted */
	.card:global(.ghost) {
		border-color: var(--main);
		box-shadow: var(--shadow-menu);
		transition: none;
	}
	/* the card left behind while its copy goes with the pointer */
	.card.dragged {
		opacity: 0.4;
		border-style: dashed;
		box-shadow: none;
	}
	.parent {
		display: flex;
		align-items: center;
		gap: 4px;
		font-size: 12.5px;
		color: var(--faint);
		min-width: 0;
	}
	.parent span {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.head {
		display: flex;
		align-items: flex-start;
		gap: 10px;
	}
	.tick {
		position: relative;
		width: 20px;
		height: 20px;
		margin-top: 1px;
		border-radius: 50%;
		border: 2px solid var(--main);
		background: var(--tint);
		padding: 0;
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		color: #fff;
		cursor: pointer;
	}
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
	.title {
		flex: 1;
		min-width: 0;
		font-size: 15px;
		line-height: 1.4;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.done .title {
		color: var(--faint);
		text-decoration: line-through;
	}
	.desc {
		font-size: 13.5px;
		color: var(--muted);
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		overflow: hidden;
		overflow-wrap: anywhere;
	}
	.meta {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 4px 12px;
		font-size: 12.5px;
		color: var(--muted);
	}
	.meta:empty {
		display: none;
	}
	.meta > span {
		display: flex;
		align-items: center;
		gap: 4px;
		min-width: 0;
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
		flex: none;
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
		height: 22px;
		padding: 0 8px;
		border-radius: 12px;
		background: var(--chip);
		color: var(--ink);
		font-size: 12.5px;
		font-weight: 700;
		display: flex;
		align-items: center;
		gap: 4px;
	}
	.count.all {
		background: var(--tint);
	}
	.who {
		width: 24px;
		height: 24px;
		margin: -1px 0 -2px;
		border-radius: 50%;
		background: var(--neutral-container);
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 11px;
		font-weight: 500;
		flex: none;
	}
	.who.me {
		background: var(--accent);
		color: var(--on-accent);
	}
</style>
