<script lang="ts">
	import { ME } from '$lib/data/tasks/Task';
	import { deadlineLabel, whenLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { reminderLabel } from '$lib/logic/tasks/reminders';
	import { prioLabel } from '$lib/logic/tasks/TaskLanguage';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { TaskDetailState } from '$lib/ui/tasks/TasksViewModel.svelte';

	/**
	 * The task picked on Timeline, under the month (a wide window): what Tasks' detail says of it, made small enough for
	 * the month and the task to stay in sight together on a laptop. Its subtasks are a count; the whole of it is in the list.
	 * Narrower it is [front], in a dialog over the day, as Tasks' detail in the centre.
	 */
	let {
		detail,
		front = false,
		today,
		reminderLead,
		onclose,
		onedit,
		ondelete,
		ontoggle,
		onstart,
		ontomorrow,
		listHref
	}: {
		detail: TaskDetailState;
		/** In a dialog in front of the day, not under the month. */
		front?: boolean;
		today: number;
		reminderLead: number | null;
		onclose: () => void;
		onedit: () => void;
		ondelete: () => void;
		ontoggle: () => void;
		onstart: () => void;
		ontomorrow: () => void;
		/** The task in Tasks' list, whole. */
		listHref: string;
	} = $props();

	const t = $derived(detail.task);

	interface Fact {
		icon: string;
		label: string;
		value: string;
		href?: string;
	}
	const facts = $derived.by<Fact[]>(() => {
		const f: Fact[] = [];
		const when = whenLabel(t, today);
		if (when) f.push({ icon: 'calendar', label: 'When', value: when });
		if (t.durationMinutes) f.push({ icon: 'hourglass', label: 'Duration', value: durationLabel(t.durationMinutes) });
		const deadline = deadlineLabel(t);
		if (deadline) f.push({ icon: 'deadline', label: 'Deadline', value: deadline });
		if (t.prio < 4) f.push({ icon: 'flag', label: 'Priority', value: prioLabel(t.prio) });
		const reminders = t.reminders.map((r) => reminderLabel(r, today));
		if (reminderLead != null && t.time) reminders.unshift(reminderLabel({ kind: 'before', minutes: reminderLead }, today));
		if (reminders.length > 0) f.push({ icon: 'bell', label: 'Reminders', value: [...new Set(reminders)].join(', ') });
		if (t.tags.length > 0) f.push({ icon: 'tag', label: 'Tags', value: t.tags.map((x) => `#${x}`).join(' ') });
		if (t.who) f.push({ icon: 'person', label: 'Assigned to', value: t.who === ME ? 'You' : t.who });
		if (t.location) f.push({ icon: 'place', label: 'Place', value: t.location });
		if (t.recurrence) f.push({ icon: 'repeat', label: 'Repeat', value: recurrenceLabel(t.recurrence) });
		if (detail.note) f.push({ icon: 'note', label: 'Note', value: detail.note.title, href: noteHref(detail.note.id) });
		if (detail.subtasks.length > 0) {
			const done = detail.subtasks.filter((s) => s.done).length;
			f.push({ icon: 'subtask', label: 'Subtasks', value: `${done}/${detail.subtasks.length} subtasks`, href: listHref });
		}
		return f;
	});
</script>

<article class="task" class:front style={spaceStyle(detail.space)} aria-label={t.title}>
	<div class="bar">
		<span class="where"><span class="dot"></span>{detail.space.name}{detail.project ? ` · ${detail.project.name}` : ''}</span>
		<button class="round" aria-label="Edit task" title="Edit (E)" onclick={onedit}><Icon name="edit" size={18} /></button>
		<button class="round" aria-label="Delete task" title="Delete" onclick={ondelete}><Icon name="trash" size={18} /></button>
		<button class="round" aria-label="Close (Esc)" title="Close (Esc)" onclick={onclose}><Icon name="close" size={18} /></button>
	</div>
	<div class="headline">
		<button class="tick" class:done={t.done} aria-label={t.done ? 'Reopen task' : 'Complete task'} onclick={ontoggle}>
			{#if t.done}<Icon name="check" size={16} strokeWidth={3} />{/if}
		</button>
		<div class="words">
			{#if detail.parent}<span class="parent"><Icon name="subtask" size={13} />{detail.parent.title}</span>{/if}
			<h2 class:struck={t.done}>{t.title}</h2>
			{#if t.desc}<p>{t.desc}</p>{/if}
		</div>
	</div>
	{#if facts.length > 0}
		<ul class="facts">
			{#each facts as f (f.label)}
				<li title={f.label}>
					<Icon name={f.icon} size={15} />
					<span class="label">{f.label}</span>
					{#if f.href}<a href={f.href}>{f.value}</a>{:else}<span>{f.value}</span>{/if}
				</li>
			{/each}
		</ul>
	{/if}
	<div class="actions">
		{#if !t.done}
			<button onclick={onstart}><Icon name="play" size={15} />{t.started ? 'Back to to-do' : 'In progress'}</button>
			<button onclick={ontomorrow}><Icon name="calendar" size={15} />Tomorrow</button>
		{/if}
		<a class="open" href={listHref}>Show in the list<Icon name="chevronRight" size={15} /></a>
	</div>
</article>

<style>
	/* a card as the month's, the space's colour on its edge */
	.task {
		border-radius: 24px;
		border: 1px solid color-mix(in srgb, var(--outline) 45%, transparent);
		border-left: 5px solid var(--main);
		padding: 10px 14px 12px 16px;
		display: flex;
		flex-direction: column;
		gap: 8px;
		color: var(--text);
	}
	/* in front of the day, over the dimmed page: its own ground, and an edge as Tasks' detail in the centre has */
	.front {
		background: var(--surface);
		border: 2px solid color-mix(in srgb, var(--outline) 75%, transparent);
		border-left: 5px solid var(--main);
		border-radius: 28px;
		box-shadow: 0 24px 64px rgba(0, 0, 0, 0.5);
		padding: 16px 18px 18px 20px;
		gap: 10px;
	}
	:global(:root:not([data-colour='low'])) .front {
		border: 3px solid var(--main);
		border-left-width: 5px;
	}
	/* on a phone a sheet from the bottom: the sheet is its ground and its edge */
	@media (max-width: 860px) {
		.front,
		:global(:root:not([data-colour='low'])) .front {
			background: none;
			border: 0;
			border-radius: 0;
			box-shadow: none;
			padding: 0 20px 24px;
		}
	}
	.bar {
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.where {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		gap: 7px;
		font-size: 13px;
		font-weight: 500;
		color: var(--ink);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: var(--main);
		flex: none;
	}
	.round {
		width: 32px;
		height: 32px;
		flex: none;
		border-radius: 50%;
		border: 1px solid color-mix(in srgb, var(--text) 18%, transparent);
		background: var(--chip);
		color: var(--text);
		display: grid;
		place-items: center;
	}
	.round:hover {
		background: color-mix(in srgb, var(--chip) 82%, var(--text));
	}
	.headline {
		display: flex;
		gap: 12px;
		align-items: flex-start;
	}
	.tick {
		width: 26px;
		height: 26px;
		margin-top: 1px;
		flex: none;
		border-radius: 50%;
		border: 2.5px solid var(--main);
		background: var(--tint);
		padding: 0;
		color: #fff;
		display: grid;
		place-items: center;
	}
	.tick:hover {
		background: color-mix(in srgb, var(--main) 25%, var(--tint));
	}
	.tick.done {
		background: var(--main);
	}
	.words {
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.parent {
		display: flex;
		align-items: center;
		gap: 5px;
		font-size: 13px;
		color: var(--muted);
	}
	h2 {
		margin: 0;
		font-size: 20px;
		line-height: 1.25;
		font-weight: 700;
		color: var(--ink);
		overflow-wrap: anywhere;
	}
	.struck {
		text-decoration: line-through;
		color: var(--faint);
	}
	/* a long description in two lines: the rest is in Tasks */
	p {
		margin: 2px 0 0;
		font-size: 14px;
		color: var(--muted);
		display: -webkit-box;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		-webkit-box-orient: vertical;
		overflow: hidden;
		white-space: pre-wrap;
	}
	.facts {
		list-style: none;
		margin: 0;
		padding: 8px 0 0 38px;
		border-top: 1px solid var(--line);
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
		gap: 4px 14px;
		font-size: 14px;
	}
	.facts li {
		display: flex;
		align-items: center;
		gap: 7px;
		min-width: 0;
		color: var(--muted);
	}
	.facts li > :last-child {
		color: var(--text);
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	/* the icon says what it is; the word is for a screen reader */
	.label {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip-path: inset(50%);
	}
	.facts a {
		text-decoration: underline;
		text-decoration-color: var(--handle);
		text-underline-offset: 2px;
	}
	.actions {
		display: flex;
		align-items: center;
		flex-wrap: wrap;
		gap: 8px;
		padding-left: 38px;
	}
	.actions button,
	.open {
		height: 32px;
		padding: 0 12px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		color: var(--muted);
		font-size: 13px;
		display: flex;
		align-items: center;
		gap: 6px;
		text-decoration: none;
	}
	.actions button:hover,
	.open:hover {
		background: var(--chip);
	}
	.open {
		margin-left: auto;
		padding-right: 8px;
		border-color: transparent;
	}
</style>
