<script lang="ts">
	import { ME, type Task } from '$lib/data/tasks/Task';
	import { dateLabel } from '$lib/logic/time';
	import { dayLabel, deadlineLabel, whenLabel } from '$lib/logic/dates';
	import { durationLabel } from '$lib/logic/tasks/durations';
	import { withTaskCore } from '$lib/logic/add/activeCore.svelte';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { reminderLabel } from '$lib/logic/tasks/reminders';
	import { prioLabel } from '$lib/logic/tasks/TaskLanguage';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { TaskDetailState } from './TasksViewModel.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let {
		detail,
		mode,
		today,
		reminderLead,
		onmode,
		onclose,
		onedit,
		ondelete,
		ontoggle,
		ontoggleSub,
		onopen,
		onaddSub,
		onstart,
		ontomorrow
	}: {
		detail: TaskDetailState;
		mode: 'side' | 'center';
		today: number;
		reminderLead: number | null;
		onmode: (m: 'side' | 'center') => void;
		onclose: () => void;
		onedit: () => void;
		ondelete: () => void;
		ontoggle: () => void;
		ontoggleSub: (t: Task) => void;
		onopen: (t: Task) => void;
		onaddSub: (text: string) => void;
		onstart: () => void;
		ontomorrow: () => void;
	} = $props();

	const t = $derived(detail.task);
	const doneSubs = $derived(detail.subtasks.filter((s) => s.done).length);
	const reminders = $derived.by(() => {
		const list = t.reminders.map((r) => reminderLabel(r, today));
		if (reminderLead != null && t.time) list.unshift(reminderLabel({ kind: 'before', minutes: reminderLead }, today));
		return [...new Set(list)];
	});
	let subText = $state('');

	interface Field {
		icon: string;
		label: string;
		value: string;
		href?: string;
	}
	const fields = $derived.by<Field[]>(() => {
		const f: Field[] = [];
		// its date once ("Fri 30 Oct", "Tomorrow"); gone by, "Overdue" and the day it was (TaskScreen.kt since 0.25)
		const when = t.day != null && t.day < today ? `Overdue · ${dateLabel(t.day)}${t.time ? `, ${t.time}` : ''}` : whenLabel(t, today);
		if (when) f.push({ icon: 'calendar', label: 'When', value: when });
		const deadline = deadlineLabel(t);
		if (deadline) f.push({ icon: 'deadline', label: 'Deadline', value: deadline });
		if (reminders.length > 0) f.push({ icon: 'bell', label: 'Reminders', value: reminders.join(', ') });
		if (t.prio < 4) f.push({ icon: 'flag', label: 'Priority', value: prioLabel(t.prio) });
		if (detail.project) f.push({ icon: projectIconName(detail.project.icon), label: 'Project', value: detail.project.name });
		if (t.durationMinutes) f.push({ icon: 'hourglass', label: 'Duration', value: durationLabel(t.durationMinutes) });
		if (t.tags.length > 0) f.push({ icon: 'tag', label: 'Tags', value: t.tags.map((x) => `#${x}`).join(' ') });
		if (t.who) f.push({ icon: 'person', label: 'Assigned to', value: t.who === ME ? 'You' : t.who });
		if (t.location) f.push({ icon: 'place', label: 'Place', value: t.location });
		// what was written on Add, before AI tidied it (a task from a note keeps its words for Extract)
		if (t.noteId == null && t.source.trim() !== '' && t.source !== t.title) f.push({ icon: 'sparkle', label: 'Written as', value: `“${t.source}”` });
		if (t.recurrence) {
			const h = t.habit;
			f.push({ icon: 'repeat', label: 'Repeat', value: recurrenceLabel(t.recurrence) + (h.total > 0 ? ` · streak ${withTaskCore(core => core.recurrence.currentStreak(t, today))}, best ${h.best}` : '') });
		}
		if (detail.note) f.push({ icon: 'note', label: 'Note', value: detail.note.title, href: noteHref(detail.note.id) });
		return f;
	});
</script>

