<script lang="ts">
	import { onDestroy, untrack } from 'svelte';
	import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
	import { putAway, type NoteHeader } from '$lib/data/notes/Note';
	import { personKey } from '$lib/data/spaces/Space';
	import { ME, type Recurrence, type Reminder, type RepeatUnit, type Task } from '$lib/data/tasks/Task';
	import { parseTask, taskCore } from '$lib/logic/core/sharedCore';
	import { dayOf } from '$lib/logic/pool/labels';
	import { daysOffered } from '$lib/logic/pool/offered';
	import { durationLabel, durationSuggestions } from '$lib/logic/tasks/durations';
	import { reminderLabel, timeOf } from '$lib/logic/tasks/reminders';
	import { formatTime, prioLabel, projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import { parentCandidates } from '$lib/logic/tasks/tasks';
	import { isoDate, isoTime, parseIsoDate, parseIsoDateTime } from '$lib/logic/time';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref } from '$lib/ui/navigation';
	import LineField from '$lib/ui/pool/LineField.svelte';
	import TaskBox from '$lib/ui/pool/TaskBox.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { TaskEdit } from './TaskEdit.svelte';
	import type { TaskOpens } from './taskView.svelte';

	/**
	 * A task, open: the line it could have been written in, to change as it was written, and under it what is changed most
	 * (the day, who for, the priority) with a click. All the rest is behind Details. What is changed is saved at once.
	 */
	let {
		task: t,
		place,
		onclose,
		onopen
	}: { task: Task; /** Where it is open, when that can be chosen. */ place?: { beside: boolean; onplace: (at: TaskOpens) => void }; onclose: () => void; /** Opens another task: its own, or one under it. */ onopen: (id: TaskId) => void } = $props();

	const { app, vm, tasks, toast } = shell();
	// svelte-ignore state_referenced_locally (a form is of one task: another one is another form)
	const edit = new TaskEdit(app, vm, toast, t.id);
	$effect.pre(() => {
		// its project's name and its person's are of the pool, its day is said from today
		void [vm.pool, vm.today];
		const now = t;
		untrack(() => edit.show(now));
	});
	onDestroy(() => void edit.keepLine());

	const pool = $derived(vm.pool);
	const space = $derived(pool.space(t.space)!);
	const subtasks = $derived(pool.subtasksOf(t.id));
	const parent = $derived(pool.task(t.parentId));
	const days = $derived(daysOffered(vm.today));
	const otherDay = $derived(t.day != null && !days.some((d) => d.day === t.day));
	const people = $derived(space.people.map((p) => p.name));

	let picking = $state(false);
	let details = $state(false);
	let subtask = $state('');

	// ---- the notes to link, read when Details is open ----
	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => {
		if (!details && !t.noteId) return;
		return app.notes.observeNoteHeaders().subscribe((v) => (notes = v));
	});
	const note = $derived(notes.find((n) => n.id === t.noteId) ?? null);
	const spaceNotes = $derived(notes.filter((n) => n.space === t.space && (!putAway(n) || n.id === t.noteId)));
	const parents = $derived(details ? parentCandidates(pool.tasks, t.id).filter((p) => p.space === t.space && !p.done) : []);

	const patch = (p: Partial<Task>) => void edit.put(p);

	function addSubtask() {
		const text = subtask.trim();
		if (!text) return;
		subtask = '';
		const p = parseTask(text, app.clock.now(), vm.settings.dayParts);
		void app.tasks.add({ ...p.toTask(t.space), parentId: t.id }, p.projectToken);
	}

	/** The rule saved keeps its day of the month when it stays of the same kind. */
	function repeat(unit: string, interval = t.recurrence?.interval ?? 1, fromCompletion = t.recurrence?.fromCompletion ?? false) {
		const was = t.recurrence;
		const rule: Recurrence | null =
			unit === ''
				? null
				: {
						unit: unit as RepeatUnit,
						interval: unit === 'Weekday' ? 1 : Math.min(999, Math.max(1, Math.floor(interval) || 1)),
						fromCompletion,
						anchorDay: was?.unit === unit ? was.anchorDay : null
					};
		patch({ recurrence: rule });
	}

	let atMoment = $state(false);
	function remind(value: string) {
		if (value === 'at') atMoment = true;
		else if (value !== '') patch({ reminders: [...t.reminders, { kind: 'before', minutes: Number(value) } satisfies Reminder] });
	}

	const hour = (time: string) => (timeOf(time) == null ? '' : isoTime(timeOf(time)!));
	const DURATIONS = durationSuggestions('');