<article class="card" class:center={mode === 'center'} style={spaceStyle(detail.space)} aria-label={t.title}>
	<div class="top">
		<div class="bar">
			{#if phone.current}<button class="round" aria-label="Back to tasks" onclick={onclose}><Icon name="back" size={22} /></button>{/if}
			<span class="pill"><span class="dot"></span><span class="where">{detail.space.name}{detail.project ? ` · ${detail.project.name}` : ''}</span></span>
			{#if !phone.current}
				<div class="seg" role="group" aria-label="Open tasks">
					<button aria-pressed={mode === 'side'} aria-label="Open on the side" title="On the side" onclick={() => onmode('side')}
						><Icon name="sidePanel" size={18} /></button
					>
					<button aria-pressed={mode === 'center'} aria-label="Open in the center" title="In the center" onclick={() => onmode('center')}
						><Icon name="centerPanel" size={18} /></button
					>
				</div>
			{/if}
			<button class="round edit" aria-label="Edit task" title="Edit (E)" onclick={onedit}><Icon name="edit" /></button>
			<button class="round" aria-label="Delete task" title="Delete" onclick={ondelete}><Icon name="trash" /></button>
			{#if !phone.current}<button class="round" aria-label="Close (Esc)" title="Close (Esc)" onclick={onclose}><Icon name="close" /></button>{/if}
		</div>
		<div class="headline">
			<button class="tick" class:done={t.done} aria-label={t.done ? 'Reopen task' : 'Complete task'} onclick={ontoggle}>
				{#if t.done}<Icon name="check" size={18} strokeWidth={3} />{/if}
			</button>
			<div>
				{#if detail.parent}
					<button class="parent" onclick={() => onopen(detail.parent!)}><Icon name="subtask" size={14} />{detail.parent.title}</button>
				{/if}
				<h2 class:struck={t.done}>{t.title}</h2>
				{#if t.desc}<p>{t.desc}</p>{/if}
			</div>
		</div>
	</div>

	<div class="sheet">
	{#if fields.length > 0}
		<div class="fields">
			{#each fields as f (f.label)}
				<div class="field">
					<Icon name={f.icon} />
					<div>
						<div class="label">{f.label}</div>
						{#if f.href}<a class="value" href={f.href}>{f.value}</a>{:else}<div class="value">{f.value}</div>{/if}
					</div>
				</div>
			{/each}
		</div>
	{/if}

	{#if !t.done}
		<div class="quick">
			<button onclick={onstart}><Icon name="play" size={16} />{t.started ? 'Back to to-do' : 'In progress'}</button>
			<button onclick={ontomorrow}><Icon name="calendar" size={16} />Tomorrow</button>
		</div>
	{/if}

	{#if !detail.parent}
		<section class="subs">
			<h3>Subtasks{detail.subtasks.length > 0 ? ` · ${doneSubs}/${detail.subtasks.length}` : ''}</h3>
			{#each detail.subtasks as s (s.id)}
				<div class="sub">
					<button class="small-tick" class:done={s.done} aria-label={`${s.done ? 'Reopen' : 'Complete'} “${s.title}”`} onclick={() => ontoggleSub(s)}>
						{#if s.done}<Icon name="check" size={14} strokeWidth={3} />{/if}
					</button>
					<button class="sub-title" class:struck={s.done} onclick={() => onopen(s)}>{s.title}</button>
					{#if s.day != null}<span class="when">{s.day - today <= 1 && s.day >= today ? dayLabel(s.day, today) : dateLabel(s.day)}</span>{/if}
				</div>
			{/each}
			<form
				class="add-sub"
				onsubmit={(e) => {
					e.preventDefault();
					if (subText.trim()) onaddSub(subText);
					subText = '';
				}}
			>
				<Icon name="plus" size={18} />
				<input bind:value={subText} placeholder="Add a subtask" aria-label="Add a subtask" />
			</form>
		</section>
	{/if}
	</div>
</article>

<style>
	.card {
		border-radius: 28px;
		overflow: hidden;
		/* beside the list, on the same white or black: an edge that can be seen, as the board's cards */
		border: 1px solid color-mix(in srgb, var(--outline) 45%, transparent);
		background: var(--surface);
		color: var(--text);
	}
	/* in the centre, over the dimmed page: an edge that says where it ends, the space's colour in high colour (as a note's) */
	.center {
		border: 2px solid color-mix(in srgb, var(--outline) 75%, transparent);
		box-shadow: 0 24px 64px rgba(0, 0, 0, 0.5);
	}
	:global(:root:not([data-colour='low'])) .center {
		border: 3px solid var(--main);
	}
	@media (max-width: 860px) {
		.center,
		:global(:root:not([data-colour='low'])) .center {
			border: 0;
			box-shadow: none;
		}
	}
	.top {
		background: var(--main);
		color: #fff;
		padding: 20px 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 20px;
	}
	.bar {
		display: flex;
		align-items: center;
		gap: 10px;
		flex-wrap: wrap;
	}
	.pill {
		min-height: 40px;
		padding: 4px 16px;
		border-radius: 999px;
		background: var(--pill);
		display: flex;
		align-items: center;
		gap: 10px;
		font-size: 15px;
		font-weight: 500;
		max-width: 100%;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: #fff;
		flex: none;
	}
	.where {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.seg {
		margin-left: auto;
		height: 40px;
		padding: 3px;
		border-radius: 999px;
		background: var(--pill);
		display: flex;
		gap: 2px;
	}
	.seg button {
		width: 40px;
		height: 34px;
		border-radius: 999px;
		border: 0;
		background: transparent;
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.seg button[aria-pressed='true'] {
		background: #fff;
		color: var(--main);
	}
	.round {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		border: 0;
		background: var(--pill);
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.round:hover,
	.seg button:not([aria-pressed='true']):hover {
		background: color-mix(in srgb, var(--pill) 80%, white);
	}
	.headline {
		display: flex;
		gap: 16px;
		align-items: flex-start;
	}
	.tick {
		width: 32px;
		height: 32px;
		border-radius: 50%;
		border: 3px solid #fff;
		background: transparent;
		padding: 0;
		flex: none;
		margin-top: 4px;
		color: var(--main);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.tick.done {
		background: #fff;
	}
	h2 {
		margin: 0;
		font-size: 30px;
		line-height: 1.15;
		font-weight: 700;
		letter-spacing: -0.5px;
		overflow-wrap: anywhere;
	}
	.center h2 {
		font-size: 36px;
	}
	.struck {
		text-decoration: line-through;
		opacity: 0.8;
	}
	.top p {
		margin: 10px 0 0;
		font-size: 16px;
		color: #dce6fb;
		white-space: pre-wrap;
	}
	.parent {
		border: 0;
		background: none;
		color: rgba(255, 255, 255, 0.85);
		display: flex;
		align-items: center;
		gap: 6px;
		padding: 0;
		margin-bottom: 6px;
		font-size: 14px;
	}
	.fields {
		padding: 24px;
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 22px 20px;
	}
	.center .fields {
		grid-template-columns: repeat(3, minmax(0, 1fr));
	}
	.field {
		display: flex;
		gap: 14px;
		color: var(--muted);
		min-width: 0;
	}
	.label {
		font-size: 13px;
		color: var(--faint);
	}
	.value {
		font-size: 16px;
		color: var(--text);
		margin-top: 4px;
		display: block;
		overflow-wrap: anywhere;
	}
	a.value {
		text-decoration: underline;
		text-decoration-color: var(--handle);
	}
	.quick {
		display: flex;
		gap: 8px;
		padding: 0 24px 18px;
	}
	.quick button {
		height: 36px;
		padding: 0 14px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		display: flex;
		align-items: center;
		gap: 6px;
		color: var(--muted);
	}
	.quick button:hover {
		background: var(--chip);
	}
	.subs {
		border-top: 1px solid var(--line);
		padding: 18px 24px 20px;
	}
	h3 {
		margin: 0 0 8px;
		font-size: 16px;
		font-weight: 700;
	}
	.sub {
		display: flex;
		align-items: center;
		gap: 14px;
		padding: 8px 0;
	}
	.small-tick {
		width: 26px;
		height: 26px;
		border-radius: 50%;
		border: 2.5px solid var(--main);
		background: var(--tint);
		padding: 0;
		flex: none;
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.small-tick.done {
		background: var(--main);
	}
	.sub-title {
		flex: 1;
		text-align: left;
		border: 0;
		background: none;
		padding: 0;
		font-size: 16px;
		color: var(--text);
	}
	.sub-title.struck {
		color: var(--faint);
	}
	.when {
		font-size: 13px;
		color: var(--faint);
	}
	.add-sub {
		display: flex;
		align-items: center;
		gap: 14px;
		padding: 8px 4px 0;
		color: var(--faint);
	}
	.add-sub input {
		flex: 1;
		border: 0;
		outline: none;
		background: transparent;
		font-size: 16px;
	}
	/* low colour: the header on the page's grey (Space.header); the title in the space's ink, its marks in its colour */
	:global(:root[data-colour='low']) .top {
		background: var(--backdrop);
		color: var(--text);
	}
	:global(:root[data-colour='low']) .pill,
	:global(:root[data-colour='low']) .seg,
	:global(:root[data-colour='low']) .round {
		background: var(--neutral-container);
	}
	:global(:root[data-colour='low']) .round,
	:global(:root[data-colour='low']) .seg button {
		color: var(--text);
	}
	:global(:root[data-colour='low']) .seg button[aria-pressed='true'] {
		background: var(--main);
		color: #fff;
	}
	:global(:root[data-colour='low']) .round:hover,
	:global(:root[data-colour='low']) .seg button:not([aria-pressed='true']):hover {
		background: color-mix(in srgb, var(--neutral-container) 88%, var(--text));
	}
	:global(:root[data-colour='low']) .dot {
		background: var(--main);
	}
	:global(:root[data-colour='low']) .tick {
		border-color: var(--main);
		color: #fff;
	}
	:global(:root[data-colour='low']) .tick.done {
		background: var(--main);
	}
	:global(:root[data-colour='low']) h2 {
		color: var(--ink);
	}
	:global(:root[data-colour='low']) .top p,
	:global(:root[data-colour='low']) .parent {
		color: var(--muted);
	}
	/* a page of its own, as on Android (TaskScreen.kt): the space's colour above, the task on the white sheet */
	@media (max-width: 860px) {
		.card {
			min-height: 100%;
			display: flex;
			flex-direction: column;
			border: 0;
			border-radius: 0;
			background: var(--main);
		}
		:global(:root[data-colour='low']) .card {
			background: var(--backdrop);
		}
		.top {
			padding: calc(16px + var(--safe-top)) 20px 26px;
			gap: 18px;
		}
		.bar {
			flex-wrap: nowrap;
			gap: 8px;
		}
		.round {
			width: 44px;
			height: 44px;
			flex: none;
		}
		.pill {
			min-width: 0;
			white-space: nowrap;
		}
		.round.edit {
			margin-left: auto;
		}
		.headline {
			gap: 14px;
		}
		.center h2 {
			font-size: 27px;
			line-height: 1.22;
			letter-spacing: -0.3px;
		}
		.tick {
			margin-top: 0;
		}
		.sheet {
			flex: 1;
			border-radius: 32px 32px 0 0;
			background: var(--surface);
			padding: 10px 4px calc(24px + var(--safe-bottom));
		}
		.center .fields {
			grid-template-columns: minmax(0, 1fr);
			gap: 20px;
			padding: 22px 20px;
		}
		.field {
			gap: 18px;
		}
		.value {
			margin-top: 2px;
		}
		.quick {
			padding: 2px 20px 20px;
		}
		.quick button {
			height: 42px;
			padding: 0 18px;
			font-size: 15px;
		}
		.subs {
			border-top: 0;
			padding: 8px 20px 20px;
		}
		.sub {
			padding: 11px 0;
		}
	}
</style>