</script>

{#snippet choice(label: string, on: boolean, onpick: () => void)}
	<button type="button" class="choice" aria-pressed={on} onclick={onpick}>{label}</button>
{/snippet}

{#snippet addField()}
	<form
		class="sub add"
		onsubmit={(e) => {
			e.preventDefault();
			addSubtask();
		}}
	>
		<Icon name="plus" size={18} />
		<input bind:value={subtask} aria-label="Add a subtask" placeholder="Add a subtask" autocomplete="off" />
	</form>
{/snippet}

<article style={spaceStyle(space)} aria-label={t.title}>
	{#if parent}
		<button class="parent" onclick={() => onopen(parent.id)}><Icon name="arrowUp" size={14} /><span>{parent.title}</span></button>
	{/if}
	<div class="head">
		<TaskBox task={t} {space} now={vm.now} size={24} ontoggle={() => void tasks.toggle(t)} />
		<LineField
			value={edit.text}
			marks={edit.line.marks}
			label="The task, in one line"
			hint="What is to be done?"
			size={18}
			maxRows={8}
			onwrite={(text) => (edit.text = text.replace(/\s*\n\s*/g, ' '))}
			onenter={() => void edit.keepLine()}
			onblur={() => void edit.keepLine()}
		/>
		{#if place}
			{@const to = place.beside ? 'Open in the middle' : 'Open at the side'}
			<button class="round" aria-label={to} title={to} onclick={() => place.onplace(place.beside ? 'center' : 'side')}><Icon name={place.beside ? 'middle' : 'sideRight'} size={18} /></button>
		{/if}
		<button class="round" aria-label="Close" title="Close (Esc)" onclick={onclose}><Icon name="close" size={19} /></button>
	</div>

	{#if t.desc && !details}<button class="desc" onclick={() => (details = true)}>{t.desc}</button>{/if}

	{#if subtasks.length > 0}
		<div class="subs" role="group" aria-label="Subtasks">
			{#each subtasks as s (s.id)}
				<div class="sub">
					<TaskBox task={s} {space} now={vm.now} size={20} ontoggle={() => void tasks.toggle(s)} />
					<button class="open" class:done={s.done} onclick={() => onopen(s.id)}>{s.title}</button>
				</div>
			{/each}
			{@render addField()}
		</div>
	{/if}

	<div class="choices" role="group" aria-label="When">
		<h3>When</h3>
		{#each days as d (d.label)}{@render choice(d.label, t.day === d.day, () => void edit.plan(d.day))}{/each}
		{#if picking}
			<input
				type="date"
				class="choice"
				aria-label="Another day"
				value={t.day == null ? '' : isoDate(t.day)}
				{@attach (node) => {
					const input = node as HTMLInputElement;
					input.focus();
					try {
						input.showPicker();
					} catch {
						// written by hand
					}
				}}
				onchange={(e) => {
					const day = parseIsoDate(e.currentTarget.value);
					if (day != null && day > vm.today - 3660) void edit.plan(day);
				}}
				onblur={() => (picking = false)}
			/>
		{:else}
			{@render choice(otherDay ? dayOf(t.day!, vm.today) : 'Pick a day…', otherDay, () => (picking = true))}
		{/if}
		{#if !t.recurrence}{@render choice('No date', t.day == null, () => void edit.plan(null))}{/if}
	</div>

	{#if people.length > 0}
		<div class="choices" role="group" aria-label="Who">
			<h3>Who</h3>
			{@render choice('Me', t.who === ME, () => patch({ who: ME }))}
			{#each people as p (p)}{@render choice(p, t.who === p, () => patch({ who: p }))}{/each}
			{#if t.who !== '' && t.who !== ME && !people.some((p) => personKey(p) === personKey(t.who))}{@render choice(t.who, true, () => {})}{/if}
		</div>
	{/if}

	<div class="choices" role="group" aria-label="Priority">
		<h3>Priority</h3>
		{#each [1, 2, 3] as p (p)}{@render choice(prioLabel(p), t.prio === p, () => patch({ prio: p }))}{/each}
		{@render choice('None', t.prio > 3, () => patch({ prio: 4 }))}
	</div>

	{#if details}
		<div class="details">
			<label class="wide">Description<textarea rows="2" use:grow={t.desc} value={t.desc} onchange={(e) => patch({ desc: e.currentTarget.value.trim() })}></textarea></label>
			<label>Time<input type="time" value={hour(t.time)} onblur={(e) => e.currentTarget.value !== hour(t.time) && patch({ time: formatTime(e.currentTarget.value) })} /></label>
			<label
				>Duration<select value={String(t.durationMinutes ?? '')} onchange={(e) => patch({ durationMinutes: Number(e.currentTarget.value) || null })}>
					<option value="">None</option>
					{#each DURATIONS.includes(t.durationMinutes ?? 0) || !t.durationMinutes ? DURATIONS : [...DURATIONS, t.durationMinutes] as m (m)}<option value={String(m)}>{durationLabel(m)}</option>{/each}
				</select></label
			>
			<label
				>Deadline<input
					type="date"
					value={t.deadline == null ? '' : isoDate(t.deadline)}
					onblur={(e) => {
						const deadline = parseIsoDate(e.currentTarget.value);
						if (deadline !== t.deadline) patch({ deadline, ...(deadline == null ? { deadlineTime: '' } : {}) });
					}}
				/></label
			>
			<label
				>Deadline’s hour<input
					type="time"
					disabled={t.deadline == null}
					value={hour(t.deadlineTime)}
					onblur={(e) => e.currentTarget.value !== hour(t.deadlineTime) && patch({ deadlineTime: formatTime(e.currentTarget.value) })}
				/></label
			>
			<fieldset class="wide">
				<legend>Reminders</legend>
				<div class="reminders">
					{#each t.reminders as r, i (i)}
						<span class="reminder">{reminderLabel(r, vm.today)}<button aria-label={`Remove the reminder: ${reminderLabel(r, vm.today)}`} onclick={() => patch({ reminders: t.reminders.filter((_, j) => j !== i) })}><Icon name="close" size={14} /></button></span>
					{/each}
					{#if atMoment}
						<input
							type="datetime-local"
							aria-label="The reminder’s moment"
							onblur={(e) => {
								const time = parseIsoDateTime(e.currentTarget.value);
								if (time != null) patch({ reminders: [...t.reminders, { kind: 'at', time }] });
								atMoment = false;
							}}
						/>
					{:else}
						<select
							aria-label="Add a reminder"
							value=""
							onchange={(e) => {
								remind(e.currentTarget.value);
								e.currentTarget.value = '';
							}}
						>
							<option value="">Add…</option>
							<option value="0">At its time</option>
							<option value="10">10 min before</option>
							<option value="60">1 h before</option>
							<option value="1440">1 day before</option>
							<option value="at">At a moment…</option>
						</select>
					{/if}
				</div>
			</fieldset>
			<label
				>Repeat<select value={t.recurrence?.unit ?? ''} onchange={(e) => repeat(e.currentTarget.value)}>
					<option value="">Doesn’t repeat</option>
					<option value="Day">By the day</option>
					<option value="Weekday">Every weekday</option>
					<option value="Week">By the week</option>
					<option value="Month">By the month</option>
					<option value="Year">By the year</option>
				</select></label
			>
			{#if t.recurrence}
				{#if t.recurrence.unit !== 'Weekday'}
					<label>Every how many<input type="number" min="1" max="999" value={t.recurrence.interval} onchange={(e) => repeat(t.recurrence!.unit, e.currentTarget.valueAsNumber)} /></label>
				{/if}
				<label class="wide check"
					>Count from when it is completed<input class="toggle" type="checkbox" checked={t.recurrence.fromCompletion} onchange={(e) => repeat(t.recurrence!.unit, t.recurrence!.interval, e.currentTarget.checked)} /></label
				>
				{#if t.habit.total > 0}<p class="wide said">Done {t.habit.total} {t.habit.total === 1 ? 'time' : 'times'}, {taskCore().recurrence.currentStreak(t, vm.today)} in a row now, {t.habit.best} at best</p>{/if}
			{/if}
			<label
				>Project<select value={t.projectId ?? ''} onchange={(e) => patch({ projectId: (e.currentTarget.value || null) as ProjectId | null })}>
					<option value="">None</option>
					{#each pool.projects.filter((p) => p.space === t.space) as p (p.id)}<option value={p.id}>#{projectSlug(p.name)}</option>{/each}
				</select></label
			>
			<label
				>Space<select value={t.space} onchange={(e) => patch({ space: e.currentTarget.value as SpaceId, projectId: null, parentId: null, noteId: null })}>
					{#each pool.spaces as s (s.id)}<option value={s.id}>{s.name}</option>{/each}
				</select></label
			>
			{#if subtasks.length === 0}
				<label
					>Subtask of<select value={t.parentId ?? ''} onchange={(e) => patch({ parentId: (e.currentTarget.value || null) as TaskId | null })}>
						<option value="">None</option>
						{#if parent && !parents.some((p) => p.id === parent.id)}<option value={parent.id}>{parent.title}</option>{/if}
						{#each parents as p (p.id)}<option value={p.id}>{p.title}</option>{/each}
					</select></label
				>
			{/if}
			<label
				>Note<select value={t.noteId ?? ''} onchange={(e) => patch({ noteId: (e.currentTarget.value || null) as NoteId | null })}>
					<option value="">None</option>
					{#each spaceNotes as n (n.id)}<option value={n.id}>{n.title}</option>{/each}
				</select></label
			>
			{#if !t.done}
				<label class="wide check">In progress<input class="toggle" type="checkbox" checked={t.started} onchange={(e) => patch({ started: e.currentTarget.checked })} /></label>
			{/if}
			{#if !parent && subtasks.length === 0}<div class="wide">{@render addField()}</div>{/if}
		</div>
	{/if}

	<footer>
		{#if note}<a class="text" href={noteHref(note.id)}><Icon name="noteDoc" size={17} />Open note</a>{/if}
		<button class="text danger" onclick={() => tasks.remove(t, onclose)}><Icon name="trash" size={17} />Delete</button>
		<button class="text more" aria-expanded={details} onclick={() => (details = !details)}>{details ? 'Less' : 'Details'}</button>
	</footer>
</article>

<style>
	article {
		display: flex;
		flex-direction: column;
		gap: 18px;
		padding: 18px 18px 14px;
	}
	.parent {
		align-self: flex-start;
		max-width: 100%;
		margin-bottom: -10px;
		padding: 0;
		border: 0;
		background: none;
		color: var(--muted);
		font-size: 13.5px;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.parent span {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.parent:hover {
		text-decoration: underline;
	}
	.head {
		display: flex;
		align-items: flex-start;
		gap: 12px;
	}
	.head > :global(.box) {
		margin-top: 1px;
	}
	.round {
		width: 34px;
		height: 34px;
		margin: -4px -6px 0 0;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		flex: none;
	}
	.round:hover {
		background: var(--chip);
	}
	.desc {
		padding: 0;
		border: 0;
		background: none;
		color: var(--muted);
		font-size: 14.5px;
		line-height: 1.45;
		text-align: left;
		white-space: pre-line;
		overflow-wrap: anywhere;
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 4;
		line-clamp: 4;
		overflow: hidden;
	}
	.sub {
		min-height: 36px;
		display: flex;
		align-items: center;
		gap: 11px;
		padding-left: 2px;
	}
	.open {
		flex: 1;
		min-width: 0;
		padding: 6px 0;
		border: 0;
		background: none;
		text-align: left;
		font-size: 15px;
		overflow-wrap: anywhere;
	}
	.open:hover {
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	.done {
		color: var(--faint);
		text-decoration: line-through;
	}
	.add {
		color: var(--muted);
	}
	.add input {
		flex: 1;
		min-width: 0;
		padding: 6px 0;
		border: 0;
		background: none;
		outline: none;
		font-size: 15px;
	}
	.choices {
		display: flex;
		flex-wrap: wrap;
		gap: 7px;
	}
	h3 {
		flex: 0 0 100%;
		margin: 0;
		font-size: 13.5px;
		font-weight: 500;
		color: var(--muted);
	}
	.choice {
		height: 34px;
		padding: 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		color: var(--text);
		font-size: 14px;
		font-weight: 500;
	}
	.choice:hover {
		background: var(--neutral-container);
	}
	.choice[aria-pressed='true'] {
		background: var(--accent);
		color: var(--on-accent);
		font-weight: 600;
	}
	.details {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 12px;
		padding-top: 16px;
		border-top: 1px solid var(--line);
	}
	.wide {
		grid-column: 1 / -1;
	}
	label,
	legend {
		display: flex;
		flex-direction: column;
		gap: 5px;
		padding: 0;
		font-size: 13px;
		color: var(--muted);
		min-width: 0;
	}
	fieldset {
		margin: 0;
		padding: 0;
		border: 0;
		min-width: 0;
	}
	.details input:not(.toggle, .add input),
	.details select,
	.details textarea {
		width: 100%;
		min-height: 38px;
		padding: 7px 11px;
		border: 0;
		border-radius: 10px;
		background: var(--chip);
		color: var(--text);
		font-size: 14.5px;
		min-width: 0;
	}
	.details textarea {
		resize: none;
		line-height: 1.45;
	}
	.details input:disabled {
		opacity: 0.5;
	}
	.check {
		flex-direction: row;
		align-items: center;
		justify-content: space-between;
		min-height: 34px;
		font-size: 14.5px;
		color: var(--text);
	}
	.said {
		margin: 0;
		font-size: 13.5px;
		color: var(--muted);
	}
	.reminders {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 7px;
		margin-top: 5px;
	}
	.reminders select,
	.reminders input {
		width: auto !important;
	}
	.reminder {
		height: 34px;
		padding: 0 5px 0 12px;
		border-radius: 999px;
		background: var(--chip);
		font-size: 14px;
		display: flex;
		align-items: center;
		gap: 3px;
	}
	.reminder button {
		width: 26px;
		height: 26px;
		padding: 0;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
	}
	footer {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 4px;
		margin: 0 -10px;
	}
	.text {
		height: 36px;
		padding: 0 10px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--text);
		font-size: 14.5px;
		font-weight: 500;
		text-decoration: none;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.text:hover {
		background: var(--chip);
	}
	.text.danger {
		color: var(--danger);
	}
	.more {
		margin-left: auto;
		font-weight: 700;
	}
	@media (max-width: 860px) {
		article {
			padding: 6px 20px 16px;
		}
		.round {
			width: 44px;
			height: 44px;
			margin: -8px -10px 0 0;
		}
		.sub {
			min-height: 44px;
		}
		.choice {
			height: 42px;
			padding: 0 16px;
			font-size: 15px;
		}
		.details input:not(.toggle, .add input),
		.details select,
		.details textarea {
			min-height: 46px;
			font-size: 16px;
		}
		.text {
			height: 48px;
			padding: 0 12px;
			font-size: 16px;
		}
	}
</style>
